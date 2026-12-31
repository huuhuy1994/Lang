package com.huuhuy.lang;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.webkit.ConsoleMessage;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ServiceWorkerClient;
import android.webkit.ServiceWorkerController;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import com.huuhuy.lang.core.AdEngine;
import com.huuhuy.lang.core.Rules;
import com.huuhuy.lang.core.UrlCleaner;
import java.io.IOException;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Trình duyệt chặn quảng cáo ngay trong trang. Thanh công cụ là một WebView riêng nằm ở đáy. */
public final class BrowserActivity extends Activity {
    private static final int FILE = 1, BAR = 58, LIVE = 5;
    /** Cửa sổ đăng nhập và thanh toán cần mở thật, không coi là quảng cáo. */
    private static final Set<String> TRUSTED = new HashSet<String>(Arrays.asList(
            "accounts.google.com", "www.facebook.com", "m.facebook.com", "appleid.apple.com", "login.microsoftonline.com",
            "id.zalo.me", "oauth.zaloapp.com", "github.com", "payment.momo.vn", "pay.vnpay.vn", "www.paypal.com"));

    private static boolean crashed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Tab> tabs = new ArrayList<Tab>();
    private final Set<String> passed = Collections.synchronizedSet(new HashSet<String>());
    private final String pickKey = "LANG" + Long.toString(Math.abs(new java.util.Random().nextLong()), 36);
    private Core core;
    private WebFilter filter;
    private FrameLayout root, pages;
    private WebView bar;
    private Tab cur, pending;
    private String pendingUrl;
    private Intent pendingIntent;
    private float density, top, bottom;
    private int barSize = BAR;
    private boolean ready, queued, dirtyTabs;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenDone;
    private ValueCallback<Uri[]> chooser;
    private volatile String agent;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        core = Core.get(this);
        filter = WebFilter.get(core);
        core.fetchWebLists();
        core.maybeUpdate();
        density = getResources().getDisplayMetrics().density;
        root = new FrameLayout(this);
        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        bar = new WebView(this);
        bar.setBackgroundColor(Color.TRANSPARENT);
        bar.setVerticalScrollBarEnabled(false);
        bar.setOverScrollMode(View.OVER_SCROLL_NEVER);
        bar.getSettings().setJavaScriptEnabled(true);
        bar.getSettings().setTextZoom(100);
        bar.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                ready = true;
                push();
                if (crashed) note("Trang vừa rồi dùng quá nhiều bộ nhớ nên đã bị đóng", false);
                crashed = false;
            }

            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                if (isDestroyed()) return true;
                crashed = true;
                dirtyTabs = true;
                save();
                recreate();
                return true;
            }
        });
        bar.addJavascriptInterface(new Bar(), "Native");
        root.addView(bar, new FrameLayout.LayoutParams(-1, dp(BAR), Gravity.BOTTOM));
        setContentView(root);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int b = in.getSystemWindowInsetBottom(), nav = in.getStableInsetBottom();
                boolean keyboard = b > nav + dp(80);
                top = in.getSystemWindowInsetTop() / density;
                bottom = keyboard ? 0 : b / density;
                root.setPadding(0, 0, 0, keyboard && fullscreen == null ? b : 0);
                layout();
                if (ready) barJs("__insets(" + top + "," + bottom + ")");
                return in.consumeSystemWindowInsets();
            }
        });
        theme();
        serviceWorkers();
        bar.loadUrl("file:///android_asset/browser.html");
        restore();
        open(getIntent());
    }

    private int dp(float v) {
        return Math.round(v * density);
    }

    private boolean dark() {
        String t = core.prefs.getString("theme", "auto");
        return t.equals("dark") || (!t.equals("light")
                && (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
    }

    private void theme() {
        root.setBackgroundColor(dark() ? 0xFF000000 : 0xFFECF1EF);
        Compat.systemBars(this, dark());
        if (ready) barJs("__theme(" + dark() + ")");
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        theme();
    }

    /** Trang nằm giữa thanh trạng thái và thanh công cụ; bảng chọn phủ toàn màn hình khi mở. */
    private void layout() {
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) pages.getLayoutParams();
        p.topMargin = dp(top);
        p.bottomMargin = dp(BAR + bottom);
        pages.setLayoutParams(p);
        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bar.getLayoutParams();
        b.height = barSize < 0 ? -1 : dp(barSize + bottom);
        bar.setLayoutParams(b);
    }

    private void barJs(String code) {
        bar.evaluateJavascript(code, null);
    }

    // ---------- trạng thái gửi cho thanh công cụ

    /** Gộp nhiều thay đổi liên tiếp, tối đa khoảng 8 lần mỗi giây. */
    private void push() {
        if (queued || !ready) return;
        queued = true;
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                queued = false;
                if (isDestroyed()) return;
                try {
                    barJs("__state(" + state() + ")");
                } catch (JSONException e) {
                    Log.w(Compat.TAG, "state", e);
                }
            }
        }, 120);
    }

    private JSONObject state() throws JSONException {
        JSONObject o = new JSONObject();
        Tab t = cur;
        JSONArray l = new JSONArray();
        for (Tab x : tabs) {
            l.put(new JSONObject().put("id", x.id).put("title", x.title).put("host", AdEngine.host(x.url)).put("n", x.blocked()).put("cur", x == t));
        }
        o.put("tabs", l).put("url", t.url).put("title", t.title).put("host", AdEngine.host(t.url)).put("secure", t.url.startsWith("https:"));
        o.put("progress", t.progress).put("back", t.web != null && t.web.canGoBack()).put("fwd", t.web != null && t.web.canGoForward());
        o.put("blocked", t.blocked()).put("off", !t.url.isEmpty() && filter.off(t.url)).put("desktop", t.desktop);
        List<Map.Entry<String, Integer>> h = new ArrayList<Map.Entry<String, Integer>>(t.hosts().entrySet());
        Collections.sort(h, new Comparator<Map.Entry<String, Integer>>() {
            @Override
            public int compare(Map.Entry<String, Integer> a, Map.Entry<String, Integer> b) {
                return b.getValue().compareTo(a.getValue());
            }
        });
        JSONArray k = new JSONArray();
        for (int i = 0; i < Math.min(8, h.size()); i++) k.put(new JSONObject().put("h", h.get(i).getKey()).put("n", h.get(i).getValue()));
        o.put("hosts", k).put("marks", array("marks")).put("recent", array("recent")).put("webTotal", core.prefs.getLong("webTotal", 0));
        AdEngine e = filter.engine(0);
        o.put("rules", e == null ? 0 : e.networkRules() + e.cosmeticRules() + e.scriptletRules()).put("updating", core.updating());
        return o;
    }

    private JSONArray array(String key) {
        try {
            return new JSONArray(core.prefs.getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    /** Thông báo ngắn trên thanh công cụ, có thể kèm nút Mở. */
    private void note(String text, boolean action) {
        barJs("__note(" + JSONObject.quote(text) + "," + action + ")");
    }

    // ---------- tab

    private void restore() {
        JSONArray a = array("tabs");
        int at = core.prefs.getInt("tab", 0);
        for (int i = 0; i < Math.min(30, a.length()); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Tab t = new Tab();
            t.url = o.optString("u");
            t.title = o.optString("t");
            tabs.add(t);
        }
        if (tabs.isEmpty() || crashed) {
            tabs.add(new Tab());
            at = tabs.size() - 1;
        }
        show(tabs.get(Math.max(0, Math.min(at, tabs.size() - 1))));
    }

    private void open(Intent i) {
        String u = i == null ? null : i.getDataString();
        if (u == null || !(u.startsWith("http://") || u.startsWith("https://"))) return;
        i.setData(null);
        Tab t = cur.url.isEmpty() ? cur : newTab();
        show(t);
        load(t, u);
    }

    /** Lần mở đầu tiên phải chờ bộ lọc nạp xong, nếu không quảng cáo sẽ lọt ở trang đầu. */
    private void whenReady(final Tab t, final String url) {
        if (t.web != null || filter.script(0) != null) {
            attach(t);
            t.web.loadUrl(url);
            return;
        }
        t.progress = 5;
        new Thread(new Runnable() {
            @Override
            public void run() {
                filter.script(6000);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isDestroyed() || !tabs.contains(t) || !t.url.equals(url)) return;
                        attach(t);
                        t.web.loadUrl(url);
                        push();
                    }
                });
            }
        }, "lang-wait").start();
    }

    private Tab newTab() {
        Tab t = new Tab();
        tabs.add(tabs.indexOf(cur) + 1, t);
        return t;
    }

    private void show(Tab t) {
        if (cur != null && cur.web != null && cur != t) {
            cur.web.setVisibility(View.GONE);
            cur.web.onPause();
        }
        cur = t;
        t.used = System.currentTimeMillis();
        if (t.web == null && !t.url.isEmpty()) {
            whenReady(t, t.url);
        }
        if (t.web != null) {
            t.web.setVisibility(View.VISIBLE);
            t.web.onResume();
        }
        trim();
        dirtyTabs = true;
        push();
        if (ready) barJs("__home(" + t.url.isEmpty() + ")");
    }

    /** Giữ vài tab gần nhất trong bộ nhớ, tab cũ sẽ tải lại khi mở. */
    private void trim() {
        while (true) {
            Tab old = null;
            int live = 0;
            for (Tab t : tabs) {
                if (t.web == null) continue;
                live++;
                if (t != cur && (old == null || t.used < old.used)) old = t;
            }
            if (live <= LIVE || old == null) return;
            release(old);
        }
    }

    private void release(Tab t) {
        if (t.web == null) return;
        pages.removeView(t.web);
        t.web.stopLoading();
        t.web.destroy();
        t.web = null;
    }

    private void close(Tab t) {
        int i = tabs.indexOf(t);
        if (i < 0) return;
        release(t);
        tabs.remove(i);
        if (tabs.isEmpty()) tabs.add(new Tab());
        if (t == cur) show(tabs.get(Math.max(0, i - 1)));
        dirtyTabs = true;
        push();
    }

    private void load(Tab t, String u) {
        t.upgraded = null;
        if (core.flag("cleanlinks", true)) u = UrlCleaner.clean(u);
        if (u.startsWith("http://") && !AdEngine.host(u).matches("[\\d.]+")) {
            t.upgraded = u;
            u = "https://" + u.substring(7);
        }
        t.url = u;
        whenReady(t, u);
        if (t == cur) barJs("__home(false)");
        push();
    }

    /** Chuỗi gõ vào thanh địa chỉ: là địa chỉ thì mở, không thì tìm trên Google. */
    static String address(String s) {
        s = s.trim();
        if (s.matches("(?i)https?://\\S+")) return s;
        if (!s.contains(" ") && s.matches("(?i)[\\p{L}\\d-]+(\\.[\\p{L}\\d-]+)*\\.\\p{L}{2,}(:\\d+)?([/?#]\\S*)?") || s.matches("\\d+(\\.\\d+){3}(:\\d+)?(/\\S*)?")) {
            return (Character.isDigit(s.charAt(0)) && s.matches("[\\d.:]+(/.*)?") ? "http://" : "https://") + s;
        }
        return "https://www.google.com/search?q=" + Uri.encode(s);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void attach(final Tab t) {
        if (t.web != null) return;
        final WebView w = new WebView(this);
        t.web = w;
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        s.setGeolocationEnabled(false);
        s.setTextZoom(Math.round(100 * Math.min(1.5f, getResources().getConfiguration().fontScale)));
        agent(t);
        w.addJavascriptInterface(new PageBridge(t), filter.bridge);
        String script = filter.script(0);
        t.early = script != null && EarlyScript.add(w, script);
        w.setWebViewClient(new Client(t));
        w.setWebChromeClient(new Chrome(t));
        w.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String ua, String disposition, String mime, long length) {
                download(url, ua, disposition, mime);
            }
        });
        w.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                return menu(w);
            }
        });
        w.setVisibility(t == cur ? View.VISIBLE : View.GONE);
        pages.addView(w, new FrameLayout.LayoutParams(-1, -1));
    }

    private void agent(Tab t) {
        if (agent == null) agent = WebSettings.getDefaultUserAgent(this).replace("; wv", "").replaceFirst("Version/\\S+ ", "");
        String u = agent;
        if (t.desktop) u = u.replaceFirst("\\(Linux; Android[^)]*\\)", "(X11; Linux x86_64)").replace(" Mobile ", " ");
        t.web.getSettings().setUserAgentString(u);
    }

    /** Chỉ mã trong trang của app biết tên ngẫu nhiên của cầu nối này, và nó không cho đọc dữ liệu nào của máy. */
    private final class PageBridge {
        private final Tab tab;

        PageBridge(Tab t) {
            tab = t;
        }

        @JavascriptInterface
        public String c(String url) {
            // Trang được miễn lọc thì các khung bên trong cũng được miễn.
            return filter.off(tab.page) ? "{\"off\":1}" : filter.page(url);
        }

        @JavascriptInterface
        public boolean f(String url) {
            return !filter.off(tab.page) && filter.check(url, tab.page, AdEngine.FRAME) != null;
        }

        /** Ghi nhận kỹ thuật khi xem YouTube, chỉ gồm số đếm, để hiện trong phần chẩn đoán. */
        @JavascriptInterface
        public void d(String json) {
            if (json != null && json.length() < 3000 && onYoutube()) WebFilter.youtube = json;
        }

        /** Nút Bỏ qua có thể chỉ nhận cú chạm thật: app chạm giúp đúng vị trí đó. Chỉ dùng cho YouTube. */
        @JavascriptInterface
        public void t(final double x, final double y) {
            if (!(x > 0 && x < 1 && y > 0 && y < 1) || !onYoutube()) return;
            main.post(new Runnable() {
                @Override
                public void run() {
                    WebView w = tab.web;
                    if (w == null || tab != cur || barSize != BAR) return;
                    long now = SystemClock.uptimeMillis();
                    float px = (float) (x * w.getWidth()), py = (float) (y * w.getHeight());
                    MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, px, py, 0);
                    MotionEvent up = MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, px, py, 0);
                    down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    w.dispatchTouchEvent(down);
                    w.dispatchTouchEvent(up);
                    down.recycle();
                    up.recycle();
                }
            });
        }

        private boolean onYoutube() {
            return AdEngine.site(AdEngine.host(tab.page)).equals("youtube.com");
        }

        @JavascriptInterface
        public void k(String url) {
            tab.link = url;
            tab.linkAt = System.currentTimeMillis();
        }
    }

    // ---------- lọc yêu cầu

    private void serviceWorkers() {
        try {
            ServiceWorkerController.getInstance().setServiceWorkerClient(new ServiceWorkerClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebResourceRequest r) {
                    Tab t = cur;
                    return t == null ? null : intercept(t, r);
                }
            });
        } catch (RuntimeException e) {
            Log.w(Compat.TAG, "service worker", e);
        }
    }

    private WebResourceResponse intercept(final Tab t, WebResourceRequest r) {
        String url = r.getUrl().toString();
        if (!url.startsWith("http")) return null;
        if (r.isForMainFrame()) {
            t.page = url;
            t.clear();
            return pageBlock(t, url);
        }
        if (filter.off(t.page)) return null;
        AdEngine e = filter.engine(1500);
        if (e != null && (e.pageFlags(t.page) & AdEngine.DOC) != 0) return null;
        Map<String, String> h = r.getRequestHeaders();
        int type = AdEngine.guess(url, h == null ? null : h.get("Accept"), h != null && h.containsKey("Range"));
        AdEngine.Block b = filter.check(url, t.page, type);
        if (b == null) return null;
        t.count(AdEngine.host(url));
        main.post(counted);
        return filter.response(b, type);
    }

    private int unsaved;
    private final Runnable counted = new Runnable() {
        @Override
        public void run() {
            unsaved++;
            push();
        }
    };

    /** Trang lừa đảo, cờ bạc hoặc trang bạn tự chặn: hiện màn hình giải thích thay vì mở. */
    private WebResourceResponse pageBlock(Tab t, String url) {
        String host = AdEngine.host(url);
        t.blockedPage = false;
        Rules.Verdict v = core.rules.check(host);
        if (!v.blocked() || v.code == Rules.BYPASS || passed.contains(host)) return null;
        boolean strict = v.code == Rules.SERVICE;
        String why = v.code == Rules.SERVICE ? "Bạn đang chặn " + v.source + " trong mục Gia đình." : v.code == Rules.DENIED
                ? "Tên miền này nằm trong danh sách luôn chặn của bạn." : v.code == Rules.LOOKALIKE
                ? "Tên miền này đặt giống " + v.source + " nhưng không phải trang chính thức." : "Có trong bộ lọc " + v.source + ".";
        for (Catalog.Source s : Catalog.SOURCES) if (s.name.equals(v.source) && s.group.equals("family")) strict = true;
        boolean scam = v.code == Rules.LOOKALIKE;
        for (Catalog.Source s : Catalog.SOURCES) if (s.name.equals(v.source) && s.group.equals("safe")) scam = true;
        try {
            t.blockedPage = true;
            String html = filter.text("blocked.html").replace("__TITLE__", scam ? "Trang này có dấu hiệu lừa đảo" : "Lặng đã chặn trang này")
                    .replace("__HOST__", host.replaceAll("[^\\w.-]", "")).replace("__WHY__", esc(why) + (scam ? " Đừng nhập mật khẩu, mã OTP hay thông tin ngân hàng." : ""))
                    .replace("__MORE__", strict ? "" : "<a href=\"lang://pass\">Vẫn mở</a>");
            return WebFilter.reply("text/html", html);
        } catch (IOException e) {
            return null;
        }
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace("\"", "&quot;");
    }

    private final class Client extends WebViewClient {
        private final Tab t;

        Client(Tab t) {
            this.t = t;
        }

        @Override
        public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            try {
                return intercept(t, r);
            } catch (RuntimeException e) {
                Log.w(Compat.TAG, "intercept", e);
                return null;
            }
        }

        /** Có từ Android 7; khai báo không kèm @Override vì SDK biên dịch cũ hơn. */
        public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return r.isForMainFrame() ? navigate(t, r.getUrl().toString(), r.hasGesture()) : !r.getUrl().toString().startsWith("http");
        }

        @Override
        public void onPageStarted(WebView v, String url, Bitmap icon) {
            t.page = url;
            t.url = url;
            t.progress = 5;
            inject(v);
            push();
        }

        @Override
        public void onPageCommitVisible(WebView v, String url) {
            inject(v);
        }

        /** Bản WebView cũ không chạy mã sớm được: chèn ngay khi trang vừa mở. */
        private void inject(WebView v) {
            String s = t.early ? null : filter.script(0);
            if (s != null) v.evaluateJavascript(s, null);
        }

        @Override
        public void onPageFinished(WebView v, String url) {
            t.progress = 100;
            t.url = url;
            String title = v.getTitle();
            t.title = title == null ? "" : title;
            t.upgraded = null;
            if (!t.blockedPage) remember(t);
            dirtyTabs = true;
            push();
        }

        @Override
        public void doUpdateVisitedHistory(WebView v, String url, boolean reload) {
            t.url = url;
            t.page = url;
            push();
        }

        @Override
        public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (r.isForMainFrame()) fallback(v, r.getUrl().toString());
        }

        @Override
        public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
            h.cancel();
            if (!fallback(v, e.getUrl()) && e.getUrl().equals(t.url)) note("Chứng chỉ của trang này không hợp lệ nên Lặng không mở", false);
        }

        /** Trang cũ chỉ có http: tự nâng lên https không được thì quay về bản gốc. */
        private boolean fallback(final WebView v, String url) {
            final String u = t.upgraded;
            if (u == null || !AdEngine.host(u).equals(AdEngine.host(url))) return false;
            t.upgraded = null;
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (t.web == v) v.loadUrl(u);
                }
            });
            return true;
        }

        /** Trang ngốn hết bộ nhớ: chỉ mất tab đó, app không bị đóng theo. */
        public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            return true; // thanh công cụ dùng chung tiến trình, nó sẽ dựng lại cả màn hình
        }
    }

    /** Trả về true nếu không cho trang chuyển hướng. */
    private boolean navigate(final Tab t, final String url, boolean gesture) {
        if (url.startsWith("lang:")) {
            if (!t.blockedPage) return true;
            if (url.equals("lang://pass")) {
                passed.add(AdEngine.host(t.url));
                t.web.loadUrl(t.url);
            } else if (t.web.canGoBack()) {
                t.web.goBack();
            } else {
                close(t);
            }
            return true;
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            if (url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:") || url.startsWith("javascript:")) return false;
            external(url, gesture);
            return true;
        }
        if (core.flag("cleanlinks", true)) {
            final String c = UrlCleaner.clean(url);
            // Trang tự gắn lại mã sau khi bị bỏ thì cho qua, nếu không sẽ lặp vô tận.
            if (!c.equals(url) && !c.equals(t.cleaned)) {
                t.cleaned = c;
                if (navigate(t, c, gesture)) return true;
                final Map<String, String> h = Collections.singletonMap("Referer", t.page);
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (t.web != null) t.web.loadUrl(c, t.page.startsWith("http") ? h : Collections.<String, String>emptyMap());
                    }
                });
                return true;
            }
        }
        if (filter.off(t.page) || t.page.isEmpty()) return false;
        String from = AdEngine.site(AdEngine.host(t.page)), to = AdEngine.site(AdEngine.host(url));
        if (!from.equals(to) && !TRUSTED.contains(AdEngine.host(url)) && !passed.contains(AdEngine.host(url))
                && (filter.check(url, t.page, AdEngine.POPUP) != null || (!gesture && filter.check(url, t.page, AdEngine.FRAME) != null))) {
            t.count(AdEngine.host(url));
            refuse(null, url, "Đã chặn chuyển hướng tới " + to);
            return true;
        }
        return false;
    }

    private void refuse(Tab window, String url, String text) {
        dropPending();
        pending = window;
        pendingUrl = url;
        note(text, true);
        push();
    }

    private void dropPending() {
        if (pending != null) release(pending);
        pending = null;
        pendingUrl = null;
        pendingIntent = null;
    }

    /** Liên kết mở ứng dụng khác luôn phải hỏi, vì quảng cáo hay lợi dụng để bật app mua sắm. */
    private void external(String url, boolean gesture) {
        Intent i;
        try {
            i = url.startsWith("intent:") ? Intent.parseUri(url, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        } catch (URISyntaxException e) {
            return;
        }
        String back = i.getStringExtra("browser_fallback_url");
        i.addCategory(Intent.CATEGORY_BROWSABLE);
        i.setComponent(null);
        i.setSelector(null);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (gesture && url.matches("(?i)(tel|mailto|sms|smsto|geo):.*")) {
            start(i);
            return;
        }
        dropPending();
        pendingIntent = i;
        pendingUrl = back != null && back.startsWith("http") ? back : null;
        note("Trang này muốn mở ứng dụng khác", true);
    }

    private boolean start(Intent i) {
        try {
            startActivity(i);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        } catch (SecurityException e) {
            return false;
        }
    }

    private final class Chrome extends WebChromeClient {
        private final Tab t;

        Chrome(Tab t) {
            this.t = t;
        }

        @Override
        public void onProgressChanged(WebView v, int p) {
            t.progress = p;
            push();
        }

        @Override
        public void onReceivedTitle(WebView v, String s) {
            t.title = s == null ? "" : s;
            push();
        }

        @Override
        public boolean onCreateWindow(WebView v, boolean dialog, boolean gesture, Message result) {
            if (!gesture) return false;
            final Tab n = new Tab();
            n.desktop = t.desktop;
            n.opened = true;
            attach(n);
            // Cửa sổ mới chỉ được hiện khi biết nó dẫn tới đâu.
            n.web.setWebViewClient(new WebViewClient() {
                private boolean decided, stop;

                @Override
                public boolean shouldOverrideUrlLoading(WebView w, String url) {
                    return decide(url);
                }

                @Override
                public void onPageStarted(WebView w, String url, Bitmap icon) {
                    if (!url.startsWith("about:") && decide(url)) w.stopLoading();
                }

                private boolean decide(String url) {
                    if (!decided) {
                        decided = true;
                        stop = popup(t, n, url);
                    }
                    return stop;
                }
            });
            ((WebView.WebViewTransport) result.obj).setWebView(n.web);
            result.sendToTarget();
            main.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (!tabs.contains(n) && pending != n) release(n);
                }
            }, 15000);
            return true;
        }

        @Override
        public void onCloseWindow(WebView v) {
            if (t.opened) close(t);
        }

        @Override
        public void onShowCustomView(View v, CustomViewCallback done) {
            if (fullscreen != null) {
                done.onCustomViewHidden();
                return;
            }
            fullscreen = v;
            fullscreenDone = done;
            v.setBackgroundColor(Color.BLACK);
            root.addView(v, new FrameLayout.LayoutParams(-1, -1));
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            v.setKeepScreenOn(true);
        }

        @Override
        public void onHideCustomView() {
            exitFullscreen();
        }

        @Override
        public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
            if (chooser != null) chooser.onReceiveValue(null);
            chooser = cb;
            try {
                startActivityForResult(p.createIntent(), FILE);
                return true;
            } catch (ActivityNotFoundException e) {
                chooser = null;
                return false;
            }
        }

        @Override
        public void onPermissionRequest(PermissionRequest r) {
            r.deny();
        }

        @Override
        public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
            cb.invoke(origin, false, false);
        }

        @Override
        public boolean onConsoleMessage(ConsoleMessage m) {
            String s = m.message();
            if (s == null || !s.startsWith(pickKey)) return true;
            try {
                String sel = new JSONArray("[" + s.substring(pickKey.length()) + "]").optString(0, "");
                if (!sel.isEmpty() && !sel.equals("null") && sel.length() < 500) {
                    core.toggleIn("hide", AdEngine.site(AdEngine.host(t.url)) + "##" + sel, true);
                    note("Đã ẩn, lần sau mở trang cũng không hiện lại", false);
                }
            } catch (JSONException e) {
                Log.w(Compat.TAG, "picker", e);
            }
            return true;
        }
    }

    /** Trả về true nếu chưa cho cửa sổ mới tải trang. */
    private boolean popup(final Tab from, final Tab n, final String url) {
        String host = AdEngine.host(url), site = AdEngine.site(host), page = AdEngine.site(AdEngine.host(from.page));
        boolean tapped = from.link != null && System.currentTimeMillis() - from.linkAt < 4000
                && AdEngine.host(from.link).equals(host);
        boolean listed = filter.check(url, from.page, AdEngine.POPUP) != null || filter.check(url, from.page, AdEngine.FRAME) != null;
        boolean allow = filter.off(from.page) || site.equals(page) || TRUSTED.contains(host) || (tapped && !listed);
        if (!url.startsWith("http")) {
            if (!url.startsWith("about:")) external(url, false);
            release(n);
            return true;
        }
        if (allow) {
            n.url = url;
            n.page = url;
            main.post(new Runnable() {
                @Override
                public void run() {
                    adopt(from, n);
                }
            });
            return false;
        }
        from.count(host);
        refuse(n, url, "Đã chặn cửa sổ bật lên từ " + site);
        return true;
    }

    private void adopt(Tab from, Tab n) {
        if (n.web == null || tabs.contains(n)) return;
        n.web.setWebViewClient(new Client(n));
        tabs.add(tabs.indexOf(from) + 1, n);
        String u = n.web.getUrl();
        if (u != null) n.url = u;
        show(n);
        barJs("__home(false)");
    }

    private void exitFullscreen() {
        if (fullscreen == null) return;
        fullscreen.setKeepScreenOn(false);
        root.removeView(fullscreen);
        fullscreen = null;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        theme();
        if (fullscreenDone != null) fullscreenDone.onCustomViewHidden();
        fullscreenDone = null;
    }

    // ---------- tải về, nhấn giữ, lịch sử

    private void download(String url, String ua, String disposition, String mime) {
        if (!url.startsWith("http")) {
            note("Không tải được loại tệp này", false);
            return;
        }
        String name = URLUtil.guessFileName(url, disposition, mime);
        try {
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
            r.setMimeType(mime);
            String c = CookieManager.getInstance().getCookie(url);
            if (c != null) r.addRequestHeader("Cookie", c);
            r.addRequestHeader("User-Agent", ua);
            r.addRequestHeader("Referer", cur.url);
            r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            if (Build.VERSION.SDK_INT >= 29) r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            else r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
            ((DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
            note("Đang tải " + name, false);
        } catch (RuntimeException e) {
            Log.w(Compat.TAG, "download", e);
            note("Không tải được tệp này", false);
        }
    }

    private boolean menu(final WebView w) {
        WebView.HitTestResult h = w.getHitTestResult();
        final int type = h.getType();
        if (type != WebView.HitTestResult.SRC_ANCHOR_TYPE && type != WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE
                && type != WebView.HitTestResult.IMAGE_TYPE) return false;
        final String src = type == WebView.HitTestResult.SRC_ANCHOR_TYPE ? "" : h.getExtra();
        w.requestFocusNodeHref(new Handler(Looper.getMainLooper()) {
            @Override
            public void handleMessage(Message m) {
                String url = m.getData().getString("url"), title = m.getData().getString("title");
                barJs("__link(" + JSONObject.quote(url == null ? "" : url) + "," + JSONObject.quote(title == null ? "" : title.trim())
                        + "," + JSONObject.quote(src == null ? "" : src) + ")");
            }
        }.obtainMessage());
        w.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        return true;
    }

    private void remember(Tab t) {
        if (!t.url.startsWith("http")) return;
        put("recent", t.url, t.title, 60);
    }

    private void put(String key, String url, String title, int max) {
        try {
            JSONArray old = array(key), a = new JSONArray();
            a.put(new JSONObject().put("u", url).put("t", title));
            for (int i = 0; i < old.length() && a.length() < max; i++) if (!url.equals(old.getJSONObject(i).optString("u"))) a.put(old.get(i));
            core.prefs.edit().putString(key, a.toString()).apply();
        } catch (JSONException e) {
            Log.w(Compat.TAG, key, e);
        }
    }

    private void drop(String key, String url) throws JSONException {
        JSONArray old = array(key), a = new JSONArray();
        for (int i = 0; i < old.length(); i++) if (!url.equals(old.getJSONObject(i).optString("u"))) a.put(old.get(i));
        core.prefs.edit().putString(key, a.toString()).apply();
    }

    private void save() {
        if (unsaved > 0) {
            core.prefs.edit().putLong("webTotal", core.prefs.getLong("webTotal", 0) + unsaved).apply();
            unsaved = 0;
        }
        if (!dirtyTabs) return;
        dirtyTabs = false;
        try {
            JSONArray a = new JSONArray();
            int at = 0;
            for (Tab t : tabs) {
                if (t == cur) at = a.length();
                if (!t.url.isEmpty()) a.put(new JSONObject().put("u", t.url).put("t", t.title));
            }
            core.prefs.edit().putString("tabs", a.toString()).putInt("tab", at).apply();
        } catch (JSONException e) {
            Log.w(Compat.TAG, "tabs", e);
        }
    }

    // ---------- lệnh từ thanh công cụ

    private final class Bar {
        @JavascriptInterface
        public String boot() {
            return "{\"dark\":" + dark() + ",\"top\":" + top + ",\"bottom\":" + bottom + ",\"home\":" + (cur == null || cur.url.isEmpty()) + "}";
        }

        @JavascriptInterface
        public void run(final String cmd, final String arg) {
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (isDestroyed()) return;
                    try {
                        command(cmd, arg);
                    } catch (JSONException e) {
                        Log.w(Compat.TAG, cmd, e);
                    }
                    push();
                }
            });
        }
    }

    private Tab tab(String id) {
        for (Tab t : tabs) if (String.valueOf(t.id).equals(id)) return t;
        return cur;
    }

    private void command(String cmd, String arg) throws JSONException {
        WebView w = cur.web;
        switch (cmd) {
            case "size":
                barSize = Integer.parseInt(arg);
                layout();
                break;
            case "go":
                load(cur, address(arg));
                break;
            case "reload":
                if (w != null) w.reload();
                break;
            case "stop":
                if (w != null) w.stopLoading();
                break;
            case "fwd":
                if (w != null && w.canGoForward()) w.goForward();
                break;
            case "new":
                show(newTab());
                break;
            case "newlink": {
                Tab t = newTab();
                show(t);
                load(t, arg);
                break;
            }
            case "select":
                show(tab(arg));
                break;
            case "close":
                close(tab(arg));
                break;
            case "site": {
                String site = AdEngine.site(AdEngine.host(cur.url));
                if (!site.isEmpty()) core.toggleIn("weboff", site, arg.equals("off"));
                if (w != null) w.reload();
                break;
            }
            case "pick":
                if (w != null) {
                    try {
                        w.evaluateJavascript(filter.text("picker.js").replace("__N__", pickKey), null);
                    } catch (IOException e) {
                        Log.w(Compat.TAG, "picker", e);
                    }
                }
                break;
            case "mark":
                put("marks", cur.url, cur.title.isEmpty() ? AdEngine.host(cur.url) : cur.title, 100);
                note("Đã lưu dấu trang", false);
                break;
            case "unmark":
                drop("marks", arg);
                break;
            case "desktop":
                cur.desktop = !cur.desktop;
                if (w != null) {
                    agent(cur);
                    w.reload();
                }
                break;
            case "share":
                start(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, UrlCleaner.clean(arg.isEmpty() ? cur.url : arg)), null));
                break;
            case "copy":
                ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Lặng", UrlCleaner.clean(arg.isEmpty() ? cur.url : arg)));
                note("Đã sao chép", false);
                break;
            case "save":
                download(arg, agent, null, null);
                break;
            case "clear":
                CookieManager.getInstance().removeAllCookies(null);
                WebStorage.getInstance().deleteAllData();
                for (Tab t : tabs) {
                    if (t.web == null) continue;
                    t.web.clearCache(true);
                    t.web.clearHistory();
                    t.web.clearFormData();
                }
                core.prefs.edit().remove("recent").apply();
                note("Đã xoá lịch sử, cookie và bộ nhớ đệm", false);
                break;
            case "default":
                start(new Intent("android.settings.MANAGE_DEFAULT_APPS_SETTINGS"));
                break;
            case "app":
                startActivity(new Intent(this, MainActivity.class));
                break;
            case "accept":
                accept();
                break;
            case "refuse":
                dropPending();
                break;
            case "keyboard":
                bar.requestFocus();
                ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(bar, 0);
                break;
            case "tick":
                bar.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                break;
            default:
                Log.w(Compat.TAG, "lệnh lạ " + cmd);
        }
    }

    /** Người dùng bấm Mở trên thông báo chặn. */
    private void accept() {
        Tab n = pending;
        String url = pendingUrl;
        Intent i = pendingIntent;
        pending = null;
        pendingUrl = null;
        pendingIntent = null;
        if (i != null) {
            if (!start(i) && url != null) load(cur, url);
            else if (url == null) push();
            return;
        }
        if (url == null) return;
        passed.add(AdEngine.host(url));
        if (n != null && n.web != null) {
            adopt(cur, n);
            load(n, url);
        } else if (cur.web != null) {
            cur.web.loadUrl(url);
        }
    }

    @Override
    public void onBackPressed() {
        if (fullscreen != null) {
            exitFullscreen();
            return;
        }
        bar.evaluateJavascript("__back()", new ValueCallback<String>() {
            @Override
            public void onReceiveValue(String handled) {
                if ("true".equals(handled) || isDestroyed()) return;
                if (cur.web != null && cur.web.canGoBack()) cur.web.goBack();
                else if (cur.opened) close(cur);
                else finish();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        open(i);
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != FILE || chooser == null) return;
        chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        chooser = null;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cur != null && cur.web != null) cur.web.onResume();
        theme();
        push();
    }

    @Override
    protected void onPause() {
        save();
        CookieManager.getInstance().flush();
        if (cur != null && cur.web != null) cur.web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        dropPending();
        for (Tab t : tabs) release(t);
        root.removeView(bar);
        bar.destroy();
        super.onDestroy();
    }
}
