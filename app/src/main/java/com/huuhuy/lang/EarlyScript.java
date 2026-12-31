package com.huuhuy.lang;

import android.os.Build;
import android.util.Log;
import android.webkit.WebView;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import org.chromium.support_lib_boundary.WebViewProviderBoundaryInterface;
import org.chromium.support_lib_boundary.WebViewProviderFactoryBoundaryInterface;

/** Đăng ký mã chạy trước mọi mã của trang, giống WebViewCompat.addDocumentStartJavaScript. */
final class EarlyScript {
    static volatile Boolean supported;

    private EarlyScript() {}

    static boolean add(WebView w, String script) {
        if (Build.VERSION.SDK_INT < 28 || Boolean.FALSE.equals(supported)) return false;
        try {
            ClassLoader l = (ClassLoader) WebView.class.getMethod("getWebViewClassLoader").invoke(null);
            Method m = Class.forName("org.chromium.support_lib_glue.SupportLibReflectionUtil", false, l)
                    .getDeclaredMethod("createWebViewProviderFactory");
            WebViewProviderFactoryBoundaryInterface f = cast(WebViewProviderFactoryBoundaryInterface.class, m.invoke(null));
            cast(WebViewProviderBoundaryInterface.class, f.createWebView(w)).addDocumentStartJavaScript(script, new String[]{"*"});
            supported = true;
            return true;
        } catch (Exception e) {
            Log.w(Compat.TAG, "documentStart", e);
        } catch (LinkageError e) {
            Log.w(Compat.TAG, "documentStart", e);
        }
        supported = false;
        return false;
    }

    private static <T> T cast(Class<T> c, Object handler) {
        return c.cast(Proxy.newProxyInstance(EarlyScript.class.getClassLoader(), new Class<?>[]{c}, (InvocationHandler) handler));
    }
}
