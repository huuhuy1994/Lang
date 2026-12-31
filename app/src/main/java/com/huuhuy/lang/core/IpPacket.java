package com.huuhuy.lang.core;

/** Bóc và dựng gói IPv4, IPv6 cho giao diện VPN. */
public final class IpPacket {
    public static final int UDP = 17, TCP = 6, ICMP = 1, ICMP6 = 58;
    static final int FIN = 1, SYN = 2, RST = 4, PSH = 8, ACK = 16;

    public final byte[] raw;
    public final boolean v6;
    public final int protocol, srcPort, dstPort, payload, end;
    final int l4;

    private IpPacket(byte[] raw, boolean v6, int protocol, int l4, int payload, int end) {
        this.raw = raw;
        this.v6 = v6;
        this.protocol = protocol;
        this.l4 = l4;
        boolean ports = protocol == UDP || protocol == TCP;
        this.srcPort = ports ? Dns.u16(raw, l4) : 0;
        this.dstPort = ports ? Dns.u16(raw, l4 + 2) : 0;
        this.payload = payload;
        this.end = end;
    }

    public static IpPacket parse(byte[] b, int len) {
        if (len < 28) return null;
        int version = b[0] >> 4 & 15, proto, l4, total;
        if (version == 4) {
            l4 = (b[0] & 15) * 4;
            total = Dns.u16(b, 2);
            if (l4 < 20 || (Dns.u16(b, 6) & 0x3fff) != 0) return null; // bỏ gói bị phân mảnh
            proto = b[9] & 0xff;
            if (proto == ICMP6) return null;
        } else if (version == 6 && len >= 48) {
            l4 = 40;
            total = 40 + Dns.u16(b, 4);
            proto = b[6] & 0xff;
            if (proto == ICMP) return null;
        } else {
            return null;
        }
        if (total > len || total < l4 + 8) return null;
        boolean v6 = version == 6;
        if (proto == UDP) {
            int n = Dns.u16(b, l4 + 4);
            return n < 8 || l4 + n > total ? null : new IpPacket(b, v6, UDP, l4, l4 + 8, l4 + n);
        }
        if (proto == TCP && total >= l4 + 20) {
            int off = (b[l4 + 12] >> 4 & 15) * 4;
            return off < 20 || l4 + off > total ? null : new IpPacket(b, v6, TCP, l4, l4 + off, total);
        }
        if (proto == ICMP || proto == ICMP6) return new IpPacket(b, v6, proto, l4, l4 + 8, total);
        return null;
    }

    /** Bản sao độc lập với bộ đệm đọc, dùng khi trả lời ở luồng khác. */
    IpPacket copy() {
        return new IpPacket(java.util.Arrays.copyOf(raw, end), v6, protocol, l4, payload, end);
    }

    public byte[] data() {
        byte[] d = new byte[end - payload];
        System.arraycopy(raw, payload, d, 0, d.length);
        return d;
    }

    public byte[] address(boolean source) {
        int n = v6 ? 16 : 4, at = v6 ? (source ? 8 : 24) : (source ? 12 : 16);
        byte[] a = new byte[n];
        System.arraycopy(raw, at, a, 0, n);
        return a;
    }

    long seq() {
        return Dns.u32(raw, l4 + 4);
    }

    long ack() {
        return Dns.u32(raw, l4 + 8);
    }

    int flags() {
        return raw[l4 + 13] & 0xff;
    }

    int head() {
        return v6 ? 40 : 20;
    }

    /** Khung gói trả lời, đã đảo địa chỉ; phần tầng 4 do nơi gọi điền rồi gọi seal(). */
    private byte[] reply(int proto, int length) {
        byte[] r = new byte[head() + length];
        if (v6) {
            r[0] = 0x60;
            Dns.put16(r, 4, length);
            r[6] = (byte) proto;
            r[7] = 64;
            System.arraycopy(raw, 24, r, 8, 16);
            System.arraycopy(raw, 8, r, 24, 16);
        } else {
            r[0] = 0x45;
            Dns.put16(r, 2, r.length);
            Dns.put16(r, 6, 0x4000);
            r[8] = 64;
            r[9] = (byte) proto;
            System.arraycopy(raw, 16, r, 12, 4);
            System.arraycopy(raw, 12, r, 16, 4);
            Dns.put16(r, 10, checksum(r, 0, 20, 0));
        }
        return r;
    }

    private byte[] seal(byte[] r, int proto, int checksumAt) {
        long s = 0;
        if (proto != ICMP) {
            for (int i = v6 ? 8 : 12; i < head(); i += 2) s += Dns.u16(r, i);
            s += proto + (r.length - head());
        }
        int c = checksum(r, head(), r.length, s);
        Dns.put16(r, head() + checksumAt, c == 0 && proto == UDP ? 0xffff : c);
        return r;
    }

    public byte[] udpReply(byte[] body) {
        byte[] r = reply(UDP, 8 + body.length);
        int h = head();
        Dns.put16(r, h, dstPort);
        Dns.put16(r, h + 2, srcPort);
        Dns.put16(r, h + 4, 8 + body.length);
        System.arraycopy(body, 0, r, h + 8, body.length);
        return seal(r, UDP, 6);
    }

    byte[] tcpReply(int flags, long seq, long ack, byte[] body, int from, int len) {
        boolean syn = (flags & SYN) != 0;
        int opt = syn ? 4 : 0, h = head();
        byte[] r = reply(TCP, 20 + opt + len);
        Dns.put16(r, h, dstPort);
        Dns.put16(r, h + 2, srcPort);
        Dns.put32(r, h + 4, seq);
        Dns.put32(r, h + 8, ack);
        r[h + 12] = (byte) ((20 + opt) / 4 << 4);
        r[h + 13] = (byte) flags;
        Dns.put16(r, h + 14, 65535);
        if (syn) {
            Dns.put32(r, h + 20, 0x02040000L | 1220);
        }
        if (len > 0) System.arraycopy(body, from, r, h + 20 + opt, len);
        return seal(r, TCP, 16);
    }

    /** Từ chối kết nối TCP ngay, để ứng dụng quay về DNS của máy thay vì chờ hết giờ. */
    public byte[] tcpReset() {
        int f = flags();
        if ((f & RST) != 0) return null;
        if ((f & ACK) != 0) return tcpReply(RST, ack(), 0, null, 0, 0);
        long n = (end - payload) + ((f & SYN) != 0 ? 1 : 0) + ((f & FIN) != 0 ? 1 : 0);
        return tcpReply(RST | ACK, 0, seq() + n, null, 0, 0);
    }

    /** Báo cổng không mở cho gói UDP (QUIC, DNS qua QUIC). */
    public byte[] unreachable() {
        int keep = v6 ? Math.min(end, 1200) : Math.min(end, l4 + 8);
        int proto = v6 ? ICMP6 : ICMP;
        byte[] r = reply(proto, 8 + keep);
        int h = head();
        r[h] = (byte) (v6 ? 1 : 3);
        r[h + 1] = (byte) (v6 ? 4 : 3);
        System.arraycopy(raw, 0, r, h + 8, keep);
        return seal(r, proto, 2);
    }

    /** Trả lời ping: nhiều ứng dụng ping 8.8.8.8 để biết máy có mạng hay không. */
    public byte[] echo() {
        int type = raw[l4] & 0xff;
        if (type != (v6 ? 128 : 8)) return null;
        int proto = v6 ? ICMP6 : ICMP;
        byte[] r = reply(proto, end - l4);
        int h = head();
        System.arraycopy(raw, l4, r, h, end - l4);
        r[h] = (byte) (v6 ? 129 : 0);
        Dns.put16(r, h + 2, 0);
        return seal(r, proto, 2);
    }

    static int checksum(byte[] b, int from, int to, long sum) {
        int i = from;
        for (; i + 1 < to; i += 2) sum += Dns.u16(b, i);
        if (i < to) sum += (b[i] & 0xff) << 8;
        while ((sum >> 16) != 0) sum = (sum & 0xffff) + (sum >> 16);
        return (int) ~sum & 0xffff;
    }
}
