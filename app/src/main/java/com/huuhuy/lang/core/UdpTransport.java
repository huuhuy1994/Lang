package com.huuhuy.lang.core;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;

/** DNS thường cổng 53, chỉ dùng khi người dùng tự nhập một địa chỉ IP. */
public final class UdpTransport implements Transport {
    private final String ip;
    private final int port;

    public UdpTransport(String ip, int port) {
        this.ip = ip;
        this.port = port;
    }

    @Override
    public String label() {
        return "DNS thường, không mã hoá";
    }

    @Override
    public void reset() {}

    @Override
    public byte[] query(byte[] q) throws IOException {
        DatagramSocket s = new DatagramSocket();
        try {
            s.connect(InetAddress.getByName(ip), port);
            s.setSoTimeout(2000);
            byte[] buf = new byte[4096];
            for (int attempt = 0; ; attempt++) {
                s.send(new DatagramPacket(q, q.length));
                try {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    do s.receive(p); while (p.getLength() < 12 || buf[0] != q[0] || buf[1] != q[1]);
                    byte[] a = new byte[p.getLength()];
                    System.arraycopy(buf, 0, a, 0, a.length);
                    return a;
                } catch (SocketTimeoutException e) {
                    if (attempt > 0) throw e;
                }
            }
        } finally {
            s.close();
        }
    }
}
