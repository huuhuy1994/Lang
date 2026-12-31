package com.huuhuy.lang.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Bộ máy lọc trang web, hiểu cú pháp của EasyList, AdGuard và uBlock Origin:
 * chặn yêu cầu theo đường dẫn, ẩn phần tử và chọn đoạn mã vá trang (scriptlet).
 */
public final class AdEngine {
    public static final int SCRIPT = 1, IMAGE = 2, CSS = 4, XHR = 8, FRAME = 16, MEDIA = 32, FONT = 64, SOCKET = 128,
            PING = 256, OTHER = 512, OBJECT = 1024, POPUP = 2048, DOC = 4096, GHIDE = 8192, EHIDE = 16384;
    private static final int NORMAL = 2047;

    private static final class Rule {
        String pattern;
        Pattern regex;
        boolean host, start, end, exception, important;
        int types = NORMAL, party;
        String[] in, out, deny;
        String redirect;
    }

    /** Kết quả khi một yêu cầu bị chặn. */
    public static final class Block {
        public final String redirect;

        Block(String redirect) {
            this.redirect = redirect;
        }
    }

    private static final Rule PLAIN = new Rule();
    public static final Block BLOCK = new Block(null);

    private final Map<String, Object> hosts = new HashMap<String, Object>();
    private final Map<Integer, List<Rule>> tokens = new HashMap<Integer, List<Rule>>();
    private final List<Rule> loose = new ArrayList<Rule>();
    private final Set<String> badfilters = new HashSet<String>();
    private int network, cosmetic, scriptlets;

    private static final class Entry {
        final String body;
        final String[] not;

        Entry(String body, String[] not) {
            this.body = body;
            this.not = not;
        }
    }

    private final Set<String> generic = new LinkedHashSet<String>();
    private final Map<String, List<Object>> specific = new HashMap<String, List<Object>>();
    private final Map<String, Set<String>> unhide = new HashMap<String, Set<String>>();

    public int networkRules() {
        return network;
    }

    public int cosmeticRules() {
        return cosmetic;
    }

    public int scriptletRules() {
        return scriptlets;
    }

    // ---------- nạp luật

    public void load(InputStream is) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(is, "UTF-8"), 65536);
        List<String> lines = new ArrayList<String>();
        String s;
        int skip = 0;
        while ((s = r.readLine()) != null) {
            s = s.trim();
            // Khối điều kiện theo trình duyệt: chỉ giữ phần dành cho Chromium trên di động.
            if (s.startsWith("!#if ")) {
                if (skip > 0 || !condition(s.substring(5).trim())) skip++;
                else skip = 0;
                if (skip == 0) depth++;
                continue;
            }
            if (s.startsWith("!#else")) {
                if (skip == 1) {
                    skip = 0;
                    depth++;
                } else if (skip == 0 && depth > 0) {
                    depth--;
                    skip = 1;
                }
                continue;
            }
            if (s.startsWith("!#endif")) {
                if (skip > 0) skip--;
                else if (depth > 0) depth--;
                continue;
            }
            if (skip > 0 || s.isEmpty() || s.charAt(0) == '!' || (s.charAt(0) == '[' && s.endsWith("]"))) continue;
            int d = s.lastIndexOf('$');
            if (d >= 0 && s.indexOf("badfilter", d) > 0) {
                badfilters.add(s.replace(",badfilter", "").replace("badfilter,", "").replace("$badfilter", ""));
                continue;
            }
            lines.add(s);
        }
        depth = 0;
        for (String l : lines) add(l);
    }

    private int depth;

    private static boolean condition(String c) {
        for (String part : c.split("\\|\\|")) {
            boolean all = true;
            for (String t : part.split("&&")) {
                t = t.trim().replaceAll("[()]", "");
                boolean neg = t.startsWith("!");
                if (neg) t = t.substring(1);
                boolean v = t.equals("env_chromium") || t.equals("env_mobile") || t.equals("cap_user_stylesheet")
                        || t.equals("adguard_app_android") || t.equals("true");
                all &= v != neg;
            }
            if (all) return true;
        }
        return false;
    }

    void add(String line) {
        int h = line.indexOf('#');
        while (h >= 0 && h + 1 < line.length()) {
            int e = h + 1;
            boolean exc = line.charAt(e) == '@';
            if (exc) e++;
            boolean proc = e < line.length() && line.charAt(e) == '?';
            if (proc) e++;
            if (e < line.length() && line.charAt(e) == '#' && (h == 0 || line.charAt(h - 1) != ' ')) {
                addCosmetic(line.substring(0, h), line.substring(e + 1), exc);
                return;
            }
            if (e < line.length() && (line.charAt(e) == '$' || line.charAt(e) == '%') && line.startsWith("#", e + 1)) return;
            h = line.indexOf('#', h + 1);
        }
        if (!badfilters.isEmpty() && badfilters.contains(line)) return;
        Rule r = parse(line);
        if (r != null) index(r);
    }

    private static int typeOf(String o) {
        switch (o) {
            case "script": return SCRIPT;
            case "image": return IMAGE;
            case "stylesheet": case "css": return CSS;
            case "xmlhttprequest": case "xhr": return XHR;
            case "subdocument": case "frame": return FRAME;
            case "media": return MEDIA;
            case "font": return FONT;
            case "websocket": return SOCKET;
            case "ping": case "beacon": return PING;
            case "other": return OTHER;
            case "object": case "object-subrequest": return OBJECT;
            case "popup": case "popunder": return POPUP;
            case "document": case "doc": return DOC;
            case "generichide": case "ghide": return GHIDE;
            case "elemhide": case "ehide": return EHIDE;
            default: return 0;
        }
    }

    private Rule parse(String s) {
        Rule r = new Rule();
        if (s.startsWith("@@")) {
            r.exception = true;
            s = s.substring(2);
        }
        String opts = "";
        int d = s.lastIndexOf('$');
        // Dấu $ ở cuối biểu thức chính quy không phải phần tuỳ chọn.
        if (d > 0 && !(s.startsWith("/") && s.endsWith("/")) && d + 1 < s.length() && s.charAt(d + 1) != '/') {
            opts = s.substring(d + 1);
            s = s.substring(0, d);
        }
        int yes = 0, no = 0;
        for (String o : opts.isEmpty() ? new String[0] : opts.split(",")) {
            o = o.trim();
            boolean neg = o.startsWith("~");
            if (neg) o = o.substring(1);
            int eq = o.indexOf('=');
            String v = eq < 0 ? "" : o.substring(eq + 1), k = eq < 0 ? o : o.substring(0, eq);
            int t = typeOf(k);
            if (t != 0) {
                if (neg) no |= t;
                else yes |= t;
            } else if (k.equals("third-party") || k.equals("3p") || k.equals("strict3p")) {
                r.party = neg ? 2 : 1;
            } else if (k.equals("first-party") || k.equals("1p") || k.equals("strict1p")) {
                r.party = neg ? 1 : 2;
            } else if (k.equals("domain") || k.equals("from")) {
                List<String> in = new ArrayList<String>(), out = new ArrayList<String>();
                for (String x : v.toLowerCase(Locale.ROOT).split("\\|")) {
                    if (x.startsWith("/")) return null;
                    if (x.startsWith("~")) out.add(x.substring(1));
                    else if (!x.isEmpty()) in.add(x);
                }
                if (!in.isEmpty()) r.in = in.toArray(new String[0]);
                if (!out.isEmpty()) r.out = out.toArray(new String[0]);
            } else if (k.equals("denyallow")) {
                r.deny = v.toLowerCase(Locale.ROOT).split("\\|");
            } else if (k.equals("important")) {
                r.important = true;
            } else if (k.equals("all")) {
                yes |= NORMAL | POPUP | DOC;
            } else if (k.equals("redirect") || k.equals("rewrite")) {
                int c = v.indexOf(':');
                r.redirect = c < 0 ? v : v.substring(0, c);
            } else if (k.equals("empty") || k.equals("mp4")) {
                r.redirect = k;
            } else if (!k.equals("match-case") && !k.equals("_") && !k.isEmpty()) {
                return null; // tuỳ chọn không hỗ trợ: bỏ cả luật để không chặn nhầm
            }
        }
        if (yes != 0) r.types = yes & ~no;
        else if (no != 0) r.types = NORMAL & ~no;
        if (r.types == 0) return null;

        if (s.length() > 2 && s.startsWith("/") && s.endsWith("/")) {
            try {
                r.regex = Pattern.compile(s.substring(1, s.length() - 1), Pattern.CASE_INSENSITIVE);
            } catch (PatternSyntaxException e) {
                return null;
            }
            r.pattern = "";
            return r;
        }
        s = s.toLowerCase(Locale.ROOT);
        if (s.startsWith("||")) {
            r.host = true;
            s = s.substring(2);
        } else if (s.startsWith("|")) {
            r.start = true;
            s = s.substring(1);
        }
        if (s.endsWith("|")) {
            r.end = true;
            s = s.substring(0, s.length() - 1);
        }
        while (!r.host && !r.start && s.startsWith("*")) s = s.substring(1);
        while (!r.end && s.endsWith("*")) s = s.substring(0, s.length() - 1);
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 126 || s.charAt(i) <= 32) return null;
        r.pattern = s;
        // Luật không có mẫu phải giới hạn theo trang, nếu không sẽ khớp mọi thứ.
        if (s.length() < 2 && r.in == null) return null;
        return r;
    }

    private void index(Rule r) {
        network++;
        String p = r.pattern;
        if (r.regex == null && r.host && p.endsWith("^") && DomainHash.isDomain(p.substring(0, p.length() - 1))) {
            String d = p.substring(0, p.length() - 1);
            boolean plain = !r.exception && !r.important && r.types == NORMAL && r.party == 0 && r.in == null
                    && r.out == null && r.deny == null && r.redirect == null;
            Rule x = plain ? PLAIN : r;
            x.host = true;
            Object old = hosts.get(d);
            if (old == null) {
                hosts.put(d, x);
            } else if (old instanceof Rule) {
                if (old != x) hosts.put(d, new ArrayList<Rule>(Arrays.asList((Rule) old, x)));
            } else {
                @SuppressWarnings("unchecked") List<Rule> l = (List<Rule>) old;
                l.add(x);
            }
            return;
        }
        List<Rule> best = null;
        int bestToken = 0;
        if (r.regex == null) {
            int i = 0, n = p.length();
            while (i < n) {
                if (!word(p.charAt(i))) {
                    i++;
                    continue;
                }
                int from = i, hash = 0;
                while (i < n && word(p.charAt(i))) hash = hash * 31 + p.charAt(i++);
                boolean left = from == 0 ? r.host || r.start : p.charAt(from - 1) != '*';
                boolean right = i == n ? r.end : p.charAt(i) != '*';
                if (!left || !right || i - from < 2) continue;
                List<Rule> b = tokens.get(hash);
                int size = b == null ? 0 : b.size();
                if (best == null || size < best.size()) {
                    best = b == null ? new ArrayList<Rule>(1) : b;
                    bestToken = hash;
                    if (size == 0) break;
                }
            }
        }
        if (best == null) {
            loose.add(r);
        } else {
            best.add(r);
            tokens.put(bestToken, best);
        }
    }

    private static boolean word(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9';
    }

    // ---------- so khớp yêu cầu

    /** Có luật ngoại lệ nói rõ là phải cho qua. */
    public static final Block ALLOWED = new Block(null);

    public Block match(String url, String page, int types) {
        Block b = decide(url, page, types);
        return b == ALLOWED ? null : b;
    }

    /** Đoán loại yêu cầu từ đuôi đường dẫn và tiêu đề Accept, vì WebView không nói thẳng. */
    public static int guess(String url, String accept, boolean range) {
        int e = 0;
        while (e < url.length() && url.charAt(e) != '?' && url.charAt(e) != '#') e++;
        String path = url.substring(0, e).toLowerCase(Locale.ROOT);
        String x = path.substring(Math.max(path.lastIndexOf('.'), path.lastIndexOf('/')) + 1);
        if (accept == null) accept = "";
        if (accept.startsWith("image/")) return IMAGE;
        if (accept.startsWith("text/css")) return CSS;
        if (accept.contains("text/html")) return FRAME;
        switch (x) {
            case "js": case "mjs": return SCRIPT;
            case "css": return CSS;
            case "png": case "jpg": case "jpeg": case "gif": case "webp": case "svg": case "ico": case "avif": return IMAGE;
            case "woff": case "woff2": case "ttf": case "otf": return FONT;
            case "mp4": case "webm": case "mp3": case "m4a": case "ts": case "m4s": return MEDIA | XHR;
            case "m3u8": case "json": case "xml": case "txt": return XHR;
            default: return range ? MEDIA | XHR : accept.contains("json") ? XHR : SCRIPT | XHR | OTHER;
        }
    }

    /**
     * types là các loại có thể của yêu cầu; WebView không cho biết loại chính xác nên có thể gồm nhiều bit.
     * Trả về null nếu không luật nào nói tới.
     */
    public Block decide(String url, String page, int types) {
        String u = url.toLowerCase(Locale.ROOT);
        int hs = hostStart(u);
        if (hs < 0) return null;
        String host = host(u), src = page == null ? "" : host(page.toLowerCase(Locale.ROOT));
        boolean third = !src.isEmpty() && !site(host).equals(site(src));
        Rule block = null, important = null;
        boolean allowed = false;

        String d = host;
        while (true) {
            Object o = hosts.get(d);
            if (o instanceof Rule) {
                Rule r = (Rule) o;
                if (applies(r, host, src, third, types)) {
                    if (r.exception) allowed = true;
                    else if (r.important) important = r;
                    else block = pick(block, r);
                }
            } else if (o != null) {
                @SuppressWarnings("unchecked") List<Rule> l = (List<Rule>) o;
                for (Rule r : l) {
                    if (!applies(r, host, src, third, types)) continue;
                    if (r.exception) allowed = true;
                    else if (r.important) important = r;
                    else block = pick(block, r);
                }
            }
            int dot = d.indexOf('.');
            if (dot < 0) break;
            d = d.substring(dot + 1);
        }
        int i = 0, n = u.length();
        while (i < n) {
            if (!word(u.charAt(i))) {
                i++;
                continue;
            }
            int hash = 0;
            while (i < n && word(u.charAt(i))) hash = hash * 31 + u.charAt(i++);
            List<Rule> l = tokens.get(hash);
            if (l == null) continue;
            for (Rule r : l) {
                if (!r.exception && !r.important && block != null && r.redirect == null) continue;
                if (!applies(r, host, src, third, types) || !matches(r, u, hs, host.length())) continue;
                if (r.exception) allowed = true;
                else if (r.important) important = r;
                else block = pick(block, r);
            }
        }
        for (Rule r : loose) {
            if (!r.exception && !r.important && block != null) continue;
            if (!applies(r, host, src, third, types) || !matches(r, u, hs, host.length())) continue;
            if (r.exception) allowed = true;
            else if (r.important) important = r;
            else block = pick(block, r);
        }
        Rule hit = important != null ? important : allowed ? null : block;
        if (hit == null) return allowed ? ALLOWED : null;
        return hit.redirect == null ? BLOCK : new Block(hit.redirect);
    }

    private static Rule pick(Rule a, Rule b) {
        return a == null || (a.redirect == null && b.redirect != null) ? b : a;
    }

    private static boolean applies(Rule r, String host, String src, boolean third, int types) {
        if ((r.types & types) == 0) return false;
        if (r.party != 0 && (r.party == 1) != third) return false;
        if (r.in != null && !any(r.in, src)) return false;
        if (r.out != null && any(r.out, src)) return false;
        return r.deny == null || !any(r.deny, host);
    }

    private static boolean any(String[] list, String host) {
        for (String d : list) if (under(host, d)) return true;
        return false;
    }

    /** host là d, là miền con của d, hoặc khớp dạng "ten.*". */
    static boolean under(String host, String d) {
        if (d.endsWith(".*")) {
            String base = d.substring(0, d.length() - 2), name = withoutSuffix(host);
            return name.equals(base) || name.endsWith("." + base);
        }
        return host.endsWith(d) && (host.length() == d.length() || host.charAt(host.length() - d.length() - 1) == '.');
    }

    private static boolean matches(Rule r, String u, int hs, int hostLen) {
        if (r.regex != null) return r.regex.matcher(u).find();
        String p = r.pattern;
        if (p.isEmpty()) return true;
        if (r.start) return glob(u, 0, p, r.end);
        if (r.host) {
            int at = hs;
            while (true) {
                if (glob(u, at, p, r.end)) return true;
                int dot = u.indexOf('.', at);
                if (dot < 0 || dot >= hs + hostLen) return false;
                at = dot + 1;
            }
        }
        char c = p.charAt(0);
        for (int at = 0; at <= u.length(); at++) {
            if (c != '^' && c != '*') {
                at = u.indexOf(c, at);
                if (at < 0) return false;
            }
            if (glob(u, at, p, r.end)) return true;
        }
        return false;
    }

    /** So mẫu có * và ^ kể từ vị trí ui. */
    private static boolean glob(String u, int ui, String p, boolean end) {
        int pi = 0, starP = -1, starU = -1, un = u.length(), pn = p.length();
        while (true) {
            if (pi == pn) {
                if (!end || ui == un) return true;
            } else {
                char c = p.charAt(pi);
                if (c == '*') {
                    starP = ++pi;
                    starU = ui;
                    continue;
                }
                if (ui < un ? (c == '^' ? separator(u.charAt(ui)) : c == u.charAt(ui)) : c == '^') {
                    pi++;
                    if (ui < un) ui++;
                    else if (pi < pn) return false;
                    continue;
                }
            }
            if (starP < 0 || ++starU > un) return false;
            pi = starP;
            ui = starU;
        }
    }

    private static boolean separator(char c) {
        return !(word(c) || c == '_' || c == '-' || c == '.' || c == '%');
    }

    // ---------- tên miền

    private static int hostStart(String u) {
        int p = u.indexOf("://");
        if (p < 0 || p > 10) return -1;
        p += 3;
        int slash = u.indexOf('/', p), at = u.indexOf('@', p);
        return at > 0 && (slash < 0 || at < slash) ? at + 1 : p;
    }

    public static String host(String url) {
        int p = hostStart(url);
        if (p < 0) return "";
        int e = p;
        while (e < url.length() && "/?#:".indexOf(url.charAt(e)) < 0) e++;
        return url.substring(p, e).toLowerCase(Locale.ROOT);
    }

    private static final Set<String> SECOND = new HashSet<String>(Arrays.asList(
            "com net org gov edu co ac or ne go info biz name pro health int mil nom gob gouv in web my io".split(" ")));

    /** Số ký tự của phần đuôi công cộng, ví dụ "com.vn" hoặc "net". */
    private static int suffixAt(String h) {
        int last = h.lastIndexOf('.');
        if (last < 0) return -1;
        int prev = h.lastIndexOf('.', last - 1);
        if (prev > 0 && h.length() - last - 1 == 2 && SECOND.contains(h.substring(prev + 1, last))) return prev;
        return last;
    }

    static String withoutSuffix(String h) {
        int i = suffixAt(h);
        return i < 0 ? h : h.substring(0, i);
    }

    /** Tên miền đăng ký: "a.b.tuoitre.com.vn" thành "tuoitre.com.vn". */
    public static String site(String h) {
        if (h.isEmpty() || Character.isDigit(h.charAt(h.length() - 1))) return h;
        int i = suffixAt(h);
        if (i < 0) return h;
        int dot = h.lastIndexOf('.', i - 1);
        return dot < 0 ? h : h.substring(dot + 1);
    }

    // ---------- ẩn phần tử và vá trang

    private static final String[] PROCEDURAL = {":has-text(", ":upward(", ":matches-css", ":remove(", ":remove-attr(",
            ":remove-class(", ":matches-path(", ":matches-attr(", ":min-text-length(", ":xpath(", ":watch-attr(", ":others(",
            ":matches-media(", ":matches-prop(", ":-abp-properties(", ":if(", ":if-not(", ":shadow("};

    private static String normalize(String s) {
        if (s.indexOf(':') < 0) return s;
        return s.replace(":-abp-has(", ":has(").replace(":-abp-contains(", ":has-text(").replace(":contains(", ":has-text(")
                .replace(":nth-ancestor(", ":upward(");
    }

    private static boolean procedural(String s) {
        if (s.indexOf(':') < 0) return false;
        for (String p : PROCEDURAL) if (s.contains(p)) return true;
        return false;
    }

    /** Bộ chọn hở ngoặc sẽ nuốt luôn mọi luật đứng sau trong cùng bảng kiểu, nên phải loại từ đầu. */
    static boolean balanced(String s) {
        int round = 0, square = 0;
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\') i++;
            else if (quote != 0) quote = c == quote ? 0 : quote;
            else if (c == '"' || c == '\'') quote = c;
            else if (c == '(') round++;
            else if (c == ')' && --round < 0) return false;
            else if (c == '[') square++;
            else if (c == ']' && --square < 0) return false;
            else if ((c == '{' || c == '}') && s.indexOf(":style(") < 0 && s.indexOf("has-text(") < 0) return false;
        }
        return round == 0 && square == 0 && quote == 0 || s.contains("has-text(");
    }

    private void addCosmetic(String domains, String body, boolean exception) {
        if (body.isEmpty() || body.charAt(0) == '^' || domains.startsWith("/")) return;
        boolean js = body.startsWith("+js(");
        if (js) {
            if (!body.endsWith(")")) return;
            body = "\u0001" + body.substring(4, body.length() - 1);
        } else {
            body = normalize(body);
            if (!balanced(body)) return;
        }
        List<String> in = new ArrayList<String>(), not = new ArrayList<String>();
        for (String d : domains.toLowerCase(Locale.ROOT).split(",")) {
            d = d.trim();
            if (d.startsWith("~")) not.add(d.substring(1));
            else if (!d.isEmpty()) in.add(d);
        }
        if (exception) {
            if (in.isEmpty() && !not.isEmpty()) return;
            if (in.isEmpty()) in.add("");
            for (String d : in) {
                Set<String> s = unhide.get(d);
                if (s == null) unhide.put(d, s = new HashSet<String>(4));
                s.add(body);
            }
            return;
        }
        if (js) scriptlets++;
        else cosmetic++;
        if (in.isEmpty()) {
            if (js || procedural(body) || body.contains(":style(")) return;
            generic.add(body);
            for (String d : not) {
                Set<String> s = unhide.get(d);
                if (s == null) unhide.put(d, s = new HashSet<String>(4));
                s.add(body);
            }
            return;
        }
        Object e = not.isEmpty() ? body : new Entry(body, not.toArray(new String[0]));
        for (String d : in) {
            List<Object> l = specific.get(d);
            if (l == null) specific.put(d, l = new ArrayList<Object>(2));
            l.add(e);
        }
    }

    /** Bộ chọn áp dụng cho mọi trang, đã trừ các ngoại lệ chung. */
    public Collection<String> generic() {
        Set<String> all = new LinkedHashSet<String>(generic);
        Set<String> off = unhide.get("");
        if (off != null) all.removeAll(off);
        return all;
    }

    private static List<String> keys(String host) {
        List<String> k = new ArrayList<String>();
        for (String d = host; ; ) {
            k.add(d);
            int i = suffixAt(d);
            if (i > 0) k.add(d.substring(0, i) + ".*");
            int dot = d.indexOf('.');
            if (dot < 0) break;
            d = d.substring(dot + 1);
        }
        return k;
    }

    /** Cấu hình cho một trang, dạng JSON để mã trong trang đọc. extra là các phần tử người dùng tự ẩn. */
    public String page(String url, Collection<String> extra) {
        String host = host(url);
        List<String> css = new ArrayList<String>(extra), proc = new ArrayList<String>(), js = new ArrayList<String>();
        Set<String> off = new HashSet<String>(), seen = new HashSet<String>();
        int flags = pageFlags(url);
        List<String> keys = keys(host);
        for (String k : keys) {
            Set<String> s = unhide.get(k);
            if (s != null) off.addAll(s);
        }
        if ((flags & EHIDE) == 0) {
            for (String k : keys) {
                List<Object> l = specific.get(k);
                if (l == null) continue;
                for (Object o : l) {
                    String b = o instanceof Entry ? ((Entry) o).body : (String) o;
                    if (o instanceof Entry && any(((Entry) o).not, host)) continue;
                    if (off.contains(b) || !seen.add(b)) continue;
                    if (b.charAt(0) == '\u0001') {
                        if (!off.contains("\u0001")) js.add(b.substring(1));
                    } else if (procedural(b) || b.contains(":style(")) {
                        proc.add(b);
                    } else {
                        css.add(b);
                    }
                }
            }
        }
        StringBuilder o = new StringBuilder(1024).append("{\"g\":").append((flags & (GHIDE | EHIDE)) == 0 ? 1 : 0);
        list(o, "c", css);
        list(o, "p", proc);
        List<String> x = new ArrayList<String>();
        for (String s : off) if (generic.contains(s)) x.add(s);
        list(o, "x", x);
        o.append(",\"s\":[");
        for (int i = 0; i < js.size(); i++) {
            if (i > 0) o.append(',');
            o.append('[');
            List<String> args = arguments(js.get(i));
            for (int k = 0; k < args.size(); k++) quote(k > 0 ? o.append(',') : o, args.get(k));
            o.append(']');
        }
        return o.append("]}").toString();
    }

    /** Trang được danh sách cho miễn lọc hoàn toàn, hoặc miễn ẩn phần tử. */
    public int pageFlags(String url) {
        int f = 0;
        for (int t : new int[]{DOC, GHIDE, EHIDE}) if (excepted(url, t)) f |= t;
        return f;
    }

    private boolean excepted(String url, int type) {
        String u = url.toLowerCase(Locale.ROOT), host = host(u);
        int hs = hostStart(u);
        if (hs < 0) return false;
        for (String d = host; ; ) {
            Object o = hosts.get(d);
            if (o instanceof Rule) {
                if (((Rule) o).exception && applies((Rule) o, host, host, false, type)) return true;
            } else if (o != null) {
                @SuppressWarnings("unchecked") List<Rule> l = (List<Rule>) o;
                for (Rule r : l) if (r.exception && applies(r, host, host, false, type)) return true;
            }
            int dot = d.indexOf('.');
            if (dot < 0) break;
            d = d.substring(dot + 1);
        }
        int i = 0, n = u.length();
        while (i < n) {
            if (!word(u.charAt(i))) {
                i++;
                continue;
            }
            int hash = 0;
            while (i < n && word(u.charAt(i))) hash = hash * 31 + u.charAt(i++);
            List<Rule> l = tokens.get(hash);
            if (l == null) continue;
            for (Rule r : l) if (r.exception && applies(r, host, host, false, type) && matches(r, u, hs, host.length())) return true;
        }
        for (Rule r : loose) if (r.exception && applies(r, host, host, false, type) && matches(r, u, hs, host.length())) return true;
        return false;
    }

    /** Tách tham số theo dấu phẩy; "\\," là dấu phẩy thật; tham số có thể nằm trong ngoặc kép. */
    static List<String> arguments(String s) {
        List<String> r = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i <= s.length(); i++) {
            char c = i < s.length() ? s.charAt(i) : ',';
            if (c == '\\' && i + 1 < s.length() && s.charAt(i + 1) == ',') {
                b.append(',');
                i++;
            } else if (c == ',') {
                String a = b.toString().trim();
                char q = a.isEmpty() ? 0 : a.charAt(0);
                if (a.length() > 1 && (q == '\'' || q == '"' || q == '`') && a.charAt(a.length() - 1) == q) a = a.substring(1, a.length() - 1);
                r.add(a);
                b.setLength(0);
            } else {
                b.append(c);
            }
        }
        return r;
    }

    private static void list(StringBuilder o, String key, Collection<String> v) {
        o.append(",\"").append(key).append("\":[");
        boolean first = true;
        for (String s : v) {
            if (!first) o.append(',');
            first = false;
            quote(o, s);
        }
        o.append(']');
    }

    public static StringBuilder quote(StringBuilder o, String s) {
        o.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') o.append('\\').append(c);
            else if (c < 32 || c == '\u2028' || c == '\u2029' || c == '<') o.append(String.format("\\u%04x", (int) c));
            else o.append(c);
        }
        return o.append('"');
    }
}
