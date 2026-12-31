package com.huuhuy.lang.core;

import java.io.IOException;

/** Một đường gửi truy vấn tới máy chủ DNS. */
public interface Transport {
    byte[] query(byte[] q) throws IOException;

    /** Bỏ các kết nối đang mở, dùng khi đổi mạng. */
    void reset();

    String label();
}
