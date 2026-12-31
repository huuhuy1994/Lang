package com.huuhuy.lang.core;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Bỏ mã theo dõi khỏi đường dẫn và đi thẳng tới đích thay vì qua trang trung gian. */
public final class UrlCleaner {
    private static final Set<String> DROP = new HashSet<String>(Arrays.asList((
            "fbclid gclid gclsrc gbraid wbraid dclid msclkid yclid ysclid twclid ttclid li_fat_id igshid igsh mc_cid mc_eid _hsenc _hsmi "
            + "__hssc __hstc __hsfp hsctatracking mkt_tok oly_anon_id oly_enc_id vero_id vero_conv wickedid rb_clickid s_cid "
            + "zarsrc _openstat fb_action_ids fb_action_types fb_source fb_ref ref_src ref_url spm_id_from ml_subscriber ml_subscriber_hash "
            + "srsltid epik cvid gad_source gad_campaignid").split(" ")));
    /** Trang trung gian và tên tham số chứa địa chỉ đích. */
    private static final String[][] HOPS = {
            {"l.facebook.com", "/l.php", "u"}, {"lm.facebook.com", "/l.php", "u"}, {"l.instagram.com", "/", "u"}, {"l.messenger.com", "/l.php", "u"},
            {"www.google.com", "/url", "q"}, {"www.google.com", "/url", "url"}, {"www.google.com.vn", "/url", "q"}, {"www.google.com.vn", "/url", "url"},
            {"www.youtube.com", "/redirect", "q"}, {"m.youtube.com", "/redirect", "q"}, {"out.reddit.com", "/", "url"},
            {"steamcommunity.com", "/linkfilter/", "u"}, {"slack-redir.net", "/link", "url"}, {"duckduckgo.com", "/l/", "uddg"}};

    private UrlCleaner() {}

    public static String clean(String url) {
        String u = url;
        for (int i = 0; i < 3; i++) {
            String next = hop(u);
            if (next == null) break;
            u = next;
        }
        return strip(u);
    }

    private static String hop(String u) {
        int q = u.indexOf('?');
        if (q < 0) return null;
        String host = AdEngine.host(u);
        int p = u.indexOf('/', u.indexOf("://") + 3);
        if (p < 0 || p > q) return null;
        String path = u.substring(p, q);
        for (String[] h : HOPS) {
            if (!host.equals(h[0]) || !(path.equals(h[1]) || h[1].equals("/") && path.startsWith("/"))) continue;
            int hash = u.indexOf('#', q);
            for (String part : u.substring(q + 1, hash < 0 ? u.length() : hash).split("&")) {
                if (!part.startsWith(h[2] + "=")) continue;
                try {
                    String to = URLDecoder.decode(part.substring(h[2].length() + 1), "UTF-8");
                    if (to.matches("(?i)https?://[^/\\s]+.*")) return to;
                } catch (UnsupportedEncodingException e) {
                    return null;
                } catch (IllegalArgumentException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private static String strip(String u) {
        int q = u.indexOf('?');
        if (q < 0) return u;
        int hash = u.indexOf('#', q);
        String tail = hash < 0 ? "" : u.substring(hash), host = AdEngine.host(u);
        boolean video = AdEngine.under(host, "youtube.com") || host.equals("youtu.be"), fb = AdEngine.under(host, "facebook.com");
        StringBuilder b = new StringBuilder();
        boolean changed = false;
        for (String part : u.substring(q + 1, hash < 0 ? u.length() : hash).split("&", -1)) {
            int eq = part.indexOf('=');
            String k = (eq < 0 ? part : part.substring(0, eq)).toLowerCase(Locale.ROOT);
            boolean drop = k.startsWith("utm_") || k.startsWith("hsa_") || k.startsWith("matomo_") || k.startsWith("mtm_") || DROP.contains(k)
                    || (video && (k.equals("si") || k.equals("pp"))) || (fb && (k.startsWith("__cft__") || k.equals("__tn__") || k.equals("mibextid") || k.equals("rdid")));
            if (drop) changed = true;
            else b.append(b.length() == 0 ? "" : "&").append(part);
        }
        if (!changed) return u;
        return u.substring(0, q) + (b.length() == 0 ? "" : "?" + b) + tail;
    }
}
