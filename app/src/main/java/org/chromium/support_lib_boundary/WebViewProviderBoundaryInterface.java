package org.chromium.support_lib_boundary;

import java.lang.reflect.InvocationHandler;

/** Trích từ giao diện công khai mà thư viện AndroidX WebKit dùng; tên lớp phải giữ nguyên. */
public interface WebViewProviderBoundaryInterface {
    InvocationHandler addDocumentStartJavaScript(String script, String[] allowedOriginRules);
}
