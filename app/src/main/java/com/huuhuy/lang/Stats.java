package com.huuhuy.lang;

import com.huuhuy.lang.core.Dns;
import com.huuhuy.lang.core.Rules;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bộ đếm và nhật ký. Số liệu lưu trên máy; nhật ký tên miền chỉ nằm trong bộ nhớ. */
final class Stats {
    private static final int LOG_MAX = 400;

    private static final class Row {
        long time;
        String name, source, app;
        int code, count, millis;
        boolean failed;
        String types;
    }

    private final File file;
    private String day = "";
    private int[] total = new int[24], blocked = new int[24];
    private Map<String, Integer> top = new HashMap<String, Integer>();
    private JSONObject history = new JSONObject();
    private long allTotal, allBlocked, since;
    private final LinkedList<Row> log = new LinkedList<Row>();
    private long version;
    private boolean dirty;
    private long lastSave;

    Stats(File dir) {
        file = new File(dir, "stats.json");
        since = System.currentTimeMillis();
        load();
        roll();
    }

    private static String today() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private void load() {
        if (!file.exists()) return;
        try {
            FileInputStream in = new FileInputStream(file);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            in.close();
            JSONObject j = new JSONObject(o.toString("UTF-8"));
            day = j.optString("day");
            allTotal = j.optLong("allTotal");
            allBlocked = j.optLong("allBlocked");
            since = j.optLong("since", since);
            history = j.optJSONObject("history");
            if (history == null) history = new JSONObject();
            JSONArray t = j.getJSONArray("total"), k = j.getJSONArray("blocked");
            for (int i = 0; i < 24; i++) {
                total[i] = t.optInt(i);
                blocked[i] = k.optInt(i);
            }
            JSONObject m = j.getJSONObject("top");
            for (Iterator<String> it = m.keys(); it.hasNext(); ) {
                String key = it.next();
                top.put(key, m.optInt(key));
            }
        } catch (IOException e) {
            reset();
        } catch (JSONException e) {
            reset();
        }
    }

    synchronized void reset() {
        day = today();
        total = new int[24];
        blocked = new int[24];
        top.clear();
        history = new JSONObject();
        allTotal = allBlocked = 0;
        since = System.currentTimeMillis();
        log.clear();
        version++;
        dirty = true;
    }

    private static int sum(int[] a) {
        int s = 0;
        for (int x : a) s += x;
        return s;
    }

    /** Sang ngày mới: cất tổng của ngày cũ, giữ 30 ngày. */
    private void roll() {
        String now = today();
        if (now.equals(day)) return;
        try {
            if (!day.isEmpty() && sum(total) > 0) {
                history.put(day, new JSONArray().put(sum(total)).put(sum(blocked)));
            }
            while (history.length() > 30) {
                String oldest = null;
                for (Iterator<String> it = history.keys(); it.hasNext(); ) {
                    String k = it.next();
                    if (oldest == null || k.compareTo(oldest) < 0) oldest = k;
                }
                history.remove(oldest);
            }
        } catch (JSONException ignored) {
            // số hợp lệ thì không xảy ra
        }
        day = now;
        total = new int[24];
        blocked = new int[24];
        top.clear();
        dirty = true;
    }

    private static String typeName(int t) {
        return t == Dns.A ? "A" : t == Dns.AAAA ? "AAAA" : t == Dns.HTTPS ? "HTTPS" : "#" + t;
    }

    /** Thời gian trả lời trung bình của máy chủ DNS, nghiêng về các lượt gần đây. */
    private float speed;

    synchronized void add(String name, int type, Rules.Verdict v, String app, int millis, boolean failed) {
        roll();
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        total[h]++;
        allTotal++;
        if (v.blocked()) {
            blocked[h]++;
            allBlocked++;
            Integer c = top.get(name);
            top.put(name, c == null ? 1 : c + 1);
            if (top.size() > 1500) prune();
        }
        if (!failed && !v.blocked() && millis > 0) speed = speed == 0 ? millis : speed * .92f + millis * .08f;
        long now = System.currentTimeMillis();
        version++;
        dirty = true;
        // Một lần mở trang thường hỏi cả A, AAAA và HTTPS: gộp thành một dòng cho dễ đọc.
        int look = 0;
        for (Row r : log) {
            if (++look > 12 || now - r.time > 5000) break;
            if (r.code == v.code && r.failed == failed && r.name.equals(name)) {
                r.count++;
                String t = typeName(type);
                if (!(" " + r.types + " ").contains(" " + t + " ")) r.types += " " + t;
                r.millis = Math.max(r.millis, millis);
                if (r.app == null) r.app = app;
                return;
            }
        }
        Row r = new Row();
        r.time = now;
        r.name = name;
        r.types = typeName(type);
        r.code = v.code;
        r.source = v.source != null ? v.source : v.target;
        r.app = app;
        r.count = 1;
        r.millis = millis;
        r.failed = failed;
        log.addFirst(r);
        if (log.size() > LOG_MAX) log.removeLast();
    }

    private void prune() {
        List<Map.Entry<String, Integer>> l = sorted();
        Map<String, Integer> m = new HashMap<String, Integer>();
        for (int i = 0; i < 500; i++) m.put(l.get(i).getKey(), l.get(i).getValue());
        top = m;
    }

    private List<Map.Entry<String, Integer>> sorted() {
        List<Map.Entry<String, Integer>> l = new ArrayList<Map.Entry<String, Integer>>(top.entrySet());
        Collections.sort(l, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                int c = b.getValue().compareTo(a.getValue());
                return c != 0 ? c : a.getKey().compareTo(b.getKey());
            }
        });
        return l;
    }

    synchronized int blockedToday() {
        roll();
        return sum(blocked);
    }

    synchronized void fill(JSONObject o) throws JSONException {
        roll();
        o.put("total", sum(total)).put("blocked", sum(blocked));
        JSONArray t = new JSONArray(), b = new JSONArray(), k = new JSONArray(), w = new JSONArray();
        for (int i = 0; i < 24; i++) {
            t.put(total[i]);
            b.put(blocked[i]);
        }
        List<Map.Entry<String, Integer>> l = sorted();
        for (int i = 0; i < Math.min(5, l.size()); i++) {
            k.put(new JSONObject().put("d", l.get(i).getKey()).put("n", l.get(i).getValue()));
        }
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, -6);
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (int i = 0; i < 7; i++) {
            String d = f.format(c.getTime());
            JSONArray h = d.equals(day) ? new JSONArray().put(sum(total)).put(sum(blocked)) : history.optJSONArray(d);
            w.put(new JSONObject().put("d", d).put("t", h == null ? 0 : h.optInt(0)).put("b", h == null ? 0 : h.optInt(1)));
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        o.put("ht", t).put("hb", b).put("top", k).put("week", w);
        o.put("ms", Math.round(speed));
        o.put("allTotal", allTotal).put("allBlocked", allBlocked).put("since", since).put("logv", version);
    }

    /** Các tên miền bị chặn trong vài phút gần đây, để tìm thủ phạm khi một ứng dụng chạy sai. */
    synchronized JSONArray recent(Core core, long window) throws JSONException {
        JSONArray a = new JSONArray();
        long now = System.currentTimeMillis();
        Map<String, JSONObject> seen = new HashMap<String, JSONObject>();
        for (Row r : log) {
            if (now - r.time > window) break;
            if (!new Rules.Verdict(r.code, null, null).blocked()) continue;
            JSONObject o = seen.get(r.name);
            if (o != null) {
                o.put("k", o.getInt("k") + r.count);
                continue;
            }
            o = new JSONObject().put("d", r.name).put("k", r.count).put("t", r.time).put("c", r.code);
            if (r.source != null) o.put("s", r.source);
            if (r.app != null) o.put("al", core.appLabel(r.app));
            o.put("by", new JSONArray(core.rules.sources(r.name)));
            seen.put(r.name, o);
            a.put(o);
        }
        return a;
    }

    /** Máy có cho biết ứng dụng nào gửi truy vấn hay không. */
    synchronized boolean knowsApps() {
        for (Row r : log) if (r.app != null) return true;
        return false;
    }

    synchronized int[] todayCounts() {
        roll();
        return new int[]{sum(total), sum(blocked)};
    }

    synchronized JSONArray log(Core core) throws JSONException {
        JSONArray a = new JSONArray();
        for (Row r : log) {
            JSONObject o = new JSONObject().put("t", r.time).put("n", r.name).put("q", r.types).put("c", r.code)
                    .put("k", r.count).put("ms", r.millis);
            if (r.source != null) o.put("s", r.source);
            if (r.app != null) o.put("a", r.app).put("al", core.appLabel(r.app));
            if (r.failed) o.put("f", 1);
            a.put(o);
        }
        return a;
    }

    /** Ghi xuống máy, tối đa mỗi 30 giây một lần trừ khi bắt buộc. */
    void save(boolean force) {
        String text;
        synchronized (this) {
            long now = System.currentTimeMillis();
            if (!dirty || (!force && now - lastSave < 30000)) return;
            lastSave = now;
            dirty = false;
            try {
                JSONObject j = new JSONObject().put("day", day).put("allTotal", allTotal).put("allBlocked", allBlocked)
                        .put("since", since).put("history", history);
                JSONArray t = new JSONArray(), b = new JSONArray();
                for (int i = 0; i < 24; i++) {
                    t.put(total[i]);
                    b.put(blocked[i]);
                }
                JSONObject m = new JSONObject();
                List<Map.Entry<String, Integer>> l = sorted();
                for (int i = 0; i < Math.min(300, l.size()); i++) m.put(l.get(i).getKey(), l.get(i).getValue());
                text = j.put("total", t).put("blocked", b).put("top", m).toString();
            } catch (JSONException e) {
                return;
            }
        }
        File tmp = new File(file.getPath() + ".tmp");
        try {
            FileOutputStream o = new FileOutputStream(tmp);
            o.write(text.getBytes("UTF-8"));
            o.close();
            if (!tmp.renameTo(file)) tmp.delete();
        } catch (IOException e) {
            tmp.delete();
        }
    }
}
