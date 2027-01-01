package com.huuhuy.lang;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import com.huuhuy.lang.core.DomainHash;
import com.huuhuy.lang.core.OwnRules;
import com.huuhuy.lang.core.Rules;
import com.huuhuy.lang.core.Schedule;
import com.huuhuy.lang.core.Upstream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Cầu nối giữa giao diện và phần xử lý. */
public final class Bridge {
    private final MainActivity a;
    private final Core core;
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    Bridge(MainActivity a) {
        this.a = a;
        this.core = Core.get(a);
    }

    void close() {
        pool.shutdownNow();
    }

    @JavascriptInterface
    public String boot() {
        try {
            return new JSONObject().put("dark", a.dark()).put("top", a.insetTop).put("bottom", a.insetBottom)
                    .put("ask", a.takeAsk()).put("state", core.state()).toString();
        } catch (JSONException e) {
            return "{}";
        }
    }

    @JavascriptInterface
    public void tick() {
        a.tick();
    }

    @JavascriptInterface
    public void call(final int id, final String method, final String arg) {
        try {
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    Object r;
                    try {
                        r = handle(method, new JSONObject(arg));
                    } catch (Exception e) {
                        Log.e(Compat.TAG, method, e);
                        r = error("Có lỗi khi xử lý, thử lại nhé");
                    }
                    a.js("__cb(" + id + "," + (r == null ? "null" : r.toString()) + ")");
                }
            });
        } catch (RejectedExecutionException ignored) {
            // màn hình đã đóng
        }
    }

    private static JSONObject error(String m) {
        try {
            return new JSONObject().put("error", m);
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static final Set<String> GUARDED = new HashSet<String>(java.util.Arrays.asList(("pause setList level removeList addList addRule "
            + "removeRule setService schedule exclude dns setPin clearPin filterSite").split(" ")));

    /** Những việc có thể nới lỏng bộ lọc phải nhập mã PIN trước. */
    private boolean guarded(String m, JSONObject p) {
        if (m.equals("toggle")) return !p.optBoolean("on");
        if (m.equals("set")) return !p.optString("key").equals("theme");
        return GUARDED.contains(m);
    }

    private Object handle(String m, JSONObject p) throws JSONException {
        if (core.hasPin() && guarded(m, p) && core.locked()) return new JSONObject().put("locked", true);
        switch (m) {
            case "state":
                return core.state();
            case "toggle":
                if (p.getBoolean("on")) {
                    core.error = null;
                    a.requestStart();
                } else {
                    LangVpnService s = LangVpnService.current;
                    if (s != null) s.shutdown(true);
                }
                return null;
            case "pause":
                core.setPaused(p.getInt("min") == 0 ? 0 : System.currentTimeMillis() + p.getInt("min") * 60000L);
                return null;
            case "log":
                return core.stats.log(core);
            case "lists":
                return core.lists();
            case "setList":
                core.setList(p.getString("id"), p.getBoolean("on"));
                return null;
            case "update":
                core.updateAll();
                return null;
            case "addList": {
                String e = core.addList(p.optString("name"), p.getString("url"));
                return e == null ? null : error(e);
            }
            case "removeList":
                core.removeList(p.getString("id"));
                return null;
            case "rules":
                return new JSONObject().put("allow", new JSONArray(core.set("allow"))).put("deny", new JSONArray(core.set("deny")));
            case "addRule": {
                String e = core.addRule(p.getString("kind"), p.getString("domain"));
                return e == null ? null : error(e);
            }
            case "removeRule":
                core.removeRule(p.getString("kind"), p.getString("domain"));
                return null;
            case "level":
                core.setLevel(p.getString("level"));
                return null;
            case "score":
                return score();
            case "hidden":
                return new JSONArray(core.set("hide"));
            case "unhide":
                core.toggleIn("hide", p.getString("rule"), false);
                return null;
            case "sites":
                return new JSONArray(core.set("weboff"));
            case "filterSite":
                core.toggleIn("weboff", p.getString("site"), false);
                return null;
            case "browser":
                a.startActivity(new Intent(a, BrowserActivity.class));
                return null;
            case "upd":
                return new JSONObject().put("on", AutoUpdate.enabled(a)).put("can", AutoUpdate.canInstall(a)).put("ask", AutoUpdate.shouldAsk(a))
                        .put("status", AutoUpdate.status(a)).put("ver", AutoUpdate.version(a)).put("notes", AutoUpdate.notes(a));
            case "updSet":
                AutoUpdate.setEnabled(a, p.getBoolean("on"));
                return null;
            case "updAsked":
                AutoUpdate.markAsked(a);
                return null;
            case "updPerm":
                AutoUpdate.markAsked(a);
                AutoUpdate.openPermission(a);
                return null;
            case "updNow":
                AutoUpdate.checkNow(a, new AutoUpdate.Listener() {
                    @Override
                    public void onState(int state, int percent, String text) {
                        a.js("__upd(" + state + "," + percent + "," + JSONObject.quote(text) + ")");
                    }
                });
                return null;
            case "diag":
                return new JSONObject().put("text", diag());
            case "services": {
                Set<String> on = core.set("services"), timed = core.set("timed");
                JSONArray r = new JSONArray();
                for (String[] s : Catalog.SERVICES) {
                    r.put(new JSONObject().put("id", s[0]).put("name", s[1]).put("mode", on.contains(s[0]) ? 2 : timed.contains(s[0]) ? 1 : 0));
                }
                return r;
            }
            case "setService":
                core.toggleIn("services", p.getString("id"), p.getInt("mode") == 2);
                core.toggleIn("timed", p.getString("id"), p.getInt("mode") == 1);
                core.rebuild();
                return null;
            case "schedule": {
                if (p.has("from")) {
                    core.prefs.edit().putInt("schedFrom", p.getInt("from")).putInt("schedTo", p.getInt("to")).putInt("schedDays", p.getInt("days")).apply();
                    core.rebuild();
                }
                return times();
            }
            case "times":
                return times();
            case "fix":
                return core.stats.recent(core, p.optInt("min", 3) * 60000L);
            case "unlock": {
                String e = core.unlock(p.getString("pin"));
                return e == null ? null : error(e);
            }
            case "setPin":
                if (!p.getString("pin").matches("\\d{4}")) return error("Mã gồm 4 chữ số");
                core.setPin(p.getString("pin"));
                pinChanged();
                return null;
            case "clearPin":
                core.setPin(null);
                pinChanged();
                return null;
            case "settings":
                return settings();
            case "set":
                return set(p.getString("key"), p);
            case "dns":
                return dns(p.getString("kind"), p.optString("value"));
            case "dnsTest":
                return dnsTest(p.getString("kind"));
            case "check":
                return check(p.getString("domain"));
            case "apps":
                return apps();
            case "icon":
                return JSONObject.quote(icon(p.getString("pkg")));
            case "exclude":
                core.toggleIn("excluded", p.getString("pkg"), p.getBoolean("on"));
                return null;
            case "applyExcluded":
                if (core.running) a.startService(new Intent(a, LangVpnService.class).setAction(LangVpnService.RELOAD));
                return null;
            case "clearStats":
                core.stats.reset();
                core.stats.save(true);
                return null;
            case "copy":
                copy(p.getString("text"));
                return null;
            case "open":
                open(p.getString("what"));
                return null;
            default:
                return error("Không có lệnh " + m);
        }
    }

    private void pinChanged() {
        LangVpnService s = LangVpnService.current;
        if (s != null) s.refreshNotification();
    }

    private JSONObject times() throws JSONException {
        Schedule s = core.schedule();
        return new JSONObject().put("from", s.from).put("to", s.to).put("days", s.days).put("now", s.active(java.util.Calendar.getInstance()));
    }

    private Object score() throws JSONException {
        try {
            return core.score();
        } catch (IOException e) {
            return error("Không đọc được danh sách thử");
        }
    }

    /** Thông tin kỹ thuật để gửi khi app chạy sai. Không chứa tên miền đã truy cập. */
    private String diag() {
        StringBuilder b = new StringBuilder();
        String v = "?";
        try {
            v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
            // luôn có gói của chính mình
        }
        b.append("Lặng ").append(v).append("\nMáy: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL)
                .append(", Android ").append(Build.VERSION.RELEASE).append(" (API ").append(Build.VERSION.SDK_INT).append(")\nBản dựng: ").append(Build.DISPLAY)
                .append("\nWebView: ").append(Compat.webView(a)).append("\nMã chạy sớm: ").append(EarlyScript.supported == null ? "chưa thử" : EarlyScript.supported ? "có" : "không")
                .append("\nVPN: ").append(core.running ? "đang chạy" : core.starting ? "đang bật" : "tắt")
                .append("\nLỗi gần nhất: ").append(core.error == null ? "không" : core.error)
                .append("\nDNS riêng tư: ").append(Compat.privateDns(a) == null ? "không đặt" : "có đặt tên máy chủ")
                .append("\nBịt đường vòng: ").append(core.bypassOn() ? "có" : "không");
        Upstream u = core.upstream;
        b.append("\nMáy chủ DNS: ").append(core.prefs.getString("dns", "cloudflare")).append(", ").append(u == null || u.label() == null ? "chưa dùng" : u.label())
                .append(u != null && u.error() != null ? ", lỗi: " + u.error() : "").append("\nMức chặn: ").append(core.level()).append(", ").append(core.rules.distinct()).append(" tên miền khác nhau");
        int[] n = core.stats.todayCounts();
        OwnRules own = core.ownRules();
        String yt = WebFilter.youtube;
        b.append("\nHôm nay: ").append(n[0]).append(" truy vấn, chặn ").append(n[1]).append("\nNhận ra ứng dụng gửi truy vấn: ").append(core.stats.knowsApps() ? "có" : "chưa thấy")
                .append("\nTrình duyệt: đã chặn ").append(core.prefs.getLong("webTotal", 0)).append(" lượt").append("\nYouTube: ").append(yt == null ? "chưa mở từ lúc bật app" : yt).append("\nLuật riêng: ").append(own == null ? "thiếu" : own.version)
                .append("\nKhông giới hạn pin: ").append(((PowerManager) a.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(a.getPackageName()) ? "có" : "chưa");
        for (Catalog.Source s : core.sources()) if (core.isOn(s) && core.listError(s.id) != null) b.append("\nBộ lọc ").append(s.name).append(": ").append(core.listError(s.id));
        String crash = core.lastCrash();
        return b.append(crash.isEmpty() ? "\nChưa từng bị đóng đột ngột" : "\n\nLần đóng đột ngột gần nhất:\n" + crash).toString();
    }

    private JSONObject settings() throws JSONException {
        JSONObject v = new JSONObject();
        for (String k : new String[]{"nextdns", "custom"}) v.put(k, core.prefs.getString("dns_" + k, ""));
        PowerManager pm = (PowerManager) a.getSystemService(Context.POWER_SERVICE);
        return new JSONObject().put("dns", core.prefs.getString("dns", "cloudflare")).put("dnsValue", v)
                .put("autostart", core.flag("autostart", true)).put("autoupdate", core.flag("autoupdate", true))
                .put("bypass", core.flag("bypass", true)).put("lookalike", core.flag("lookalike", true)).put("cleanlinks", core.flag("cleanlinks", true)).put("pin", core.hasPin()).put("cname", core.flag("cname", true)).put("safesearch", core.flag("safesearch", false))
                .put("safeyoutube", core.flag("safeyoutube", false)).put("theme", core.prefs.getString("theme", "auto"))
                .put("dnsauto", core.flag("dnsauto", false)).put("dnsSwapAt", core.prefs.getLong("dnsSwapAt", 0))
                .put("excluded", core.set("excluded").size())
                .put("battery", pm.isIgnoringBatteryOptimizations(a.getPackageName()));
    }

    private Object set(String key, JSONObject p) throws JSONException {
        if (key.equals("theme")) {
            core.prefs.edit().putString(key, p.getString("value")).apply();
            a.runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    a.applyTheme();
                }
            });
            return null;
        }
        core.prefs.edit().putBoolean(key, p.getBoolean("value")).apply();
        if (key.equals("cname") || key.equals("bypass") || key.equals("lookalike") || key.startsWith("safe")) core.rebuild();
        if (key.equals("bypass") && core.running) a.startService(new Intent(a, LangVpnService.class).setAction(LangVpnService.RELOAD));
        return null;
    }

    private Object dns(String kind, String value) throws JSONException {
        try {
            if (kind.equals("nextdns")) {
                String id = Upstream.nextDnsId(value);
                if (id == null) return error("Mã NextDNS gồm 6 ký tự, xem ở mục Setup trên my.nextdns.io");
                value = id;
            }
            Upstream.create(kind, value);
        } catch (IOException e) {
            return error(e.getMessage());
        }
        core.prefs.edit().putString("dns", kind).putString("dns_" + kind, value).remove("dnsSwapAt").apply();
        core.applyUpstream();
        return null;
    }

    private Object dnsTest(String kind) throws JSONException {
        try {
            Upstream u = Upstream.create(kind, core.prefs.getString("dns_" + kind, ""));
            try {
                return new JSONObject().put("ms", u.measure());
            } finally {
                u.reset();
            }
        } catch (IOException e) {
            Log.w(Compat.TAG, "dnsTest " + kind, e);
            return error("Không nối được");
        }
    }

    private Object check(String text) throws JSONException {
        String d = DomainHash.normalize(text);
        if (d == null) return error("Tên miền chưa đúng, ví dụ: quangcao.vn");
        Rules.Verdict v = core.rules.check(d);
        return new JSONObject().put("domain", d).put("code", v.code).put("source", v.source);
    }

    private JSONArray apps() throws JSONException {
        PackageManager pm = a.getPackageManager();
        Set<String> off = core.set("excluded"), seen = new HashSet<String>();
        List<String[]> l = new ArrayList<String[]>();
        for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (!pkg.equals(a.getPackageName()) && seen.add(pkg)) l.add(new String[]{pkg, core.appLabel(pkg)});
        }
        final Collator c = Collator.getInstance(new Locale("vi", "VN"));
        Collections.sort(l, new Comparator<String[]>() {
            @Override
            public int compare(String[] x, String[] y) {
                return c.compare(x[1], y[1]);
            }
        });
        JSONArray r = new JSONArray();
        for (String[] s : l) r.put(new JSONObject().put("pkg", s[0]).put("name", s[1]).put("off", off.contains(s[0])));
        return r;
    }

    private String icon(String pkg) {
        try {
            Drawable d = a.getPackageManager().getApplicationIcon(pkg);
            Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 96, 96);
            d.draw(new Canvas(b));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            b.recycle();
            return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    private void copy(final String text) {
        a.runOnUiThread(new Runnable() {
            @Override
            public void run() {
                ((ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Lặng", text));
            }
        });
    }

    private void open(String what) {
        Uri self = Uri.fromParts("package", a.getPackageName(), null);
        Intent i;
        switch (what) {
            case "network":
                i = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
                break;
            case "vpn":
                i = new Intent("android.settings.VPN_SETTINGS");
                break;
            case "update": {
                OwnRules o = core.ownRules();
                if (o == null || o.appUrl == null) return;
                i = new Intent(Intent.ACTION_VIEW, Uri.parse(o.appUrl));
                break;
            }
            case "battery":
                i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self);
                break;
            default:
                i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self);
        }
        try {
            a.startActivity(i);
        } catch (ActivityNotFoundException e) {
            a.startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }
}
