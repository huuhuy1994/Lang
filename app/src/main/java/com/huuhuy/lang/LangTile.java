package com.huuhuy.lang;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Nút bật tắt trong khu vực cài đặt nhanh. */
public final class LangTile extends TileService {
    static void refresh(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, LangTile.class));
        } catch (RuntimeException ignored) {
            // người dùng chưa thêm nút này
        }
    }

    @Override
    public void onStartListening() {
        show(Core.get(this).running);
    }

    private void show(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setLabel(on && Core.get(this).paused() ? "Lặng: tạm dừng" : "Lặng");
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    public void onClick() {
        LangVpnService s = LangVpnService.current;
        if (s != null && Core.get(this).running && Core.get(this).hasPin()) {
            open(new Intent(this, MainActivity.class).putExtra("ask", "stop"));
        } else if (s != null && Core.get(this).running) {
            s.shutdown(true);
            show(false);
        } else if (VpnService.prepare(this) == null) {
            Compat.startService(this, new Intent(this, LangVpnService.class).setAction(LangVpnService.START));
            show(true);
        } else {
            open(new Intent(this, MainActivity.class).putExtra("start", true));
        }
    }

    private void open(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 9, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(i);
        }
    }
}
