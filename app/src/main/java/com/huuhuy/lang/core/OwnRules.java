package com.huuhuy.lang.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/**
 * Tệp luật riêng của Lặng. Dòng thường là luật trang web; các dòng điều khiển bắt đầu bằng "!":
 * "! Phiên bản: 2027010100", "!dns-block a.vn", "!dns-allow b.vn", "! App: 5 2.4 https://...".
 */
public final class OwnRules {
    public long version;
    public int appCode;
    public String appName, appUrl;
    public FilterList dns;
    public String text;

    private OwnRules() {}

    public static OwnRules parse(InputStream in) throws IOException {
        OwnRules o = new OwnRules();
        List<String> block = new ArrayList<String>(), allow = new ArrayList<String>();
        StringBuilder t = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        String s;
        while ((s = r.readLine()) != null) {
            if (t.length() > 1 << 20) throw new IOException("quá lớn");
            t.append(s).append('\n');
            s = s.trim();
            if (s.startsWith("! Phiên bản:")) {
                String v = s.substring(12).trim();
                if (v.matches("\\d{1,15}")) o.version = Long.parseLong(v);
            } else if (s.startsWith("!dns-block ")) {
                add(block, s.substring(11));
            } else if (s.startsWith("!dns-allow ")) {
                add(allow, s.substring(11));
            } else if (s.startsWith("! App:")) {
                String[] p = s.substring(6).trim().split("\\s+");
                if (p.length == 3 && p[0].matches("\\d{1,6}") && p[2].startsWith("https://github.com/")) {
                    o.appCode = Integer.parseInt(p[0]);
                    o.appName = p[1];
                    o.appUrl = p[2];
                }
            }
        }
        if (o.version == 0) throw new IOException("không phải tệp luật của Lặng");
        o.dns = new FilterList(DomainSet.of(block), DomainSet.of(allow));
        o.text = t.toString();
        return o;
    }

    private static void add(List<String> l, String d) {
        String n = DomainHash.normalize(d);
        if (n != null) l.add(n);
    }
}
