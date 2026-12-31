package com.huuhuy.lang.core;

/** Băm tên miền từ phải sang trái để kiểm tra mọi miền cha chỉ trong một lượt. */
public final class DomainHash {
    static final long OFFSET = 0xcbf29ce484222325L;
    static final long PRIME = 0x100000001b3L;

    private DomainHash() {}

    static long step(long h, char c) {
        return (h ^ c) * PRIME;
    }

    static long finish(long h) {
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        return h;
    }

    public static long of(String domain) {
        long h = OFFSET;
        for (int i = domain.length() - 1; i >= 0; i--) h = step(h, domain.charAt(i));
        return finish(h);
    }

    /** Chuẩn hoá: chữ thường, bỏ dấu chấm cuối. Trả về null nếu không phải tên miền hợp lệ. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(java.util.Locale.ROOT);
        int p = s.indexOf("://");
        if (p >= 0) s = s.substring(p + 3);
        p = s.indexOf('/');
        if (p >= 0) s = s.substring(0, p);
        p = s.indexOf(':');
        if (p >= 0) s = s.substring(0, p);
        if (s.startsWith("*.")) s = s.substring(2);
        while (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        while (s.startsWith(".")) s = s.substring(1);
        return isDomain(s) ? s : null;
    }

    public static boolean isDomain(String s) {
        int n = s.length();
        if (n < 3 || n > 253) return false;
        boolean dot = false, alpha = false;
        int label = 0;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            if (c == '.') {
                if (label == 0) return false;
                dot = true;
                alpha = false;
                label = 0;
                continue;
            }
            boolean letter = c >= 'a' && c <= 'z';
            boolean ok = letter || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok || ++label > 63) return false;
            if (letter) alpha = true;
        }
        // Nhãn cuối phải có chữ cái, nhờ vậy địa chỉ IP bị loại.
        return dot && label > 0 && alpha;
    }
}
