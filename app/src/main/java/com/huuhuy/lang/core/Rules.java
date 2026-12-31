package com.huuhuy.lang.core;

import java.util.Collections;
import java.util.List;

/** Ảnh chụp bất biến của mọi luật đang áp dụng. */
public final class Rules {
    public static final int PASS = 0, ALLOWED = 1, DENIED = 2, LIST = 3, SERVICE = 4, CNAME = 5, REWRITE = 6, PAUSED = 7, BYPASS = 8, ADDRESS = 9, LOOKALIKE = 10;

    /** Miền mà vài danh sách chặn cả cụm nhưng chặn vào là hỏng đăng nhập hoặc liên kết. Bạn vẫn chặn tay được. */
    private static final DomainSet PROTECTED = DomainSet.of(java.util.Arrays.asList(
            "t.co", "graph.facebook.com", "connect.facebook.net", "accounts.google.com", "oauth2.googleapis.com"));

    public static final class Named {
        public final String name;
        public final FilterList list;

        public Named(String name, FilterList list) {
            this.name = name;
            this.list = list;
        }
    }

    public static final class Verdict {
        public final int code;
        public final String source;
        public final String target;

        public Verdict(int code, String source, String target) {
            this.code = code;
            this.source = source;
            this.target = target;
        }

        public boolean blocked() {
            return code == DENIED || code == LIST || code == SERVICE || code == CNAME || code == BYPASS || code == ADDRESS || code == LOOKALIKE;
        }
    }

    private static final Verdict OK = new Verdict(PASS, null, null);
    public static final Rules NONE = new Rules(DomainSet.EMPTY, DomainSet.EMPTY,
            Collections.<Named>emptyList(), Collections.<Named>emptyList(), false, false, true, null);

    final DomainSet allow, deny;
    final List<Named> lists, services;
    final boolean safeSearch, safeYoutube;
    public final boolean checkCname;
    private final FilterList bypass;
    private final boolean addresses, lookalike;
    private volatile int distinct = -1;

    public Rules(DomainSet allow, DomainSet deny, List<Named> lists, List<Named> services,
                 boolean safeSearch, boolean safeYoutube, boolean checkCname, FilterList bypass) {
        this(allow, deny, lists, services, safeSearch, safeYoutube, checkCname, bypass, false);
    }

    public Rules(DomainSet allow, DomainSet deny, List<Named> lists, List<Named> services,
                 boolean safeSearch, boolean safeYoutube, boolean checkCname, FilterList bypass, boolean lookalike) {
        this.lookalike = lookalike;
        this.allow = allow;
        this.deny = deny;
        this.lists = lists;
        this.services = services;
        this.safeSearch = safeSearch;
        this.safeYoutube = safeYoutube;
        this.checkCname = checkCname;
        this.bypass = bypass;
        boolean any = false;
        for (Named l : lists) any |= l.list.hasAddresses();
        this.addresses = any;
    }

    /** Số tên miền thật sự khác nhau; các danh sách trùng nhau rất nhiều. */
    public int distinct() {
        if (distinct < 0) {
            DomainSet[] s = new DomainSet[lists.size()];
            for (int i = 0; i < s.length; i++) s[i] = lists.get(i).list.block;
            distinct = DomainSet.distinct(s);
        }
        return distinct;
    }

    /** Dùng lại kết quả đếm khi các danh sách không đổi. */
    public void adoptCount(Rules old) {
        if (old.distinct < 0 || old.lists.size() != lists.size()) return;
        for (int i = 0; i < lists.size(); i++) if (old.lists.get(i).list != lists.get(i).list) return;
        distinct = old.distinct;
    }

    /** Tên các danh sách cùng chặn một miền: chỉ một danh sách chặn thì dễ là chặn nhầm. */
    public List<String> sources(String domain) {
        List<String> r = new java.util.ArrayList<String>();
        for (Named l : lists) if (l.list.blocks(domain)) r.add(l.name);
        return r;
    }

    public int size() {
        int n = 0;
        for (Named l : lists) n += l.list.size();
        return n;
    }

    public Verdict check(String domain) {
        if (deny.matches(domain) && !moreSpecificAllow(domain)) return new Verdict(DENIED, null, null);
        if (allow.matches(domain)) return new Verdict(ALLOWED, null, rewrite(domain));
        for (Named s : services) if (s.list.block.matches(domain)) return new Verdict(SERVICE, s.name, null);
        if (bypass != null && bypass.block.matches(domain)) return new Verdict(BYPASS, null, null);
        Verdict v = checkLists(domain);
        if (v != null) return v;
        if (lookalike) {
            String brand = Lookalike.check(domain);
            if (brand != null && !listAllows(domain)) return new Verdict(LOOKALIKE, brand, null);
        }
        String to = rewrite(domain);
        return to != null ? new Verdict(REWRITE, null, to) : OK;
    }

    /** Cho phép riêng "a.vd.com" vẫn thắng khi đang chặn cả "vd.com". */
    private boolean moreSpecificAllow(String domain) {
        if (!allow.matches(domain)) return false;
        String d = domain;
        while (true) {
            // So từ miền dài nhất: luật nào khớp trước là luật cụ thể hơn.
            boolean a = allow.contains(d), b = deny.contains(d);
            if (a || b) return a && !b;
            int dot = d.indexOf('.');
            if (dot < 0) return false;
            d = d.substring(dot + 1);
        }
    }

    private boolean listAllows(String domain) {
        for (Named l : lists) if (l.list.allows(domain)) return true;
        return false;
    }

    private Verdict checkLists(String domain) {
        Named hit = null;
        for (Named l : lists) {
            if (l.list.blocks(domain)) {
                hit = l;
                break;
            }
        }
        if (hit == null || PROTECTED.matches(domain)) return null;
        if (listAllows(domain)) return null;
        return new Verdict(LIST, hit.name, null);
    }

    /** Miền thật phía sau một bí danh CNAME; null nếu không có gì phải chặn. */
    public Verdict checkAliases(List<String> cnames) {
        if (!checkCname) return null;
        for (String c : cnames) {
            if (allow.matches(c)) continue;
            if (deny.matches(c)) return new Verdict(CNAME, c, null);
            if (checkLists(c) != null) return new Verdict(CNAME, c, null);
        }
        return null;
    }

    /** Tên miền lạ nhưng trỏ về máy chủ quảng cáo đã biết. */
    public Verdict checkAddresses(List<byte[]> ips) {
        if (!addresses) return null;
        for (byte[] a : ips) {
            if (a.length != 4) continue;
            String ip = (a[0] & 255) + "." + (a[1] & 255) + "." + (a[2] & 255) + "." + (a[3] & 255);
            for (Named l : lists) if (l.list.blocksAddress(ip)) return new Verdict(ADDRESS, l.name, null);
        }
        return null;
    }

    private String rewrite(String d) {
        if (safeSearch) {
            if (isGoogleSearch(d)) return "forcesafesearch.google.com";
            if (d.equals("www.bing.com") || d.equals("bing.com")) return "strict.bing.com";
            if (d.equals("duckduckgo.com") || d.equals("www.duckduckgo.com")) return "safe.duckduckgo.com";
        }
        if (safeYoutube && (d.equals("www.youtube.com") || d.equals("m.youtube.com")
                || d.equals("youtubei.googleapis.com") || d.equals("youtube.googleapis.com")
                || d.equals("www.youtube-nocookie.com"))) return "restrict.youtube.com";
        return null;
    }

    static boolean isGoogleSearch(String d) {
        if (d.startsWith("www.")) d = d.substring(4);
        if (!d.startsWith("google.")) return false;
        String t = d.substring(7);
        return t.equals("com") || t.length() == 2 || t.matches("com?\\.[a-z]{2}");
    }
}
