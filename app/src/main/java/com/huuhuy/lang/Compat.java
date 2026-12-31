package com.huuhuy.lang;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.Window;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;

/** Các hàm có từ Android 8 trở lên, gọi gián tiếp để mã nguồn biên dịch được với SDK gọn. */
final class Compat {
    static final String TAG = "Lang";
    private static Method ownerUid;

    private Compat() {}

    private static Object call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        return target.getClass().getMethod(name, types).invoke(target, args);
    }

    static void startService(Context c, Intent i) {
        try {
            Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
        } catch (Exception e) {
            Log.w(TAG, "startForegroundService", e);
        }
    }

    static Notification.Builder builder(Context c, String channel) {
        try {
            return Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, channel);
        } catch (Exception e) {
            return new Notification.Builder(c);
        }
    }

    static void createChannel(NotificationManager m, NotificationChannel ch) {
        try {
            call(m, "createNotificationChannel", new Class<?>[]{NotificationChannel.class}, ch);
        } catch (Exception e) {
            Log.w(TAG, "channel", e);
        }
    }

    /** Từ Android 14 phải nêu loại dịch vụ: 1024 = VPN hệ thống cho phép, 1<<30 = mục đích riêng. */
    static void startForeground(Service s, int id, Notification n) {
        if (Build.VERSION.SDK_INT < 34) {
            try {
                s.startForeground(id, n);
            } catch (RuntimeException e) {
                // Hệ thống tự dựng lại dịch vụ lúc app ở nền: VPN vẫn chạy, chỉ thiếu thông báo.
                Log.w(TAG, "startForeground", e);
            }
            return;
        }
        for (int type : new int[]{1024, 1 << 30}) {
            try {
                Service.class.getMethod("startForeground", int.class, Notification.class, int.class).invoke(s, id, n, type);
                return;
            } catch (Exception e) {
                Log.w(TAG, "startForeground " + type, e);
            }
        }
    }

    static void notMetered(VpnService.Builder b) {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            VpnService.Builder.class.getMethod("setMetered", boolean.class).invoke(b, false);
        } catch (Exception e) {
            Log.w(TAG, "setMetered", e);
        }
    }

    static boolean watchDefaultNetwork(ConnectivityManager cm, ConnectivityManager.NetworkCallback cb) {
        try {
            ConnectivityManager.class.getMethod("registerDefaultNetworkCallback", ConnectivityManager.NetworkCallback.class).invoke(cm, cb);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "networkCallback", e);
            return false;
        }
    }

    /** Tên máy chủ "DNS riêng tư" đang đặt trong cài đặt máy, hoặc null nếu tắt/tự động. */
    static String privateDns(Context c) {
        if (Build.VERSION.SDK_INT < 28) return null;
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            LinkProperties p = n == null ? null : cm.getLinkProperties(n);
            if (p == null) return null;
            Object name = LinkProperties.class.getMethod("getPrivateDnsServerName").invoke(p);
            return name == null || name.toString().isEmpty() ? null : name.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Phiên bản thành phần WebView của máy. */
    static String webView(Context c) {
        try {
            Object p = android.webkit.WebView.class.getMethod("getCurrentWebViewPackage").invoke(null);
            return p == null ? "?" : ((android.content.pm.PackageInfo) p).packageName + " " + ((android.content.pm.PackageInfo) p).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    static int ownerUid(ConnectivityManager cm, int proto, InetSocketAddress local, InetSocketAddress remote) {
        if (Build.VERSION.SDK_INT < 29) return -1;
        try {
            if (ownerUid == null) {
                ownerUid = ConnectivityManager.class.getMethod("getConnectionOwnerUid", int.class, InetSocketAddress.class, InetSocketAddress.class);
            }
            return (Integer) ownerUid.invoke(cm, proto, local, remote);
        } catch (Exception e) {
            return -1;
        }
    }

    static void systemBars(Activity a, boolean dark) {
        Window w = a.getWindow();
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | 0x10; // 0x10: thanh điều hướng nền sáng
        w.getDecorView().setSystemUiVisibility(flags);
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Window.class.getMethod("setNavigationBarContrastEnforced", boolean.class).invoke(w, false);
            } catch (Exception ignored) {
                // chỉ ảnh hưởng thẩm mỹ
            }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Object ctl = Window.class.getMethod("getInsetsController").invoke(w);
                if (ctl != null) {
                    Class<?> k = Class.forName("android.view.WindowInsetsController");
                    int mask = 8 | 16;
                    k.getMethod("setSystemBarsAppearance", int.class, int.class).invoke(ctl, dark ? 0 : mask, mask);
                }
            } catch (Exception ignored) {
                // đã đặt bằng cờ cũ ở trên
            }
        }
    }
}
