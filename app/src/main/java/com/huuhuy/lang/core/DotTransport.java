package com.huuhuy.lang.core;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** DNS qua TLS (RFC 7858): một kết nối giữ mở, gửi nhiều truy vấn song song. */
public final class DotTransport implements Transport {
    private static final int CONNECT_MS = 3000, ANSWER_MS = 4000;

    private final String host;
    private final int port;
    private final SSLSocketFactory factory;
    private final HostnameVerifier verifier;
    private final Object lock = new Object();
    private Conn conn;
    private long lastFail;

    public DotTransport(String host, int port, SSLSocketFactory factory, HostnameVerifier verifier) {
        this.host = host;
        this.port = port;
        this.factory = factory;
        this.verifier = verifier;
    }

    @Override
    public String label() {
        return "DNS qua TLS";
    }

    @Override
    public void reset() {
        Conn c;
        synchronized (lock) {
            c = conn;
            conn = null;
        }
        if (c != null) c.close();
    }

    @Override
    public byte[] query(byte[] q) throws IOException {
        long started = System.nanoTime();
        for (int attempt = 0; ; attempt++) {
            Conn c;
            boolean fresh = false;
            synchronized (lock) {
                if (conn == null || conn.dead) {
                    // Luồng khác vừa thử kết nối và thất bại trong lúc mình chờ khoá.
                    if (lastFail - started > 0) throw new IOException("Không nối được " + host);
                    try {
                        conn = new Conn();
                    } catch (IOException e) {
                        conn = null;
                        lastFail = System.nanoTime();
                        throw e;
                    }
                    fresh = true;
                }
                c = conn;
            }
            try {
                return c.exchange(q);
            } catch (IOException e) {
                c.close();
                // Kết nối cũ có thể đã bị máy chủ đóng: thử lại đúng một lần trên kết nối mới.
                if (fresh || attempt > 0) throw e;
            }
        }
    }

    private static final class Pending {
        final CountDownLatch done = new CountDownLatch(1);
        volatile byte[] answer;
    }

    private final class Conn implements Runnable {
        final SSLSocket socket;
        final OutputStream out;
        final ConcurrentHashMap<Integer, Pending> waiting = new ConcurrentHashMap<Integer, Pending>();
        volatile boolean dead;
        private int nextId = (int) (System.nanoTime() & 0xffff);

        Conn() throws IOException {
            socket = open();
            out = socket.getOutputStream();
            Thread t = new Thread(this, "dot-reader");
            t.setDaemon(true);
            t.start();
        }

        private SSLSocket open() throws IOException {
            IOException last = null;
            int tries = 0;
            for (InetAddress a : Hosts.lookup(host)) {
                if (++tries > 2) break;
                Socket plain = new Socket();
                try {
                    plain.connect(new InetSocketAddress(a, port), CONNECT_MS);
                    plain.setTcpNoDelay(true);
                    plain.setSoTimeout(CONNECT_MS);
                    SSLSocket s = (SSLSocket) factory.createSocket(plain, host, port, true);
                    s.startHandshake();
                    if (!verifier.verify(host, s.getSession())) throw new IOException("Chứng chỉ không khớp " + host);
                    s.setSoTimeout(0);
                    return s;
                } catch (IOException e) {
                    last = e;
                    closeQuietly(plain);
                }
            }
            throw last != null ? last : new IOException("Không có địa chỉ cho " + host);
        }

        byte[] exchange(byte[] q) throws IOException {
            Pending p = new Pending();
            int id;
            synchronized (this) {
                do {
                    id = nextId = (nextId + 1) & 0xffff;
                } while (waiting.putIfAbsent(id, p) != null);
            }
            try {
                byte[] frame = new byte[q.length + 2];
                Dns.put16(frame, 0, q.length);
                System.arraycopy(q, 0, frame, 2, q.length);
                Dns.put16(frame, 2, id);
                synchronized (out) {
                    out.write(frame);
                    out.flush();
                }
                if (dead && p.answer == null) throw new IOException("Kết nối đã đóng");
                if (!p.done.await(ANSWER_MS, TimeUnit.MILLISECONDS)) throw new IOException("Hết giờ chờ " + host);
                byte[] a = p.answer;
                if (a == null) throw new IOException("Kết nối đã đóng");
                a[0] = q[0];
                a[1] = q[1];
                return a;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Đã huỷ");
            } finally {
                waiting.remove(id);
            }
        }

        @Override
        public void run() {
            try {
                DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream(), 4096));
                while (!dead) {
                    byte[] m = new byte[in.readUnsignedShort()];
                    in.readFully(m);
                    if (m.length < 12) continue;
                    Pending p = waiting.get(Dns.u16(m, 0));
                    if (p != null) {
                        p.answer = m;
                        p.done.countDown();
                    }
                }
            } catch (IOException ignored) {
                // Máy chủ đóng kết nối nhàn rỗi là chuyện thường.
            } finally {
                close();
            }
        }

        void close() {
            dead = true;
            closeQuietly(socket);
            for (Pending p : waiting.values()) p.done.countDown();
        }
    }

    static void closeQuietly(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
            // không còn gì để làm
        }
    }
}
