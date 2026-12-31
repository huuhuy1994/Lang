package com.huuhuy.lang.core;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Một danh sách chặn đã biên dịch: phần chặn và phần ngoại lệ. */
public final class FilterList {
    private static final int MAGIC = 0x4C414E32; // LAN2
    public final DomainSet block;
    public final DomainSet allow;
    /** Luật có dấu * , biểu thức chính quy hoặc ngoại lệ kèm theo; thường chỉ vài trăm. */
    private final List<Pattern2> patterns = new ArrayList<Pattern2>();
    private final List<Pattern> addresses = new ArrayList<Pattern>();
    private final List<String> extra;

    public FilterList(DomainSet block, DomainSet allow) {
        this(block, allow, Collections.<String>emptyList());
    }

    private FilterList(DomainSet block, DomainSet allow, List<String> extra) {
        this.block = block;
        this.allow = allow;
        this.extra = extra;
        for (String x : extra) {
            try {
                if (x.startsWith("ip:")) addresses.add(Pattern.compile(x.substring(3)));
                else patterns.add(new Pattern2(x));
            } catch (PatternSyntaxException ignored) {
                // luật viết sai trong danh sách, bỏ qua
            }
        }
    }

    /** Một luật nâng cao, lưu dạng "loại:mẫu" hoặc "loại:mẫu|miền trừ ra|...". */
    private static final class Pattern2 {
        final boolean exception;
        final String need;
        final Pattern regex;
        final DomainSet except;

        Pattern2(String x) {
            exception = x.startsWith("@");
            if (exception) x = x.substring(1);
            String body = x.substring(3);
            if (x.startsWith("re:")) {
                need = "";
                regex = Pattern.compile(body);
                except = DomainSet.EMPTY;
                return;
            }
            String[] parts = body.split("\\|");
            except = parts.length < 2 ? DomainSet.EMPTY : DomainSet.of(Arrays.asList(parts).subList(1, parts.length));
            String longest = "";
            StringBuilder r = new StringBuilder("(?:^|.*\\.)");
            String[] lits = parts[0].split("\\*", -1);
            for (int i = 0; i < lits.length; i++) {
                if (i > 0) r.append(".*");
                r.append(Pattern.quote(lits[i]));
                if (lits[i].length() > longest.length()) longest = lits[i];
            }
            need = longest;
            regex = Pattern.compile(r.toString());
        }

        boolean matches(String d) {
            return d.contains(need) && regex.matcher(d).matches() && !except.matches(d);
        }
    }

    public int size() {
        return block.size() + patterns.size() + addresses.size();
    }

    public boolean blocks(String domain) {
        if (block.matches(domain)) return true;
        for (Pattern2 p : patterns) if (!p.exception && p.matches(domain)) return true;
        return false;
    }

    public boolean allows(String domain) {
        if (allow.matches(domain)) return true;
        for (Pattern2 p : patterns) if (p.exception && p.matches(domain)) return true;
        return false;
    }

    public boolean blocksAddress(String ip) {
        for (Pattern p : addresses) if (p.matcher(ip).find()) return true;
        return false;
    }

    boolean hasAddresses() {
        return !addresses.isEmpty();
    }

    public void write(OutputStream os) throws IOException {
        DataOutputStream out = new DataOutputStream(os);
        out.writeInt(MAGIC);
        block.write(out);
        allow.write(out);
        out.writeInt(extra.size());
        for (String x : extra) out.writeUTF(x);
        out.flush();
    }

    public static FilterList read(InputStream is) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(is, 65536));
        if (in.readInt() != MAGIC) throw new IOException("bad list file");
        DomainSet b = DomainSet.read(in), a = DomainSet.read(in);
        int n = in.readInt();
        if (n < 0 || n > 200000) throw new IOException("bad list file");
        List<String> x = new ArrayList<String>(n);
        while (n-- > 0) x.add(in.readUTF());
        return new FilterList(b, a, x);
    }

    /** Đọc được định dạng hosts, danh sách tên miền thuần và cú pháp AdBlock/AdGuard DNS. */
    public static FilterList parse(InputStream is) throws IOException {
        Parser p = new Parser();
        BufferedReader r = new BufferedReader(new InputStreamReader(is, "UTF-8"), 65536);
        String line;
        while ((line = r.readLine()) != null) p.line(line.trim());
        return p.build();
    }

    private static final class Parser {
        private static final int MAX_EXTRA = 5000;
        final DomainSet.Builder block = new DomainSet.Builder(), allow = new DomainSet.Builder(), bad = new DomainSet.Builder();
        final List<String> extra = new ArrayList<String>();

        FilterList build() {
            DomainSet off = bad.build();
            block.removeAll(off);
            allow.removeAll(off);
            return new FilterList(block.build(), allow.build(), extra);
        }

        void line(String line) {
            if (line.isEmpty()) return;
            char c = line.charAt(0);
            if (c == '#' || c == '!' || c == '[' || c == '<') return;
            boolean exception = line.startsWith("@@");
            if (exception) line = line.substring(2);
            if (line.startsWith("||")) {
                adblock(line.substring(2), exception);
                return;
            }
            if (line.startsWith("/")) {
                regex(line, exception);
                return;
            }
            if (exception || c == '|') return;

            int hash = line.indexOf('#');
            if (hash >= 0) line = line.substring(0, hash).trim();
            String[] parts = line.split("\\s+");
            int from = isSinkAddress(parts[0]) ? 1 : 0;
            if (from == 0 && parts.length > 1) return;
            for (int i = from; i < parts.length; i++) {
                String d = clean(parts[i]);
                if (d != null && !d.equals("localhost.localdomain")) block.add(d);
            }
        }

        private void add(String x) {
            if (extra.size() < MAX_EXTRA && x.length() < 2000) extra.add(x);
        }

        private void regex(String line, boolean exception) {
            int end = line.lastIndexOf('/');
            if (end < 2 || (end < line.length() - 1 && !line.startsWith("$important", end + 1))) return;
            String re = line.substring(1, end);
            boolean ip = true;
            for (int i = 0; i < re.length(); i++) {
                char c = re.charAt(i);
                if (Character.isLetter(c) && !(c == 'd' && i > 0 && re.charAt(i - 1) == '\\')) ip = false;
            }
            if (ip) {
                if (!exception && !re.endsWith(":")) add("ip:" + re);
            } else {
                add((exception ? "@re:" : "re:") + "(?i).*(?:" + re + ").*");
            }
        }

        private void adblock(String s, boolean exception) {
            int dollar = s.indexOf('$');
            String opts = dollar < 0 ? "" : s.substring(dollar + 1);
            String body = (dollar < 0 ? s : s.substring(0, dollar)).toLowerCase(Locale.ROOT);
            boolean isBad = false;
            String except = "";
            for (String o : opts.isEmpty() ? new String[0] : opts.split(",")) {
                if (o.equals("important") || o.equals("all") || o.equals("document")) continue;
                if (o.equals("badfilter")) isBad = true;
                else if (o.startsWith("denyallow=")) except = "|" + o.substring(10);
                else if (o.startsWith("dnsrewrite=") && !exception && !o.contains(";")) continue; // trỏ sang trang chặn của AdGuard
                else return; // luật chỉ áp dụng cho một phần truy vấn: bỏ qua để không chặn nhầm
            }
            if (body.endsWith("|")) body = body.substring(0, body.length() - 1);
            boolean closed = body.endsWith("^");
            if (closed) body = body.substring(0, body.length() - 1);
            if (body.startsWith("*.")) body = body.substring(2);
            String d = clean(body);
            if (d != null && except.isEmpty() && (closed || body.indexOf('*') < 0)) {
                (isBad ? bad : exception ? allow : block).add(d);
                return;
            }
            if (isBad || body.length() < 4) return;
            for (int i = 0; i < body.length(); i++) {
                char c = body.charAt(i);
                if (!(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '.' || c == '-' || c == '_' || c == '*')) return;
            }
            if (body.replaceAll("[*.]", "").length() < 3) return;
            add((exception ? "@wc:" : "wc:") + body + (closed ? "" : "*") + except);
        }

        private static String clean(String s) {
            String d = s.toLowerCase(Locale.ROOT);
            if (d.startsWith("*.")) d = d.substring(2);
            if (d.endsWith(".")) return null;
            return DomainHash.isDomain(d) ? d : null;
        }

        private static boolean isSinkAddress(String s) {
            return s.equals("0.0.0.0") || s.equals("127.0.0.1") || s.equals("::") || s.equals("::1") || s.equals("0");
        }
    }
}
