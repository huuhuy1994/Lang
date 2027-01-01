package com.huuhuy.lang.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;

/** Máy chủ DNS đang dùng: thử DNS qua TLS trước, hỏng thì chuyển sang HTTPS. */
public final class Upstream implements Transport {
    private static final Pattern NEXTDNS = Pattern.compile("(?:^|[^0-9a-z])([0-9a-f]{6})(?:[^0-9a-z]|$)");
    private static final Pattern IPV4 = Pattern.compile("(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})");

    private final Transport[] chain;
    private final long[] badUntil;
    private volatile int active = -1;
    private volatile String lastError;

    public Upstream(Transport... chain) {
        this.chain = chain;
        this.badUntil = new long[chain.length];
    }

    /** kind: cloudflare, google, adguard, quad9, nextdns, custom. */
    public static Upstream create(String kind, String value) throws IOException {
        if ("google".equals(kind)) return secure("dns.google", "https://dns.google/dns-query");
        if ("adguard".equals(kind)) return secure("dns.adguard-dns.com", "https://dns.adguard-dns.com/dns-query");
        if ("quad9".equals(kind)) return secure("dns.quad9.net", "https://dns.quad9.net/dns-query");
        if ("nextdns".equals(kind)) {
            String id = nextDnsId(value);
            if (id == null) throw new IOException("Chưa có mã NextDNS");
            return secure(id + ".dns.nextdns.io", "https://dns.nextdns.io/" + id);
        }
        if ("custom".equals(kind)) return custom(value);
        return secure("one.one.one.one", "https://cloudflare-dns.com/dns-query");
    }

    private static DotTransport dot(String host) {
        SSLSocketFactory f = HttpsURLConnection.getDefaultSSLSocketFactory();
        HostnameVerifier v = HttpsURLConnection.getDefaultHostnameVerifier();
        return new DotTransport(host, 853, f, v);
    }

    private static Upstream secure(String host, String url) throws IOException {
        return new Upstream(dot(host), new DohTransport(url));
    }

    static Upstream custom(String value) throws IOException {
        String s = value == null ? "" : value.trim();
        if (s.startsWith("https://")) return new Upstream(new DohTransport(s));
        if (isIpv4(s)) return new Upstream(new UdpTransport(s, 53));
        String host = DomainHash.normalize(s);
        if (host == null) throw new IOException("Địa chỉ máy chủ DNS chưa đúng");
        return new Upstream(dot(host));
    }

    static boolean isIpv4(String s) {
        Matcher m = IPV4.matcher(s);
        if (!m.matches()) return false;
        for (int i = 1; i <= 4; i++) if (Integer.parseInt(m.group(i)) > 255) return false;
        return true;
    }

    /** Nhận mã 6 ký tự, hoặc dán nguyên đường dẫn my.nextdns.io/abc123/setup. */
    public static String nextDnsId(String s) {
        if (s == null) return null;
        Matcher m = NEXTDNS.matcher(s.trim().toLowerCase(java.util.Locale.ROOT));
        return m.find() ? m.group(1) : null;
    }

    @Override
    public byte[] query(byte[] q) throws IOException {
        IOException last = null;
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < chain.length; i++) {
                boolean bad = badUntil[i] > System.currentTimeMillis();
                if (bad != (round == 1)) continue; // vòng 1: đường tốt; vòng 2: thử lại đường từng hỏng
                try {
                    byte[] a = chain[i].query(q);
                    badUntil[i] = 0;
                    active = i;
                    lastError = null;
                    return a;
                } catch (IOException e) {
                    last = e;
                    badUntil[i] = System.currentTimeMillis() + (chain.length > 1 && i == 0 ? 300000 : 15000);
                }
            }
            if (last != null) break;
        }
        lastError = last == null ? "Không rõ" : String.valueOf(last.getMessage());
        throw last == null ? new IOException("Không có máy chủ DNS") : last;
    }

    @Override
    public void reset() {
        for (int i = 0; i < chain.length; i++) {
            badUntil[i] = 0;
            chain[i].reset();
        }
    }

    @Override
    public String label() {
        int i = active;
        return i < 0 ? null : chain[i].label();
    }

    public String error() {
        return lastError;
    }

    /** Những máy chủ có thể thay cho nhau mà không mất thiết lập riêng. */
    public static final String[] SWAP = {"cloudflare", "google", "quad9", "adguard"};

    /**
     * Chọn máy chủ thay thế. Thời gian tính bằng ms, số âm là không nối được.
     * Chỉ đổi khi máy đang dùng đã hỏng, hoặc chậm hơn 150 ms và có máy nhanh hơn hẳn, để không đổi qua đổi lại.
     */
    public static int better(long current, long[] others) {
        int best = -1;
        for (int i = 0; i < others.length; i++) if (others[i] > 0 && (best < 0 || others[i] < others[best])) best = i;
        if (best < 0 || current < 0) return best;
        return current > 150 && others[best] * 10 < current * 6 ? best : -1;
    }

    /** Đo thời gian trả lời (ms), lấy giá trị giữa của ba lần sau khi đã mở kết nối. */
    public long measure() throws IOException {
        String[] names = {"vnexpress.net", "google.com", "zalo.me", "shopee.vn"};
        List<Long> t = new ArrayList<Long>();
        for (int i = 0; i < names.length; i++) {
            long s = System.nanoTime();
            query(Dns.query(i + 1, names[i], Dns.A));
            if (i > 0) t.add((System.nanoTime() - s) / 1000000);
        }
        java.util.Collections.sort(t);
        return Math.max(1, t.get(1));
    }
}
