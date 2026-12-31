package com.huuhuy.lang.core;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Đọc và dựng thông điệp DNS (RFC 1035), chỉ phần cần cho việc lọc. */
public final class Dns {
    public static final int A = 1, CNAME = 5, SOA = 6, AAAA = 28, OPT = 41, HTTPS = 65;
    static final int BLOCK_TTL = 10;

    private Dns() {}

    public static final class Question {
        public String name;
        public int type;
        public int end;
    }

    static int u16(byte[] b, int i) {
        return ((b[i] & 0xff) << 8) | (b[i + 1] & 0xff);
    }

    static void put16(byte[] b, int i, int v) {
        b[i] = (byte) (v >>> 8);
        b[i + 1] = (byte) v;
    }

    static long u32(byte[] b, int i) {
        return ((long) u16(b, i) << 16) | u16(b, i + 2);
    }

    static void put32(byte[] b, int i, long v) {
        put16(b, i, (int) (v >>> 16) & 0xffff);
        put16(b, i + 2, (int) v & 0xffff);
    }

    /** Trả về null nếu gói không phải truy vấn một câu hỏi hợp lệ. */
    public static Question parseQuery(byte[] m) {
        if (m.length < 17 || (m[2] & 0x80) != 0 || ((m[2] >> 3) & 15) != 0 || u16(m, 4) != 1) return null;
        StringBuilder sb = new StringBuilder(48);
        int p = 12;
        while (true) {
            if (p >= m.length) return null;
            int len = m[p++] & 0xff;
            if (len == 0) break;
            if (len > 63 || p + len >= m.length) return null;
            if (sb.length() > 0) sb.append('.');
            for (int i = 0; i < len; i++) {
                char c = (char) (m[p++] & 0xff);
                if (c >= 'A' && c <= 'Z') c += 32;
                sb.append(c);
            }
        }
        if (p + 4 > m.length) return null;
        Question q = new Question();
        q.name = sb.toString();
        q.type = u16(m, p);
        q.end = p + 4;
        return q;
    }

    private static byte[] reply(byte[] query, Question q, int rcode, int answers, int extra) {
        byte[] r = new byte[q.end + extra];
        System.arraycopy(query, 0, r, 0, q.end);
        r[2] = (byte) (0x80 | (query[2] & 0x01)); // QR + RD
        r[3] = (byte) (0x80 | rcode); // RA
        put16(r, 6, answers);
        put16(r, 8, 0);
        put16(r, 10, 0);
        return r;
    }

    public static byte[] error(byte[] query, Question q, int rcode) {
        return reply(query, q, rcode, 0, 0);
    }

    public static byte[] blocked(byte[] query, Question q) {
        if (q.type != A && q.type != AAAA) return reply(query, q, 0, 0, 0);
        List<byte[]> zero = new ArrayList<byte[]>();
        zero.add(new byte[q.type == A ? 4 : 16]);
        return addresses(query, q, zero, BLOCK_TTL);
    }

    public static byte[] addresses(byte[] query, Question q, List<byte[]> data, int ttl) {
        int size = 0;
        for (byte[] d : data) size += 12 + d.length;
        byte[] r = reply(query, q, 0, data.size(), size);
        int p = q.end;
        for (byte[] d : data) {
            put16(r, p, 0xC00C);
            put16(r, p + 2, q.type);
            put16(r, p + 4, 1);
            put32(r, p + 6, ttl);
            put16(r, p + 10, d.length);
            System.arraycopy(d, 0, r, p + 12, d.length);
            p += 12 + d.length;
        }
        return r;
    }

    public static byte[] query(int id, String name, int type) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(64);
        byte[] h = new byte[12];
        put16(h, 0, id);
        h[2] = 1;
        put16(h, 4, 1);
        o.write(h, 0, 12);
        for (String label : name.split("\\.")) {
            o.write(label.length());
            for (int i = 0; i < label.length(); i++) o.write(label.charAt(i));
        }
        o.write(0);
        o.write(type >>> 8);
        o.write(type);
        o.write(0);
        o.write(1);
        return o.toByteArray();
    }

    /** Bỏ qua một tên, trả về vị trí sau tên hoặc -1. */
    private static int skipName(byte[] m, int p) {
        while (p < m.length) {
            int len = m[p] & 0xff;
            if (len == 0) return p + 1;
            if ((len & 0xC0) == 0xC0) return p + 2;
            if (len > 63) return -1;
            p += len + 1;
        }
        return -1;
    }

    private static String readName(byte[] m, int p) {
        StringBuilder sb = new StringBuilder(48);
        int hops = 0;
        while (p < m.length) {
            int len = m[p] & 0xff;
            if (len == 0) return sb.toString();
            if ((len & 0xC0) == 0xC0) {
                if (p + 1 >= m.length || ++hops > 20) return null;
                p = ((len & 0x3f) << 8) | (m[p + 1] & 0xff);
                continue;
            }
            if (len > 63 || p + len >= m.length || sb.length() > 253) return null;
            if (sb.length() > 0) sb.append('.');
            for (int i = 1; i <= len; i++) {
                char c = (char) (m[p + i] & 0xff);
                if (c >= 'A' && c <= 'Z') c += 32;
                sb.append(c);
            }
            p += len + 1;
        }
        return null;
    }

    /** Thông tin rút từ một phản hồi. */
    public static final class Response {
        public int rcode;
        public boolean truncated;
        public int minTtl = -1;
        public final List<String> cnames = new ArrayList<String>();
        public final List<byte[]> addresses = new ArrayList<byte[]>();
        final List<Integer> ttlOffsets = new ArrayList<Integer>();
    }

    public static Response parseResponse(byte[] m, int wantType) {
        if (m.length < 12 || (m[2] & 0x80) == 0) return null;
        Response r = new Response();
        r.rcode = m[3] & 15;
        r.truncated = (m[2] & 2) != 0;
        int p = 12;
        for (int i = u16(m, 4); i > 0; i--) {
            p = skipName(m, p);
            if (p < 0 || (p += 4) > m.length) return null;
        }
        int answers = u16(m, 6);
        int records = answers + u16(m, 8) + u16(m, 10);
        for (int i = 0; i < records; i++) {
            p = skipName(m, p);
            if (p < 0 || p + 10 > m.length) return null;
            int type = u16(m, p);
            int len = u16(m, p + 8);
            int data = p + 10;
            if (data + len > m.length) return null;
            if (type != OPT) {
                r.ttlOffsets.add(p + 4);
                int ttl = (int) Math.min(u32(m, p + 4), 86400);
                if (type == SOA && len >= 20) ttl = (int) Math.min(ttl, u32(m, data + len - 4));
                r.minTtl = r.minTtl < 0 ? ttl : Math.min(r.minTtl, ttl);
            }
            if (i < answers) {
                if (type == CNAME) {
                    String n = readName(m, data);
                    if (n != null) r.cnames.add(n);
                } else if (type == wantType && (type == A || type == AAAA)) {
                    byte[] d = new byte[len];
                    System.arraycopy(m, data, d, 0, len);
                    r.addresses.add(d);
                }
            }
            p = data + len;
        }
        return r;
    }

    static void age(byte[] m, Response r, long seconds) {
        for (int off : r.ttlOffsets) put32(m, off, Math.max(1, u32(m, off) - seconds));
    }
}
