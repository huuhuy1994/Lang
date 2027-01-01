package com.huuhuy.lang;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import com.huuhuy.lang.core.Bypass;
import com.huuhuy.lang.core.DomainHash;
import com.huuhuy.lang.core.DomainSet;
import com.huuhuy.lang.core.FilterList;
import com.huuhuy.lang.core.OwnRules;
import com.huuhuy.lang.core.Pipeline;
import com.huuhuy.lang.core.Rules;
import com.huuhuy.lang.core.Schedule;
import com.huuhuy.lang.core.Upstream;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Trạng thái chung của app: cài đặt, bộ lọc, thống kê. Dùng chung giữa giao diện và dịch vụ VPN. */
final class Core implements Pipeline.Listener {
    private static final long DAY = 86400000L;
    private static Core instance;

    final Context ctx;
    final SharedPreferences prefs;
    final Stats stats;
    private final File listDir;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final ExecutorService net = Executors.newFixedThreadPool(2);
    private final Map<String, FilterList> loaded = new HashMap<String, FilterList>();
    private final Map<String, String> labels = new ConcurrentHashMap<String, String>();
    private final Set<String> busy = Collections.synchronizedSet(new HashSet<String>());
    private final Set<String> stale = Collections.synchronizedSet(new HashSet<String>());
    private final Map<String, Integer> counts = new ConcurrentHashMap<String, Integer>();
    private final AtomicBoolean rebuildQueued = new AtomicBoolean();

    private static final String OWN_URL = "https://raw.githubusercontent.com/huuhuy1994/Lang/main/app/src/main/assets/lang.txt";
    private volatile OwnRules own;
    private volatile int lastMinute;
    private volatile boolean timedOn;
    volatile long unlockedUntil;
    volatile Rules rules = Rules.NONE;
    volatile Pipeline pipeline;
    volatile Upstream upstream;
    volatile boolean running, starting;
    volatile long startedAt, pausedUntil;
    volatile String error;
    private volatile long nextAutoCheck;
    private volatile boolean rulesReady;

    static synchronized Core get(Context c) {
        if (instance == null) instance = new Core(c.getApplicationContext());
        return instance;
    }

    private Core(Context c) {
        ctx = c;
        prefs = c.getSharedPreferences("lang", Context.MODE_PRIVATE);
        stats = new Stats(c.getFilesDir());
        catchCrashes();
        listDir = new File(c.getFilesDir(), "lists");
        listDir.mkdirs();
        rebuild();
    }

    // ---------- cài đặt

    /** Bản sao, vì tập mà SharedPreferences trả về không được phép sửa. */
    Set<String> set(String key) {
        return new TreeSet<String>(prefs.getStringSet(key, Collections.<String>emptySet()));
    }

    void toggleIn(String key, String value, boolean on) {
        Set<String> s = set(key);
        if (on) s.add(value);
        else s.remove(value);
        prefs.edit().putStringSet(key, s).apply();
    }

    boolean flag(String key, boolean def) {
        return prefs.getBoolean(key, def);
    }

    // ---------- máy chủ DNS

    synchronized void applyUpstream() {
        Upstream u;
        try {
            String kind = prefs.getString("dns", "cloudflare");
            u = Upstream.create(kind, prefs.getString("dns_" + kind, ""));
        } catch (IOException e) {
            Log.w(Compat.TAG, "upstream", e);
            try {
                u = Upstream.create("cloudflare", null);
            } catch (IOException impossible) {
                return;
            }
        }
        upstream = u;
        Pipeline p = pipeline;
        if (p != null) p.setUpstream(u);
    }

    private volatile long dnsCheckAt;

    /** Tự đổi khi chậm: cứ mười phút đo một lần khi máy đang dùng mạng, mất kết nối thì thử lại sau một phút. */
    void maybeFasterDns() {
        if (!flag("dnsauto", false)) return;
        final Upstream u = upstream;
        final String kind = prefs.getString("dns", "cloudflare");
        if (u == null || !java.util.Arrays.asList(Upstream.SWAP).contains(kind)) return;
        long now = System.currentTimeMillis();
        if (now < dnsCheckAt - (u.error() != null ? 540000 : 0)) return;
        dnsCheckAt = now + 600000;
        net.execute(new Runnable() {
            @Override
            public void run() {
                long mine = time(u);
                if (mine > 0 && mine <= 150) return;
                long[] t = new long[Upstream.SWAP.length];
                for (int i = 0; i < t.length; i++) t[i] = Upstream.SWAP[i].equals(kind) ? -1 : time(Upstream.SWAP[i]);
                int k = Upstream.better(mine, t);
                // Trong lúc đo, người dùng có thể đã tự chọn máy khác
                if (k < 0 || upstream != u || !flag("dnsauto", false)) return;
                Log.i(Compat.TAG, "dns " + kind + " " + mine + " ms -> " + Upstream.SWAP[k] + " " + t[k] + " ms");
                prefs.edit().putString("dns", Upstream.SWAP[k]).putLong("dnsSwapAt", System.currentTimeMillis()).apply();
                applyUpstream();
            }
        });
    }

    private static long time(Upstream u) {
        try {
            return u.measure();
        } catch (IOException e) {
            return -1;
        }
    }

    private static long time(String kind) {
        try {
            Upstream u = Upstream.create(kind, null);
            try {
                return time(u);
            } finally {
                u.reset();
            }
        } catch (IOException e) {
            return -1;
        }
    }

    // ---------- bộ lọc

    List<Catalog.Source> sources() {
        List<Catalog.Source> l = new ArrayList<Catalog.Source>();
        Collections.addAll(l, Catalog.SOURCES);
        try {
            JSONArray a = new JSONArray(prefs.getString("custom", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Catalog.Source(o.getString("id"), "custom", o.getString("name"), o.getString("url"),
                        o.getString("url"), null, true));
            }
        } catch (JSONException e) {
            Log.w(Compat.TAG, "custom lists", e);
        }
        return l;
    }

    boolean isOn(Catalog.Source s) {
        return prefs.getBoolean("list_" + s.id, s.on);
    }

    private JSONObject meta(String id) {
        try {
            return new JSONObject(prefs.getString("meta_" + id, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    File webFile(String id) {
        return new File(listDir, id + ".txt");
    }

    /** Khi máy đặt DNS riêng tư, chặn máy chủ DNS lạ sẽ làm mất mạng, nên tạm ngưng phần này. */
    boolean bypassOn() {
        return flag("bypass", true) && Compat.privateDns(ctx) == null;
    }

    private File file(String id) {
        return new File(listDir, id + ".bin");
    }

    /** Dựng lại bộ luật ở luồng nền; nhiều yêu cầu liên tiếp được gộp làm một. */
    void rebuild() {
        if (!rebuildQueued.compareAndSet(false, true)) return;
        work.execute(new Runnable() {
            @Override
            public void run() {
                rebuildQueued.set(false);
                try {
                    rebuildNow();
                } catch (RuntimeException e) {
                    Log.e(Compat.TAG, "rebuild", e);
                } catch (OutOfMemoryError e) {
                    error = "Máy không đủ bộ nhớ cho các bộ lọc đang bật. Hãy tắt bớt bộ lọc lớn.";
                } finally {
                    synchronized (Core.this) {
                        rulesReady = true;
                        Core.this.notifyAll();
                    }
                }
            }
        });
    }

    /** Chờ bộ luật nạp xong lần đầu để không có truy vấn nào lọt qua lúc mới bật. */
    void awaitRules() throws InterruptedException {
        synchronized (this) {
            long end = System.currentTimeMillis() + 8000;
            while (!rulesReady && System.currentTimeMillis() < end) wait(500);
        }
    }

    private void rebuildNow() {
        synchronized (stale) {
            loaded.keySet().removeAll(stale);
            stale.clear();
        }
        List<Rules.Named> lists = new ArrayList<Rules.Named>();
        OwnRules mine = ownRules();
        if (mine != null) lists.add(new Rules.Named("Lặng", mine.dns));
        timedOn = schedule().active(Calendar.getInstance());
        Set<String> blockedApps = set("services");
        if (timedOn) blockedApps.addAll(set("timed"));
        Set<String> keep = new HashSet<String>();
        for (Catalog.Source s : sources()) {
            if (!isOn(s) || s.group.equals("web")) continue;
            FilterList f = loaded.get(s.id);
            if (f == null) f = read(s);
            if (f == null) continue;
            loaded.put(s.id, f);
            counts.put(s.id, f.size());
            keep.add(s.id);
            lists.add(new Rules.Named(s.name, f));
        }
        loaded.keySet().retainAll(keep);
        Rules r = new Rules(DomainSet.of(set("allow")), DomainSet.of(set("deny")), lists,
                Catalog.services(blockedApps), flag("safesearch", false), flag("safeyoutube", false), flag("cname", true), bypassOn() ? Bypass.HOSTS : null, flag("lookalike", true));
        r.adoptCount(rules);
        rules = r;
        Pipeline p = pipeline;
        if (p != null) p.setRules(r);
        r.distinct();
    }

    private FilterList read(Catalog.Source s) {
        File f = file(s.id);
        if (f.exists()) {
            try {
                InputStream in = new FileInputStream(f);
                try {
                    return FilterList.read(in);
                } finally {
                    in.close();
                }
            } catch (IOException e) {
                Log.w(Compat.TAG, "list " + s.id, e);
                f.delete();
            }
        }
        if (s.asset == null) return null;
        try {
            InputStream in = ctx.getAssets().open(s.asset);
            try {
                return FilterList.read(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            Log.w(Compat.TAG, "asset " + s.asset, e);
            return null;
        }
    }

    JSONArray lists() throws JSONException {
        JSONArray a = new JSONArray();
        for (Catalog.Source s : sources()) {
            JSONObject m = meta(s.id);
            JSONObject o = new JSONObject().put("id", s.id).put("group", s.group).put("name", s.name).put("desc", s.desc)
                    .put("on", isOn(s)).put("busy", busy.contains(s.id)).put("ready", s.asset != null || file(s.id).exists() || webFile(s.id).exists())
                    .put("n", counts.containsKey(s.id) ? counts.get(s.id) : m.optInt("n")).put("t", m.optLong("t"));
            if (m.has("err")) o.put("err", m.optString("err"));
            a.put(o);
        }
        return a;
    }

    String listError(String id) {
        JSONObject m = meta(id);
        return m.has("err") ? m.optString("err") : null;
    }

    boolean updating() {
        return !busy.isEmpty();
    }

    void setList(String id, boolean on) {
        prefs.edit().putBoolean("list_" + id, on).apply();
        for (Catalog.Source s : sources()) {
            if (!s.id.equals(id)) continue;
            if (on && missing(s)) {
                queue(s);
                return;
            }
            if (s.group.equals("web")) {
                WebFilter.changed();
                return;
            }
        }
        rebuild();
    }

    String addList(String name, String url) throws JSONException {
        url = url.trim();
        if (!url.matches("https://[^\\s/]+\\.[^\\s]+")) return "Đường dẫn phải bắt đầu bằng https://";
        for (Catalog.Source s : sources()) if (url.equals(s.url)) return "Danh sách này đã có";
        String id = "c" + Long.toHexString(System.currentTimeMillis());
        name = name.trim();
        if (name.isEmpty()) name = url.replaceFirst("https://", "").split("/")[0];
        JSONArray a = new JSONArray(prefs.getString("custom", "[]"));
        a.put(new JSONObject().put("id", id).put("name", name).put("url", url));
        prefs.edit().putString("custom", a.toString()).apply();
        setList(id, true);
        return null;
    }

    void removeList(String id) throws JSONException {
        JSONArray a = new JSONArray(prefs.getString("custom", "[]")), b = new JSONArray();
        for (int i = 0; i < a.length(); i++) if (!a.getJSONObject(i).getString("id").equals(id)) b.put(a.get(i));
        prefs.edit().putString("custom", b.toString()).remove("list_" + id).remove("meta_" + id).apply();
        file(id).delete();
        rebuild();
    }

    void updateAll() {
        fetchOwn();
        for (Catalog.Source s : sources()) if (isOn(s)) queue(s);
    }

    /** Gọi thường xuyên được: chỉ thực sự làm khi có danh sách cũ hơn một ngày. */
    void maybeUpdate() {
        long now = System.currentTimeMillis();
        if (now < nextAutoCheck || !flag("autoupdate", true)) return;
        nextAutoCheck = now + 1800000;
        if (now - prefs.getLong("ownAt", 0) > DAY / 4) fetchOwn();
        for (Catalog.Source s : sources()) if (isOn(s) && (missing(s) || now - meta(s.id).optLong("t") > DAY)) queue(s);
    }

    /** Chưa có dữ liệu, hoặc dữ liệu cũ không còn đọc được sau khi nâng cấp app. */
    private boolean missing(Catalog.Source s) {
        return s.asset == null && !file(s.id).exists() && !webFile(s.id).exists();
    }

    /** Mở trình duyệt lần đầu: tải bộ lọc trang trước các danh sách khác. */
    void fetchWebLists() {
        for (Catalog.Source s : sources()) if (s.group.equals("web") && isOn(s) && missing(s)) queue(s);
    }

    private void queue(final Catalog.Source s) {
        if (!busy.add(s.id)) return;
        net.execute(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    try {
                        if (s.url.indexOf(' ') > 0) downloadAll(s);
                        else download(s, s.url);
                    } catch (IOException e) {
                        String mirror = mirror(s.url);
                        if (mirror == null || s.url.indexOf(' ') > 0) throw e;
                        download(s, mirror);
                    }
                } catch (IOException e) {
                    Log.w(Compat.TAG, "download " + s.id, e);
                    err = e instanceof ListException ? e.getMessage() : "Chưa tải được, kiểm tra kết nối mạng";
                } catch (OutOfMemoryError e) {
                    err = "Danh sách quá lớn so với bộ nhớ máy";
                } catch (RuntimeException e) {
                    Log.w(Compat.TAG, "download " + s.id, e);
                    err = "Không đọc được danh sách";
                }
                try {
                    JSONObject m = meta(s.id);
                    if (err == null) m.remove("err");
                    else m.put("err", err);
                    prefs.edit().putString("meta_" + s.id, m.toString()).apply();
                } catch (JSONException ignored) {
                    // chuỗi thường, không lỗi
                }
                busy.remove(s.id);
                if (!s.group.equals("web")) rebuild();
                else if (err == null) WebFilter.changed();
            }
        });
    }

    /** Vài nhà mạng chặn raw.githubusercontent.com, khi đó tải qua jsDelivr. */
    static String mirror(String url) {
        String ag = "https://raw.githubusercontent.com/AdguardTeam/FiltersRegistry/master/platforms/";
        if (url.startsWith(ag)) return "https://filters.adtidy.org/" + url.substring(ag.length());
        String p = "https://raw.githubusercontent.com/";
        if (!url.startsWith(p)) return null;
        String[] x = url.substring(p.length()).split("/", 4);
        return x.length < 4 ? null : "https://cdn.jsdelivr.net/gh/" + x[0] + "/" + x[1] + "@" + x[2] + "/" + x[3];
    }

    /** Bộ lọc gồm nhiều tệp: tải đủ cả rồi mới thay bản cũ. */
    private void downloadAll(Catalog.Source s) throws IOException {
        File all = new File(listDir, s.id + ".all"), part = new File(listDir, s.id + ".part");
        int n = 0;
        OutputStream out = new BufferedOutputStream(new FileOutputStream(all), 65536);
        try {
            for (String u : s.url.split(" ")) {
                n += fetchRules(u, part);
                InputStream in = new FileInputStream(part);
                try {
                    byte[] b = new byte[65536];
                    int k;
                    while ((k = in.read(b)) > 0) out.write(b, 0, k);
                } finally {
                    in.close();
                }
            }
        } finally {
            out.close();
            part.delete();
        }
        if (!all.renameTo(webFile(s.id))) throw new IOException("rename");
        try {
            JSONObject m = meta(s.id).put("n", n).put("t", System.currentTimeMillis());
            prefs.edit().putString("meta_" + s.id, m.toString()).apply();
        } catch (JSONException e) {
            throw new IOException(e.toString());
        }
    }

    private static int fetchRules(String url, File to) throws IOException {
        IOException first = null;
        for (String u : new String[]{url, mirror(url)}) {
            if (u == null) continue;
            HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(20000);
            try {
                if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                return copyRules(new Limited(new BufferedInputStream(c.getInputStream(), 65536)), to);
            } catch (IOException e) {
                if (first == null) first = e;
            } finally {
                c.disconnect();
            }
        }
        throw first;
    }

    private static final class ListException extends IOException {
        ListException(String m) {
            super(m);
        }
    }

    private void download(Catalog.Source s, String url) throws IOException {
        JSONObject m = meta(s.id);
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "Lang-AdBlock/1.0 (Android)");
        String tag = m.optString("etag");
        boolean web = s.group.equals("web");
        if (!tag.isEmpty() && (web ? webFile(s.id) : file(s.id)).exists()) c.setRequestProperty("If-None-Match", tag);
        try {
            int code = c.getResponseCode();
            if (code != 304) {
                if (code != 200) throw new IOException("HTTP " + code);
                InputStream in = new Limited(new BufferedInputStream(c.getInputStream(), 65536));
                File tmp = new File(listDir, s.id + ".tmp");
                int count;
                if (web) {
                    count = copyRules(in, tmp);
                    if (!tmp.renameTo(webFile(s.id))) throw new IOException("rename");
                } else {
                    FilterList f = FilterList.parse(in);
                    in.close();
                    count = f.size();
                    if (count == 0) throw new ListException("Không thấy tên miền nào trong danh sách này");
                    OutputStream o = new BufferedOutputStream(new FileOutputStream(tmp), 65536);
                    try {
                        f.write(o);
                    } finally {
                        o.close();
                    }
                    if (!tmp.renameTo(file(s.id))) throw new IOException("rename");
                }
                m.put("n", count);
                String etag = c.getHeaderField("ETag");
                if (etag == null) m.remove("etag");
                else m.put("etag", etag);
                stale.add(s.id);
            }
            m.put("t", System.currentTimeMillis());
            prefs.edit().putString("meta_" + s.id, m.toString()).apply();
        } catch (JSONException e) {
            throw new IOException(e.toString());
        } finally {
            c.disconnect();
        }
    }

    /** Giữ nguyên danh sách trang web dạng chữ, chỉ bỏ dòng ghi chú. */
    private static int copyRules(InputStream in, File to) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"), 65536);
        BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(to), "UTF-8"), 65536);
        int n = 0;
        boolean html = false;
        try {
            String s;
            while ((s = r.readLine()) != null) {
                if (n == 0 && s.trim().startsWith("<")) html = true;
                if (s.isEmpty() || (s.charAt(0) == '!' && !s.startsWith("!#"))) continue;
                w.write(s);
                w.write('\n');
                n++;
            }
        } finally {
            w.close();
            r.close();
        }
        if (n < 20 || html) throw new ListException("Tệp tải về không phải bộ lọc");
        return n;
    }

    private static final class Limited extends FilterInputStream {
        private long left = 100L << 20;

        Limited(InputStream in) {
            super(in);
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            int n = super.read(b, off, len);
            if (n > 0 && (left -= n) < 0) throw new ListException("Danh sách lớn hơn 100 MB");
            return n;
        }
    }

    // ---------- luật riêng của Lặng, cập nhật từ GitHub

    private File ownFile() {
        return new File(listDir, "own.txt");
    }

    /** Bản mới hơn giữa tệp tải về và tệp đi kèm app. */
    synchronized OwnRules ownRules() {
        if (own != null) return own;
        OwnRules a = null, b = null;
        try {
            InputStream in = ctx.getAssets().open("lang.txt");
            try {
                a = OwnRules.parse(in);
            } finally {
                in.close();
            }
        } catch (IOException e) {
            Log.w(Compat.TAG, "luật đi kèm", e);
        }
        if (ownFile().exists()) {
            try {
                InputStream in = new FileInputStream(ownFile());
                try {
                    b = OwnRules.parse(in);
                } finally {
                    in.close();
                }
            } catch (IOException e) {
                ownFile().delete();
            }
        }
        own = b != null && (a == null || b.version > a.version) ? b : a;
        return own;
    }

    private void fetchOwn() {
        prefs.edit().putLong("ownAt", System.currentTimeMillis()).apply();
        net.execute(new Runnable() {
            @Override
            public void run() {
                for (String u : new String[]{OWN_URL, mirror(OWN_URL)}) {
                    try {
                        if (takeOwn(u)) return;
                    } catch (IOException e) {
                        Log.i(Compat.TAG, "luật riêng: " + e.getMessage());
                    }
                }
            }
        });
    }

    /** Trả về true nếu máy chủ đã trả lời dứt khoát, kể cả khi chưa có tệp. */
    boolean takeOwn(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try {
            int code = c.getResponseCode();
            if (code == 404) return true;
            if (code != 200) throw new IOException("HTTP " + code);
            InputStream in = c.getInputStream();
            OwnRules n = OwnRules.parse(in);
            in.close();
            OwnRules now = ownRules();
            if (now != null && n.version <= now.version) return true;
            File tmp = new File(listDir, "own.tmp");
            FileOutputStream o = new FileOutputStream(tmp);
            o.write(n.text.getBytes("UTF-8"));
            o.close();
            if (!tmp.renameTo(ownFile())) throw new IOException("rename");
            own = n;
            rebuild();
            WebFilter.changed();
            return true;
        } finally {
            c.disconnect();
        }
    }

    // ---------- hẹn giờ

    Schedule schedule() {
        return new Schedule(prefs.getInt("schedFrom", 21 * 60), prefs.getInt("schedTo", 6 * 60), prefs.getInt("schedDays", 127));
    }

    /** Mỗi phút xem một lần đã tới giờ chặn hoặc hết giờ chặn chưa. */
    void timeCheck() {
        int m = (int) (System.currentTimeMillis() / 60000);
        if (m == lastMinute) return;
        lastMinute = m;
        if (!set("timed").isEmpty() && schedule().active(Calendar.getInstance()) != timedOn) rebuild();
    }

    // ---------- mã PIN

    boolean hasPin() {
        return prefs.contains("pin");
    }

    boolean locked() {
        return hasPin() && System.currentTimeMillis() > unlockedUntil;
    }

    private static byte[] hash(String pin, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
                    .generateSecret(new PBEKeySpec(pin.toCharArray(), salt, 20000, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 255));
        return s.toString();
    }

    /** null để bỏ mã. */
    void setPin(String pin) {
        SharedPreferences.Editor e = prefs.edit().remove("pinFails").remove("pinWait");
        if (pin == null) {
            e.remove("pin").remove("pinSalt").apply();
            return;
        }
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        e.putString("pinSalt", hex(salt)).putString("pin", hex(hash(pin, salt))).apply();
        unlockedUntil = System.currentTimeMillis() + 120000;
    }

    /** Trả về null nếu đúng, hoặc câu báo lỗi. Sai nhiều lần thì phải chờ lâu dần. */
    synchronized String unlock(String pin) {
        long now = System.currentTimeMillis(), wait = prefs.getLong("pinWait", 0) - now;
        if (wait > 0 && wait < DAY) return "Thử lại sau " + (wait / 1000 + 1) + " giây";
        String h = prefs.getString("pinSalt", "");
        byte[] salt = new byte[h.length() / 2];
        for (int i = 0; i < salt.length; i++) salt[i] = (byte) Integer.parseInt(h.substring(i * 2, i * 2 + 2), 16);
        if (MessageDigest.isEqual(hex(hash(pin, salt)).getBytes(), prefs.getString("pin", "").getBytes())) {
            prefs.edit().remove("pinFails").remove("pinWait").apply();
            unlockedUntil = now + 120000;
            return null;
        }
        int fails = prefs.getInt("pinFails", 0) + 1;
        SharedPreferences.Editor e = prefs.edit().putInt("pinFails", fails);
        if (fails >= 5) e.putLong("pinWait", now + Math.min(3600000L, 30000L << Math.min(10, fails - 5)));
        e.apply();
        return fails >= 5 ? "Sai nhiều lần, hãy chờ rồi thử lại" : "Mã chưa đúng";
    }

    // ---------- mức chặn, chấm điểm, chẩn đoán

    String level() {
        Set<String> on = new HashSet<String>();
        for (String id : Catalog.MANAGED.split(" ")) {
            for (Catalog.Source s : Catalog.SOURCES) if (s.id.equals(id) && isOn(s)) on.add(id);
        }
        for (String[] l : Catalog.LEVELS) {
            if (on.equals(new HashSet<String>(Arrays.asList(l[1].split(" "))))) return l[0];
        }
        return "custom";
    }

    void setLevel(String level) {
        for (String[] l : Catalog.LEVELS) {
            if (!l[0].equals(level)) continue;
            Set<String> want = new HashSet<String>(Arrays.asList(l[1].split(" ")));
            SharedPreferences.Editor e = prefs.edit();
            for (String id : Catalog.MANAGED.split(" ")) e.putBoolean("list_" + id, want.contains(id));
            e.apply();
            for (Catalog.Source s : Catalog.SOURCES) {
                if (want.contains(s.id) && missing(s)) queue(s);
            }
            WebFilter.changed();
            rebuild();
        }
    }

    /** Thử bộ luật hiện tại với các máy chủ quảng cáo phổ biến, chia theo nhóm. */
    JSONArray score() throws JSONException, IOException {
        Map<String, JSONObject> groups = new LinkedHashMap<String, JSONObject>();
        BufferedReader r = new BufferedReader(new InputStreamReader(ctx.getAssets().open("score.txt"), "UTF-8"));
        try {
            String s, group = "";
            while ((s = r.readLine()) != null) {
                if (s.startsWith("# ")) {
                    group = s.substring(2);
                    groups.put(group, new JSONObject().put("name", group).put("all", 0).put("hit", 0).put("miss", new JSONArray()));
                } else if (!s.isEmpty()) {
                    JSONObject g = groups.get(group);
                    g.put("all", g.getInt("all") + 1);
                    if (rules.check(s).blocked()) g.put("hit", g.getInt("hit") + 1);
                    else g.getJSONArray("miss").put(s);
                }
            }
        } finally {
            r.close();
        }
        JSONArray a = new JSONArray();
        for (JSONObject g : groups.values()) a.put(g);
        return a;
    }

    private File crashFile() {
        return new File(ctx.getFilesDir(), "crash.txt");
    }

    /** Ghi lại lỗi làm app đóng đột ngột vào máy, để bạn tự xem và sao chép; không gửi đi đâu. */
    private void catchCrashes() {
        final Thread.UncaughtExceptionHandler next = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    PrintWriter w = new PrintWriter(crashFile(), "UTF-8");
                    w.println(new java.util.Date() + ", luồng " + t.getName());
                    e.printStackTrace(w);
                    w.close();
                } catch (IOException ignored) {
                    // không ghi được thì thôi
                }
                if (next != null) next.uncaughtException(t, e);
            }
        });
    }

    String lastCrash() {
        if (!crashFile().exists()) return "";
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(crashFile()), "UTF-8"));
            StringBuilder b = new StringBuilder();
            String s;
            while ((s = r.readLine()) != null && b.length() < 6000) b.append(s).append('\n');
            r.close();
            return b.toString();
        } catch (IOException e) {
            return "";
        }
    }

    // ---------- luật riêng

    /** Trả về lỗi để hiển thị, hoặc null nếu xong. */
    String addRule(String kind, String text) {
        String d = DomainHash.normalize(text);
        if (d == null) return "Tên miền chưa đúng, ví dụ: quangcao.vn";
        boolean allow = kind.equals("allow");
        toggleIn(allow ? "deny" : "allow", d, false);
        toggleIn(allow ? "allow" : "deny", d, true);
        rebuild();
        return null;
    }

    void removeRule(String kind, String domain) {
        toggleIn(kind.equals("allow") ? "allow" : "deny", domain, false);
        rebuild();
    }

    // ---------- bật, tắt

    void setPaused(long until) {
        pausedUntil = until;
        Pipeline p = pipeline;
        if (p != null) p.setPausedUntil(until);
        LangVpnService s = LangVpnService.current;
        if (s != null) s.refreshNotification();
        LangTile.refresh(ctx);
    }

    boolean paused() {
        return pausedUntil > System.currentTimeMillis();
    }

    // ---------- tên ứng dụng

    String appLabel(String pkg) {
        String l = labels.get(pkg);
        if (l == null) {
            try {
                PackageManager pm = ctx.getPackageManager();
                l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (PackageManager.NameNotFoundException e) {
                l = pkg;
            }
            labels.put(pkg, l);
        }
        return l;
    }

    @Override
    public void onQuery(String name, int type, Rules.Verdict v, String app, int millis, boolean failed) {
        stats.add(name, type, v, app, millis, failed);
        maybeUpdate();
        maybeFasterDns();
        timeCheck();
        LangVpnService s = LangVpnService.current;
        if (s == null) return;
        s.onActivity(v.blocked());
        if (v.code == Rules.LOOKALIKE) s.warn(name, v.source);
    }

    int versionCode() {
        try {
            return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            return Integer.MAX_VALUE;
        }
    }

    JSONObject state() throws JSONException {
        timeCheck();
        JSONObject o = new JSONObject();
        OwnRules mine = own;
        if (mine != null && mine.appCode > versionCode()) o.put("newApp", mine.appName);
        o.put("on", running).put("starting", starting).put("startedAt", startedAt);
        o.put("paused", Math.max(0, pausedUntil - System.currentTimeMillis()));
        o.put("level", level()).put("webTotal", prefs.getLong("webTotal", 0));
        o.put("rules", rules.distinct()).put("updating", updating());
        if (error != null) o.put("error", error);
        String pd = Compat.privateDns(ctx);
        if (pd != null) o.put("pdns", pd);
        o.put("dns", prefs.getString("dns", "cloudflare"));
        Upstream u = upstream;
        if (u != null) {
            if (u.label() != null) o.put("dnsVia", u.label());
            if (u.error() != null) o.put("dnsError", u.error());
        }
        stats.fill(o);
        return o;
    }
}
