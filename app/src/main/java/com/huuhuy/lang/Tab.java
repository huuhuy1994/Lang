package com.huuhuy.lang;

import android.webkit.WebView;
import java.util.LinkedHashMap;
import java.util.Map;

/** Một tab. WebView có thể đã được giải phóng để nhường bộ nhớ, khi đó web là null. */
final class Tab {
    private static int next = 1;
    final int id = next++;
    WebView web;
    boolean early;
    volatile String url = "", title = "";
    /** Địa chỉ trang đang mở, đọc từ luồng mạng. */
    volatile String page = "";
    volatile boolean blockedPage;
    volatile String link;
    volatile long linkAt;
    boolean desktop, opened;
    int progress = 100;
    String upgraded, cleaned;
    long used;
    private final Map<String, Integer> hosts = new LinkedHashMap<String, Integer>();
    private int blocked;

    synchronized int count(String host) {
        Integer n = hosts.get(host);
        if (n != null || hosts.size() < 200) hosts.put(host, n == null ? 1 : n + 1);
        return ++blocked;
    }

    synchronized void clear() {
        hosts.clear();
        blocked = 0;
    }

    synchronized int blocked() {
        return blocked;
    }

    synchronized Map<String, Integer> hosts() {
        return new LinkedHashMap<String, Integer>(hosts);
    }
}
