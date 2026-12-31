package com.huuhuy.lang;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int VPN = 1;
    WebView web;
    Bridge bridge;
    volatile float insetTop = 32, insetBottom = 20;
    private boolean ready;
    private volatile String ask;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        final FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setTextZoom(Math.round(100 * Math.min(1.3f, getResources().getConfiguration().fontScale)));
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return true; // giao diện chỉ có một trang nằm sẵn trong app
            }

            /** Tiến trình vẽ trang bị hệ thống thu hồi: dựng lại màn hình thay vì để app sập. */
            public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) {
                if (!isDestroyed()) recreate();
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                ready = true;
                pushInsets();
            }
        });
        bridge = new Bridge(this);
        web.addJavascriptInterface(bridge, "Native");
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        final float density = getResources().getDisplayMetrics().density;
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets in) {
                int bottom = in.getSystemWindowInsetBottom(), nav = in.getStableInsetBottom();
                boolean keyboard = bottom > nav + 80 * density;
                root.setPadding(0, 0, 0, keyboard ? bottom : 0);
                insetTop = in.getSystemWindowInsetTop() / density;
                insetBottom = keyboard ? 0 : bottom / density;
                pushInsets();
                return in.consumeSystemWindowInsets(); // đã tự chừa chỗ, WebView không cần xử lý thêm
            }
        });
        applyTheme();
        web.loadUrl("file:///android_asset/index.html");
        if (getIntent().getBooleanExtra("start", false)) requestStart();
        if (saved == null) ask = getIntent().getStringExtra("ask");
    }

    private void pushInsets() {
        if (ready) js("__insets(" + insetTop + "," + insetBottom + ")");
    }

    boolean dark() {
        String t = Core.get(this).prefs.getString("theme", "auto");
        if (t.equals("dark")) return true;
        if (t.equals("light")) return false;
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    void applyTheme() {
        boolean d = dark();
        getWindow().getDecorView().setBackgroundColor(d ? 0xFF000000 : 0xFFECF1EF);
        Compat.systemBars(this, d);
        if (ready) js("__theme(" + d + ")");
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        applyTheme();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
        if (ready) js("__visible(true)");
    }

    @Override
    protected void onPause() {
        if (ready) js("__visible(false)");
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        bridge.close();
        web.destroy();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.getBooleanExtra("start", false)) requestStart();
        ask = i.getStringExtra("ask");
        if (ready && ask != null) js("__intent(" + org.json.JSONObject.quote(takeAsk()) + ")");
    }

    /** Màn hình mà thông báo hoặc nút cài đặt nhanh muốn mở; chỉ dùng một lần. */
    synchronized String takeAsk() {
        String a = ask;
        ask = null;
        return a == null ? "" : a;
    }

    @Override
    protected void onStop() {
        Core.get(this).unlockedUntil = 0; // rời app là khoá lại
        super.onStop();
    }

    void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (!isDestroyed()) web.evaluateJavascript(code, null);
            }
        });
    }

    void tick() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                web.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
        });
    }

    void requestStart() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Intent consent;
                try {
                    consent = VpnService.prepare(MainActivity.this);
                    if (consent != null) {
                        startActivityForResult(consent, VPN);
                        return;
                    }
                } catch (ActivityNotFoundException e) {
                    Core.get(MainActivity.this).error = "Máy này không hỗ trợ kết nối VPN.";
                    return;
                }
                startVpn();
            }
        });
    }

    private void startVpn() {
        startService(new Intent(this, LangVpnService.class).setAction(LangVpnService.START));
        String p = "android.permission.POST_NOTIFICATIONS";
        Core core = Core.get(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(p) != 0 && !core.flag("askedNotify", false)) {
            core.prefs.edit().putBoolean("askedNotify", true).apply();
            requestPermissions(new String[]{p}, 2);
        }
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != VPN) return;
        if (result == RESULT_OK) startVpn();
        else Toast.makeText(this, "Cần đồng ý yêu cầu kết nối thì Lặng mới lọc được quảng cáo", Toast.LENGTH_LONG).show();
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("__back()", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) moveTaskToBack(true);
            }
        });
    }
}
