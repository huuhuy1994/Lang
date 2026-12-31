package com.huuhuy.lang.core;

import java.util.Calendar;

/** Khung giờ chặn theo ngày trong tuần, có thể kéo qua nửa đêm. */
public final class Schedule {
    /** Phút trong ngày; days: bit 0 là thứ Hai, bit 6 là Chủ nhật, tính theo ngày bắt đầu khung giờ. */
    public final int from, to, days;

    public Schedule(int from, int to, int days) {
        this.from = from;
        this.to = to;
        this.days = days;
    }

    public boolean active(Calendar c) {
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int day = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        if (from == to) return on(day);
        if (from < to) return on(day) && m >= from && m < to;
        return on(day) && m >= from || on((day + 6) % 7) && m < to;
    }

    private boolean on(int day) {
        return (days >> day & 1) != 0;
    }
}
