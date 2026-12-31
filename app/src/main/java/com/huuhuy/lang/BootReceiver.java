package com.huuhuy.lang;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;

/** Bật lại sau khi khởi động máy hoặc cập nhật app, nếu trước đó đang bật. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(a);
        if (!boot && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) return;
        Core core = Core.get(c);
        if (!core.flag("enabled", false) || (boot && !core.flag("autostart", true))) return;
        if (VpnService.prepare(c) != null) return;
        Compat.startService(c, new Intent(c, LangVpnService.class).setAction(LangVpnService.START));
    }
}
