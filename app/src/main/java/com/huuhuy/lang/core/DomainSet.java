package com.huuhuy.lang.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** Tập tên miền bất biến: mảng băm 64 bit đã sắp xếp, 8 byte cho mỗi miền. */
public final class DomainSet {
    public static final DomainSet EMPTY = new DomainSet(new long[0]);
    private final long[] v;

    private DomainSet(long[] sorted) {
        v = sorted;
    }

    public int size() {
        return v.length;
    }

    /** Miền này hoặc một miền cha của nó có trong tập hay không. */
    public boolean matches(String domain) {
        if (v.length == 0) return false;
        long h = DomainHash.OFFSET;
        for (int i = domain.length() - 1; i >= 0; i--) {
            char c = domain.charAt(i);
            if (c == '.' && has(DomainHash.finish(h))) return true;
            h = DomainHash.step(h, c);
        }
        return has(DomainHash.finish(h));
    }

    /** Chính miền này có trong tập, không xét miền cha. */
    public boolean contains(String domain) {
        return has(DomainHash.of(domain));
    }

    private boolean has(long h) {
        return Arrays.binarySearch(v, h) >= 0;
    }

    /** Số tên miền khác nhau trong nhiều tập, trộn tuần tự nên không tốn thêm bộ nhớ. */
    static int distinct(DomainSet[] sets) {
        int[] at = new int[sets.length];
        int n = 0;
        while (true) {
            long min = Long.MAX_VALUE;
            boolean any = false;
            for (int i = 0; i < sets.length; i++) {
                if (at[i] < sets[i].v.length) {
                    any = true;
                    min = Math.min(min, sets[i].v[at[i]]);
                }
            }
            if (!any) return n;
            n++;
            for (int i = 0; i < sets.length; i++) if (at[i] < sets[i].v.length && sets[i].v[at[i]] == min) at[i]++;
        }
    }

    public static DomainSet of(Iterable<String> domains) {
        Builder b = new Builder();
        for (String d : domains) b.add(d);
        return b.build();
    }

    public void write(DataOutputStream out) throws IOException {
        out.writeInt(v.length);
        byte[] buf = new byte[8192];
        int n = 0;
        for (long x : v) {
            for (int s = 56; s >= 0; s -= 8) buf[n++] = (byte) (x >>> s);
            if (n == buf.length) {
                out.write(buf, 0, n);
                n = 0;
            }
        }
        out.write(buf, 0, n);
    }

    public static DomainSet read(DataInputStream in) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > 8000000) throw new IOException("bad list size " + count);
        long[] a = new long[count];
        byte[] buf = new byte[8192];
        int i = 0;
        while (i < count) {
            int take = Math.min(1024, count - i);
            in.readFully(buf, 0, take * 8);
            for (int k = 0; k < take; k++) {
                long x = 0;
                for (int j = 0; j < 8; j++) x = (x << 8) | (buf[k * 8 + j] & 0xff);
                a[i++] = x;
            }
        }
        return new DomainSet(a);
    }

    public static final class Builder {
        private long[] a = new long[4096];
        private int n;

        public void add(String domain) {
            if (n == a.length) a = Arrays.copyOf(a, n + (n >> 1));
            a[n++] = DomainHash.of(domain);
        }

        /** Bỏ các miền trong tập khác, dùng cho luật $badfilter. */
        void removeAll(DomainSet other) {
            if (other.v.length == 0) return;
            int w = 0;
            for (int i = 0; i < n; i++) if (!other.has(a[i])) a[w++] = a[i];
            n = w;
        }

        public DomainSet build() {
            Arrays.sort(a, 0, n);
            int w = 0;
            for (int i = 0; i < n; i++) if (i == 0 || a[i] != a[i - 1]) a[w++] = a[i];
            return new DomainSet(Arrays.copyOf(a, w));
        }
    }
}
