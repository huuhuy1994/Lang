package com.huuhuy.lang;

import android.app.Application;

/** Khởi động phần tự cập nhật trong nền cùng ứng dụng. */
public final class LangApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        AutoUpdate.start(this);
    }
}
