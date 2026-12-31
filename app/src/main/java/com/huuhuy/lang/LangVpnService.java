package com.huuhuy.lang;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;
import com.huuhuy.lang.core.Bypass;
import com.huuhuy.lang.core.IpPacket;
import com.huuhuy.lang.core.Pipeline;
import java.io.FileDescriptor;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** VPN cục bộ: chỉ nhận gói DNS, mọi dữ liệu khác đi thẳng ra mạng như bình thường. */
public final class LangVpnService extends VpnService implements Pipeline.Output, Pipeline.Owner {
    static final String START = "com.huuhuy.lang.START", STOP = "com.huuhuy.lang.STOP",
            RELOAD = "com.huuhuy.lang.RELOAD", PAUSE = "com.huuhuy.lang.PAUSE", RESUME = "com.huuhuy.lang.RESUME";
    private static final String CHANNEL = "status", ALERT = "alert";
    private static final String ADDRESS = "10.111.222.1", DNS = "10.111.222.2",
            ADDRESS6 = "fd1a:6e67:2026::1";

    static volatile LangVpnService current;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Integer, String> owners = new HashMap<Integer, String>();
    private Core core;
    private ConnectivityManager cm;
    private PowerManager power;
    private volatile Tunnel tunnel;
    private volatile Pipeline pipeline;
    private ConnectivityManager.NetworkCallback watcher;
    private volatile long lastNotify;
    private volatile boolean stopped, bypass;
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            refreshNotification();
            LangTile.refresh(LangVpnService.this);
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        core = Core.get(this);
        cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        power = (PowerManager) getSystemService(Context.POWER_SERVICE);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Trạng thái chặn", 2);
        ch.setShowBadge(false);
        Compat.createChannel(notifications(), ch);
        Compat.createChannel(notifications(), new NotificationChannel(ALERT, "Cảnh báo trang giả mạo", 3));
    }

    private NotificationManager notifications() {
        return (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null || intent.getAction() == null ? START : intent.getAction();
        if (core.hasPin() && (STOP.equals(action) || PAUSE.equals(action))) return START_STICKY; // thông báo cũ từ trước khi đặt mã
        if (STOP.equals(action)) {
            shutdown(true);
            return START_NOT_STICKY;
        }
        Compat.startForeground(this, 1, notification());
        if (PAUSE.equals(action)) core.setPaused(System.currentTimeMillis() + 300000);
        if (RESUME.equals(action)) core.setPaused(0);
        if (tunnel == null && !core.starting) {
            stopped = false;
            core.starting = true;
            core.error = null;
            current = this;
            runStart();
        } else if (RELOAD.equals(action)) {
            runStart();
        }
        return START_STICKY;
    }

    private void runStart() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                start();
            }
        }, "lang-start").start();
    }

    private synchronized void start() {
        try {
            core.awaitRules();
            if (stopped) return;
            if (pipeline == null) {
                Pipeline p = new Pipeline(this, core, this);
                pipeline = p;
                core.pipeline = p;
                p.setRules(core.rules);
                p.setPausedUntil(core.pausedUntil);
                core.applyUpstream();
            }
            bypass = core.bypassOn();
            ParcelFileDescriptor pfd = establish();
            if (pfd == null) throw new IllegalStateException("Chưa được cấp quyền kết nối VPN. Hãy bật lại và chọn Đồng ý.");
            Tunnel old = tunnel;
            tunnel = new Tunnel(pfd);
            if (old != null) old.close();
            else core.startedAt = System.currentTimeMillis();
            core.prefs.edit().putBoolean("enabled", true).apply();
            core.running = true;
            core.starting = false;
            if (stopped) {
                shutdown(false);
                return;
            }
            watchNetwork();
            core.maybeUpdate();
            main.post(refresh);
        } catch (Exception e) {
            Log.e(Compat.TAG, "start", e);
            core.error = e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().startsWith("Chưa")
                    ? e.getMessage() : "Không mở được kết nối VPN. Tắt ứng dụng VPN khác rồi thử lại.";
            shutdown(true);
        } finally {
            core.starting = false;
        }
    }

    private ParcelFileDescriptor establish() {
        Builder b = new Builder();
        b.setSession("Lặng");
        b.addAddress(ADDRESS, 30);
        b.addDnsServer(DNS);
        b.addRoute(DNS, 32);
        if (core.bypassOn()) routes(b);
        b.allowFamily(OsConstants.AF_INET);
        b.allowFamily(OsConstants.AF_INET6);
        b.allowBypass();
        b.setBlocking(true);
        b.setMtu(1500);
        b.setConfigureIntent(openApp());
        Compat.notMetered(b);
        Set<String> skip = core.set("excluded");
        skip.add(getPackageName()); // truy vấn của chính app phải ra mạng thật
        for (String pkg : skip) {
            try {
                b.addDisallowedApplication(pkg);
            } catch (PackageManager.NameNotFoundException e) {
                Log.i(Compat.TAG, "đã gỡ " + pkg);
            }
        }
        return b.establish();
    }

    /** Dẫn các máy chủ DNS ghi cứng về app. Phần IPv6 bỏ qua được nếu máy không hỗ trợ. */
    private static void routes(Builder b) {
        for (String ip : Bypass.IPV4) b.addRoute(ip, 32);
        try {
            b.addAddress(ADDRESS6, 126);
            for (String ip : Bypass.IPV6) b.addRoute(ip, 128);
        } catch (IllegalArgumentException e) {
            Log.w(Compat.TAG, "ipv6", e);
        }
    }

    private void watchNetwork() {
        if (watcher != null) return;
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            private Network last;

            @Override
            public void onAvailable(Network n) {
                boolean changed = last != null && !last.equals(n);
                last = n;
                final Pipeline p = pipeline;
                if (changed && p != null) p.networkChanged();
                core.maybeUpdate();
            }

            /** Bật hay tắt DNS riêng tư của máy lúc đang chạy: phải dựng lại đường đi cho khớp. */
            @Override
            public void onLinkPropertiesChanged(Network n, LinkProperties p) {
                boolean now = core.bypassOn();
                if (now == bypass || stopped) return;
                bypass = now;
                core.rebuild();
                runStart();
            }
        };
        if (Compat.watchDefaultNetwork(cm, cb)) watcher = cb;
    }

    /** byUser: người dùng tắt hẳn, lần khởi động máy sau không tự bật lại. */
    void shutdown(boolean byUser) {
        stopped = true;
        if (byUser) core.prefs.edit().putBoolean("enabled", false).apply();
        final Tunnel t = tunnel;
        final Pipeline p = pipeline;
        tunnel = null;
        pipeline = null;
        core.pipeline = null;
        core.running = false;
        core.starting = false;
        core.pausedUntil = 0;
        current = null;
        if (watcher != null) {
            try {
                cm.unregisterNetworkCallback(watcher);
            } catch (IllegalArgumentException ignored) {
                // đã huỷ trước đó
            }
            watcher = null;
        }
        // Đóng kết nối mã hoá là thao tác mạng, không được làm ở luồng giao diện.
        new Thread(new Runnable() {
            @Override
            public void run() {
                if (t != null) t.close();
                if (p != null) p.shutdown();
                core.stats.save(true);
            }
        }, "lang-stop").start();
        main.removeCallbacks(refresh);
        main.post(new Runnable() {
            @Override
            public void run() {
                stopForeground(true);
                stopSelf();
                LangTile.refresh(LangVpnService.this);
            }
        });
    }

    @Override
    public void onRevoke() {
        core.error = "Ứng dụng VPN khác vừa thay thế Lặng. Android chỉ cho một VPN chạy cùng lúc.";
        shutdown(true);
    }

    @Override
    public void onDestroy() {
        if (current == this) shutdown(false);
        super.onDestroy();
    }

    // ---------- Pipeline

    @Override
    public void write(byte[] packet) {
        Tunnel t = tunnel;
        if (t != null) t.write(packet);
    }

    @Override
    public String find(IpPacket p) {
        try {
            int uid = Compat.ownerUid(cm, p.protocol,
                    new InetSocketAddress(InetAddress.getByAddress(p.address(true)), p.srcPort),
                    new InetSocketAddress(InetAddress.getByAddress(p.address(false)), p.dstPort));
            if (uid < 10000) return null;
            synchronized (owners) {
                if (!owners.containsKey(uid)) {
                    String[] names = getPackageManager().getPackagesForUid(uid);
                    owners.put(uid, names == null || names.length == 0 ? null : names[0]);
                }
                return owners.get(uid);
            }
        } catch (UnknownHostException e) {
            return null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    void onActivity(boolean blocked) {
        core.stats.save(false);
        long now = System.currentTimeMillis();
        if (!blocked || now - lastNotify < 20000 || !power.isInteractive()) return;
        lastNotify = now;
        main.post(refresh);
    }

    // ---------- thông báo

    private PendingIntent openApp() {
        return PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Mở app tới đúng màn hình; dùng khi cần nhập mã PIN hoặc tìm lỗi. */
    private PendingIntent ask(String what) {
        return PendingIntent.getActivity(this, what.hashCode(), new Intent(this, MainActivity.class).putExtra("ask", what),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private final Map<String, Long> warned = new HashMap<String, Long>();

    /** Báo khi vừa chặn một trang giả mạo, mỗi trang nhiều nhất một lần trong 6 giờ. */
    void warn(String host, String brand) {
        long now = System.currentTimeMillis();
        synchronized (warned) {
            Long last = warned.get(host);
            if (last != null && now - last < 21600000L) return;
            if (warned.size() > 200) warned.clear();
            warned.put(host, now);
        }
        Notification n = Compat.builder(this, ALERT).setSmallIcon(R.drawable.ic_stat).setColor(0xFFD9462F)
                .setContentTitle("Đã chặn trang giả mạo " + brand)
                .setContentText(host)
                .setStyle(new Notification.BigTextStyle().bigText(host + " đặt tên giống " + brand
                        + " nhưng không phải trang chính thức. Đừng nhập mật khẩu hay mã OTP."))
                .setContentIntent(ask("log")).setAutoCancel(true).build();
        notifications().notify(host.hashCode() | 2, n);
    }

    private Notification.Action action(String title, String action) {
        if (core.hasPin() && (action.equals(STOP) || action.equals(PAUSE))) {
            return new Notification.Action.Builder(R.drawable.ic_stat, title, ask(action.equals(STOP) ? "stop" : "pause")).build();
        }
        PendingIntent pi = PendingIntent.getService(this, action.hashCode(),
                new Intent(this, LangVpnService.class).setAction(action), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(R.drawable.ic_stat, title, pi).build();
    }

    private Notification notification() {
        boolean paused = core.paused();
        String text = paused
                ? "Chặn lại lúc " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(core.pausedUntil))
                : "Đã chặn " + NumberFormat.getInstance(new Locale("vi", "VN")).format(core.stats.blockedToday()) + " lượt hôm nay";
        Notification.Builder b = Compat.builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(paused ? "Đang tạm dừng" : "Đang chặn quảng cáo")
                .setContentText(text)
                .setContentIntent(openApp())
                .setColor(0xFF00795C)
                .setOngoing(true)
                .setShowWhen(false)
                .setOnlyAlertOnce(true);
        b.addAction(paused ? action("Chặn lại ngay", RESUME) : action("Tạm dừng 5 phút", PAUSE));
        if (!paused) b.addAction(new Notification.Action.Builder(R.drawable.ic_stat, "Ứng dụng lỗi?", ask("fix")).build());
        b.addAction(action("Tắt", STOP));
        return b.build();
    }

    void refreshNotification() {
        if (current != this) return;
        notifications().notify(1, notification());
        main.removeCallbacks(refresh);
        long left = core.pausedUntil - System.currentTimeMillis();
        if (left > 0) main.postDelayed(refresh, left + 300);
    }

    // ---------- đọc ghi giao diện mạng

    private final class Tunnel implements Runnable {
        private final ParcelFileDescriptor pfd;
        private final FileInputStream in;
        private final FileOutputStream out;
        private final FileDescriptor[] pipe;
        private boolean closed;

        Tunnel(ParcelFileDescriptor pfd) throws ErrnoException {
            this.pfd = pfd;
            in = new FileInputStream(pfd.getFileDescriptor());
            out = new FileOutputStream(pfd.getFileDescriptor());
            pipe = Os.pipe();
            new Thread(this, "lang-tunnel").start();
        }

        void write(byte[] packet) {
            synchronized (this) {
                if (closed) return;
                try {
                    out.write(packet);
                } catch (IOException e) {
                    Log.w(Compat.TAG, "tun write " + e.getMessage());
                }
            }
        }

        /** Đánh thức luồng đọc; chính luồng đó sẽ đóng các mô tả tệp. */
        void close() {
            synchronized (this) {
                if (closed) return;
                closed = true;
                try {
                    Os.write(pipe[1], new byte[]{1}, 0, 1);
                } catch (ErrnoException e) {
                    Log.w(Compat.TAG, "wake", e);
                } catch (IOException e) {
                    Log.w(Compat.TAG, "wake", e);
                }
            }
        }

        @Override
        public void run() {
            byte[] buf = new byte[32767];
            StructPollfd tun = new StructPollfd(), wake = new StructPollfd();
            tun.fd = pfd.getFileDescriptor();
            wake.fd = pipe[0];
            tun.events = wake.events = (short) OsConstants.POLLIN;
            StructPollfd[] fds = {tun, wake};
            try {
                while (true) {
                    tun.revents = wake.revents = 0;
                    try {
                        Os.poll(fds, -1);
                    } catch (ErrnoException e) {
                        if (e.errno == OsConstants.EINTR) continue;
                        throw e;
                    }
                    if (wake.revents != 0) break;
                    if ((tun.revents & OsConstants.POLLIN) != 0) {
                        int n = in.read(buf);
                        if (n <= 0) continue;
                        Pipeline p = pipeline;
                        if (p == null) continue;
                        try {
                            p.handle(buf, n);
                        } catch (RuntimeException e) {
                            Log.w(Compat.TAG, "packet", e);
                        }
                    } else if (tun.revents != 0) {
                        break;
                    }
                }
            } catch (ErrnoException e) {
                Log.w(Compat.TAG, "tunnel", e);
            } catch (IOException e) {
                Log.w(Compat.TAG, "tunnel", e);
            } finally {
                synchronized (this) {
                    closed = true;
                    try {
                        pfd.close();
                    } catch (IOException ignored) {
                        // đang đóng
                    }
                    for (FileDescriptor f : pipe) {
                        try {
                            Os.close(f);
                        } catch (ErrnoException ignored) {
                            // đang đóng
                        }
                    }
                }
                // Giao diện mạng hỏng ngoài ý muốn: mở lại sau một giây.
                if (tunnel == this && !stopped) {
                    main.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (tunnel == Tunnel.this && !stopped) runStart();
                        }
                    }, 1000);
                }
            }
        }
    }
}
