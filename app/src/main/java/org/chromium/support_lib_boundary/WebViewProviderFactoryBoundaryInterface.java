package org.chromium.support_lib_boundary;

import android.webkit.WebView;
import java.lang.reflect.InvocationHandler;

/** Trích từ giao diện công khai mà thư viện AndroidX WebKit dùng; tên lớp phải giữ nguyên. */
public interface WebViewProviderFactoryBoundaryInterface {
    InvocationHandler createWebView(WebView webview);
}
