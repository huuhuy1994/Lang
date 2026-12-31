package com.huuhuy.lang.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Bộ nhớ đệm phản hồi, giúp mở trang nhanh hơn và bớt truy vấn ra mạng. */
public final class DnsCache {
    private static final int MAX = 4000;
    /** Bản quá hạn dưới 3 giờ vẫn được trả ngay, rồi làm mới ở nền: trang quen mở tức thì. */
    private static final long STALE = 3 * 3600000L;

    private static final class Item {
        byte[] data;
        Dns.Response info;
        long stored, expires;
    }

    private final LinkedHashMap<String, Item> map = new LinkedHashMap<String, Item>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Item> e) {
            return size() > MAX;
        }
    };

    public synchronized void clear() {
        map.clear();
    }

    public void put(Dns.Question q, byte[] data, Dns.Response info, long now) {
        if (info.truncated || (info.rcode != 0 && info.rcode != 3)) return;
        int ttl = info.minTtl < 0 ? 30 : Math.max(10, Math.min(3600, info.minTtl));
        if (info.addresses.isEmpty()) ttl = Math.min(ttl, 60);
        Item e = new Item();
        e.data = data.clone();
        e.info = info;
        e.stored = now;
        e.expires = now + ttl * 1000L;
        synchronized (this) {
            map.put(q.type + q.name, e);
        }
    }

    public byte[] get(Dns.Question q, byte[] query, long now) {
        Item e;
        synchronized (this) {
            e = map.get(q.type + q.name);
            if (e == null) return null;
            if (e.expires + STALE <= now || e.stored > now) {
                map.remove(q.type + q.name);
                return null;
            }
        }
        if (e.data.length < q.end) return null;
        byte[] r = e.data.clone();
        // Trả đúng mã truy vấn và cách viết hoa/thường của bên hỏi.
        r[0] = query[0];
        r[1] = query[1];
        System.arraycopy(query, 12, r, 12, q.end - 12);
        Dns.age(r, e.info, (now - e.stored) / 1000);
        return r;
    }

    public synchronized void remove(Dns.Question q) {
        map.remove(q.type + q.name);
    }

    public synchronized boolean isStale(Dns.Question q, long now) {
        Item e = map.get(q.type + q.name);
        return e == null || e.expires <= now;
    }
}
