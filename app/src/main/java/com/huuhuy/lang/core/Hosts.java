package com.huuhuy.lang.core;

import java.io.IOException;
import java.net.InetAddress;
import java.util.HashMap;
import java.util.Map;

/** Tìm IP của máy chủ DNS; nếu mạng không phân giải được thì dùng IP công bố sẵn của nhà cung cấp. */
final class Hosts {
    private static final Map<String, String[]> KNOWN = new HashMap<String, String[]>();

    static {
        KNOWN.put("cloudflare-dns.com", new String[]{"1.1.1.1", "1.0.0.1"});
        KNOWN.put("one.one.one.one", new String[]{"1.1.1.1", "1.0.0.1"});
        KNOWN.put("dns.google", new String[]{"8.8.8.8", "8.8.4.4"});
        KNOWN.put("dns.adguard-dns.com", new String[]{"94.140.14.14", "94.140.15.15"});
        KNOWN.put("dns.quad9.net", new String[]{"9.9.9.9", "149.112.112.112"});
    }

    private Hosts() {}

    static InetAddress[] lookup(String host) throws IOException {
        try {
            return InetAddress.getAllByName(host);
        } catch (IOException e) {
            String[] ips = KNOWN.get(host);
            if (ips == null) throw e;
            InetAddress[] r = new InetAddress[ips.length];
            for (int i = 0; i < ips.length; i++) {
                r[i] = InetAddress.getByAddress(host, InetAddress.getByName(ips[i]).getAddress());
            }
            return r;
        }
    }
}
