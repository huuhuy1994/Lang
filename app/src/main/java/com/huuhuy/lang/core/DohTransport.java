package com.huuhuy.lang.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** DNS qua HTTPS (RFC 8484), dùng cổng 443 nên hiếm khi bị mạng chặn. */
public final class DohTransport implements Transport {
    private final URL url;

    public DohTransport(String url) throws IOException {
        this.url = new URL(url);
    }

    @Override
    public String label() {
        return "DNS qua HTTPS";
    }

    @Override
    public void reset() {}

    @Override
    public byte[] query(byte[] q) throws IOException {
        byte[] body = q.clone();
        body[0] = body[1] = 0; // RFC 8484 khuyên dùng mã 0
        HttpURLConnection c = (HttpURLConnection) url.openConnection();
        c.setConnectTimeout(4000);
        c.setReadTimeout(5000);
        c.setInstanceFollowRedirects(false);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/dns-message");
        c.setRequestProperty("Accept", "application/dns-message");
        OutputStream out = c.getOutputStream();
        out.write(body);
        out.close();
        int code = c.getResponseCode();
        if (code != 200) {
            c.disconnect();
            throw new IOException("Máy chủ DNS trả lỗi " + code);
        }
        InputStream in = c.getInputStream();
        ByteArrayOutputStream o = new ByteArrayOutputStream(512);
        byte[] buf = new byte[2048];
        int n;
        while ((n = in.read(buf)) > 0 && o.size() < 65536) o.write(buf, 0, n);
        in.close();
        byte[] a = o.toByteArray();
        if (a.length < 12) throw new IOException("Phản hồi DNS không hợp lệ");
        a[0] = q[0];
        a[1] = q[1];
        return a;
    }
}
