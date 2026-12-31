package com.huuhuy.lang.core;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Máy chủ TCP tối giản cho cổng 53. Giao diện VPN nằm ngay trong máy nên không mất gói,
 * nhờ vậy không cần gửi lại hay điều khiển tắc nghẽn.
 */
final class TcpDns {
    interface Handler {
        void query(IpPacket first, byte[] query, Reply reply);
    }

    interface Reply {
        void send(byte[] answer);
    }

    private static final int MAX = 128, SEGMENT = 1200;

    private static final class Conn {
        long expect, mine;
        boolean closed;
        final ByteArrayOutputStream in = new ByteArrayOutputStream();
    }

    private final Pipeline.Output out;
    private final Handler handler;
    private final LinkedHashMap<String, Conn> conns = new LinkedHashMap<String, Conn>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Conn> e) {
            return size() > MAX;
        }
    };

    TcpDns(Pipeline.Output out, Handler handler) {
        this.out = out;
        this.handler = handler;
    }

    void handle(IpPacket packet) {
        final IpPacket p = packet.copy();
        String key = p.srcPort + Arrays.toString(p.address(true)) + Arrays.toString(p.address(false));
        int f = p.flags();
        if ((f & IpPacket.RST) != 0) {
            conns.remove(key);
            return;
        }
        if ((f & IpPacket.SYN) != 0) {
            Conn c = new Conn();
            c.expect = p.seq() + 1 & 0xffffffffL;
            long start = System.nanoTime() & 0x7fffffffL;
            c.mine = start + 1;
            conns.put(key, c);
            out.write(p.tcpReply(IpPacket.SYN | IpPacket.ACK, start, c.expect, null, 0, 0));
            return;
        }
        final Conn c = conns.get(key);
        if (c == null) {
            byte[] r = p.tcpReset();
            if (r != null) out.write(r);
            return;
        }
        int len = p.end - p.payload;
        synchronized (c) {
            boolean inOrder = p.seq() == c.expect;
            if (len > 0) {
                if (inOrder) {
                    c.in.write(p.raw, p.payload, len);
                    c.expect = c.expect + len & 0xffffffffL;
                }
                out.write(p.tcpReply(IpPacket.ACK, c.mine, c.expect, null, 0, 0));
            }
            if (inOrder && (f & IpPacket.FIN) != 0) {
                c.expect = c.expect + 1 & 0xffffffffL;
                c.closed = true;
                out.write(p.tcpReply(IpPacket.FIN | IpPacket.ACK, c.mine, c.expect, null, 0, 0));
                conns.remove(key);
                return;
            }
        }
        byte[] q;
        while ((q = next(c)) != null) {
            handler.query(p, q, new Reply() {
                @Override
                public void send(byte[] a) {
                    byte[] m = new byte[a.length + 2];
                    Dns.put16(m, 0, a.length);
                    System.arraycopy(a, 0, m, 2, a.length);
                    synchronized (c) {
                        if (c.closed) return;
                        for (int i = 0; i < m.length; i += SEGMENT) {
                            int n = Math.min(SEGMENT, m.length - i);
                            out.write(p.tcpReply(IpPacket.PSH | IpPacket.ACK, c.mine, c.expect, m, i, n));
                            c.mine = c.mine + n & 0xffffffffL;
                        }
                    }
                }
            });
        }
        if (c.in.size() > 4096) {
            conns.remove(key);
            out.write(p.tcpReset());
        }
    }

    /** Tách một thông điệp DNS trọn vẹn khỏi dòng dữ liệu, hoặc null nếu chưa đủ. */
    private static byte[] next(Conn c) {
        synchronized (c) {
            byte[] b = c.in.toByteArray();
            if (b.length < 2) return null;
            int n = Dns.u16(b, 0);
            if (n == 0 || b.length < n + 2) return null;
            c.in.reset();
            c.in.write(b, n + 2, b.length - n - 2);
            return Arrays.copyOfRange(b, 2, n + 2);
        }
    }
}
