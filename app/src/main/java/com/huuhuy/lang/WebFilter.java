package com.huuhuy.lang;

import android.util.Log;
import android.webkit.WebResourceResponse;
import com.huuhuy.lang.core.AdEngine;
import com.huuhuy.lang.core.OwnRules;
import com.huuhuy.lang.core.Rules;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bộ lọc dùng chung cho mọi tab của trình duyệt. */
final class WebFilter {
    private static WebFilter instance;

    private final Core core;
    /** Tên ngẫu nhiên mỗi lần chạy để trang web không dò ra cầu nối. */
    final String bridge = "_" + Long.toString(Math.abs(new java.util.Random().nextLong()), 36);
    /** Số đếm gần nhất khi xem YouTube, xem page.js. */
    static volatile String youtube;
    private volatile AdEngine engine;
    private volatile String script;
    private boolean loading, again;

    static synchronized WebFilter get(Core c) {
        if (instance == null) {
            instance = new WebFilter(c);
            instance.reload();
        }
        return instance;
    }

    /** Danh sách vừa tải xong: nạp lại nếu trình duyệt đang dùng. */
    static synchronized void changed() {
        if (instance != null) instance.reload();
    }

    private WebFilter(Core c) {
        core = c;
    }

    synchronized void reload() {
        if (loading) {
            again = true;
            return;
        }
        loading = true;
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                boolean more = true;
                while (more) {
                    try {
                        build();
                    } catch (IOException e) {
                        Log.w(Compat.TAG, "web filter", e);
                    } catch (OutOfMemoryError e) {
                        Log.w(Compat.TAG, "web filter: hết bộ nhớ");
                    }
                    synchronized (WebFilter.this) {
                        more = again;
                        again = false;
                        if (!more) loading = false;
                        WebFilter.this.notifyAll();
                    }
                }
            }
        }, "lang-webfilter");
        t.setPriority(Thread.MAX_PRIORITY);
        t.start();
    }

    private void build() throws IOException {
        AdEngine e = new AdEngine();
        OwnRules own = core.ownRules();
        if (own != null) e.load(new ByteArrayInputStream(own.text.getBytes("UTF-8")));
        for (Catalog.Source s : core.sources()) {
            File f = core.webFile(s.id);
            if (!s.group.equals("web") || !core.isOn(s) || !f.exists()) continue;
            InputStream in = new FileInputStream(f);
            try {
                e.load(in);
            } finally {
                in.close();
            }
        }
        StringBuilder g = new StringBuilder("[");
        for (String s : e.generic()) AdEngine.quote(g.length() > 1 ? g.append(',') : g, s);
        script = text("page.js").replace("__BR__", bridge).replace("__G__", g.append(']'));
        engine = e;
    }

    String text(String asset) throws IOException {
        InputStream in = core.ctx.getAssets().open(asset);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            return o.toString("UTF-8");
        } finally {
            in.close();
        }
    }

    AdEngine engine(long wait) {
        AdEngine e = engine;
        if (e != null || wait <= 0) return e;
        synchronized (this) {
            long end = System.currentTimeMillis() + wait;
            try {
                while (engine == null && loading && System.currentTimeMillis() < end) wait(100);
            } catch (InterruptedException x) {
                Thread.currentThread().interrupt();
            }
            return engine;
        }
    }

    String script(long wait) {
        engine(wait);
        return script;
    }

    boolean off(String url) {
        return core.set("weboff").contains(AdEngine.site(AdEngine.host(url)));
    }

    /** Cấu hình ẩn phần tử và vá trang cho một địa chỉ. */
    String page(String url) {
        AdEngine e = engine(1500);
        if (e == null || off(url) || (e.pageFlags(url) & AdEngine.DOC) != 0) return "{\"off\":1}";
        String site = AdEngine.site(AdEngine.host(url)) + "##";
        List<String> mine = new ArrayList<String>();
        for (String h : core.set("hide")) if (h.startsWith(site)) mine.add(h.substring(site.length()));
        return e.page(url, mine);
    }

    /** Quyết định cho một yêu cầu con. Trả về null nếu cho qua. */
    AdEngine.Block check(String url, String page, int type) {
        AdEngine e = engine(1500);
        String host = AdEngine.host(url);
        if (host.isEmpty()) return null;
        if (e != null) {
            AdEngine.Block b = e.decide(url, page, type);
            if (b == AdEngine.ALLOWED) return null;
            if (b != null) return b;
        }
        // Máy chủ quảng cáo đã nằm trong bộ lọc tên miền cũng bị chặn ở đây.
        if (page == null || AdEngine.site(host).equals(AdEngine.site(AdEngine.host(page)))) return null;
        Rules.Verdict v = core.rules.check(host);
        return v.blocked() && v.code != Rules.BYPASS ? AdEngine.BLOCK : null;
    }

    // ---------- phản hồi thay thế

    private static final byte[] GIF = {71, 73, 70, 56, 57, 97, 1, 0, 1, 0, -128, 0, 0, 0, 0, 0, 0, 0, 0, 33, -7, 4, 1, 0, 0, 0, 0, 44, 0, 0, 0, 0, 1, 0, 1, 0, 0, 2, 2, 68, 1, 0, 59};
    private static final Map<String, String> JS = new HashMap<String, String>();

    static {
        JS.put("googlesyndication_adsbygoogle", "(()=>{const a=window.adsbygoogle=window.adsbygoogle||[];if(!a.loaded){a.loaded=true;a.push=()=>1}"
                + "const f=()=>document.querySelectorAll('.adsbygoogle').forEach(e=>{e.setAttribute('data-adsbygoogle-status','done');e.setAttribute('data-ad-status','filled')});"
                + "document.readyState==='loading'?document.addEventListener('DOMContentLoaded',f):f()})()");
        JS.put("googletagservices_gpt", "(()=>{const n=()=>{},t=function(){return this},z=()=>null,a=()=>[];const slot={addService:t,clearTargeting:t,defineSizeMapping:t,setTargeting:t,setCollapseEmptyDiv:t,setClickUrl:t,set:t,updateTargetingFromMap:t,setSafeFrameConfig:t,"
                + "setForceSafeFrame:t,setCategoryExclusion:t,clearCategoryExclusions:t,get:z,getTargeting:a,getTargetingKeys:a,getAdUnitPath:()=>'',getSlotElementId:()=>'',getResponseInformation:z,getAttributeKeys:a};const sl=()=>Object.create(slot);"
                + "const pa={addEventListener:t,removeEventListener:n,clear:n,clearTargeting:t,collapseEmptyDivs:n,defineOutOfPagePassback:sl,definePassback:sl,disableInitialLoad:n,display:n,enableAsyncRendering:n,enableLazyLoad:n,enableSingleRequest:n,enableSyncRendering:n,"
                + "enableVideoAds:n,get:z,getAttributeKeys:a,getTargeting:a,getTargetingKeys:a,getSlots:a,refresh:n,set:t,setCategoryExclusion:t,setCentering:n,setCookieOptions:t,setForceSafeFrame:t,setLocation:t,setPublisherProvidedId:t,setPrivacySettings:t,setRequestNonPersonalizedAds:t,"
                + "setSafeFrameConfig:t,setTargeting:t,setVideoContent:t,updateCorrelator:n,isInitialLoadDisabled:()=>false,setConfig:n};const g=window.googletag=window.googletag||{},c=g.cmd||[];Object.assign(g,{apiReady:true,pubadsReady:true,companionAds:()=>({addEventListener:t,enableSyncLoading:n,"
                + "setRefreshUnfilledSlots:n}),content:()=>({addEventListener:t,setContent:n}),defineOutOfPageSlot:sl,defineSlot:sl,defineUnit:sl,destroySlots:n,disablePublisherConsole:n,display:n,enableServices:n,getVersion:()=>'',pubads:()=>pa,setAdIframeTitle:n,setConfig:n,"
                + "sizeMapping:()=>({addSize:t,build:z}),enums:{OutOfPageFormat:{}}});g.cmd={push(f){try{f()}catch(e){}return 1}};while(c.length){g.cmd.push(c.shift())}})()");
        JS.put("google-analytics_analytics", "(()=>{const n=()=>{},t={get:n,set:n,send:n};const g=window[window.GoogleAnalyticsObject||'ga']=function(){const a=[...arguments];const f=a[a.length-1];if(f&&f.hitCallback)setTimeout(f.hitCallback,1);if(typeof a[0]==='function')a[0](t)};"
                + "g.create=()=>t;g.getByName=()=>t;g.getAll=()=>[t];g.remove=n;g.loaded=true})()");
        JS.put("google-analytics_ga", "(()=>{const n=()=>{},t=new Proxy({},{get:()=>()=>''});window._gaq={push:n};window._gat={_getTracker:()=>t,_createTracker:()=>t,_getTrackerByName:()=>t,_anonymizeIp:n}})()");
        JS.put("googletagmanager_gtm", "(()=>{const d=window.dataLayer=window.dataLayer||[];const p=d.push;d.push=function(o){if(o&&typeof o.eventCallback==='function')setTimeout(o.eventCallback,1);return Array.prototype.push.apply(this,arguments)};d.forEach(o=>o&&typeof o.eventCallback==='function'&&setTimeout(o.eventCallback,1));window.ga=window.ga||(()=>{})})()");
        JS.put("amazon_apstag", "(()=>{const n=()=>{};window.apstag={fetchBids(c,f){if(typeof f==='function')f([])},init:n,setDisplayBids:n,targetingKeys:()=>[]}})()");
        JS.put("prebid-ads", "window.canRunAds=true;window.isAdBlockActive=false;");
        JS.put("ampproject_v0", "(()=>{const s=document.createElement('style');s.textContent='body{animation:none!important;visibility:visible!important}';document.head.appendChild(s)})()");
    }

    WebResourceResponse response(AdEngine.Block b, int type) {
        String r = b.redirect == null ? "" : b.redirect.replace(".js", "");
        if (r.equals("google-ima") || r.equals("google-ima3")) {
            try {
                String p = text("page.js");
                return reply("application/javascript", "(()=>{const W=window,noop=()=>{};"
                        + p.substring(p.indexOf("/*IMA*/"), p.indexOf("/*HẾT IMA*/")) + ";ima()})()");
            } catch (IOException e) {
                return reply("application/javascript", "");
            }
        }
        if (JS.containsKey(r)) return reply("application/javascript", JS.get(r));
        if ((type & AdEngine.IMAGE) != 0) return reply("image/gif", GIF);
        if ((type & AdEngine.FRAME) != 0) return reply("text/html", "<!DOCTYPE html><title></title>");
        if ((type & AdEngine.CSS) != 0) return reply("text/css", "");
        if ((type & AdEngine.SCRIPT) != 0) return reply("application/javascript", "");
        return reply("text/plain", "");
    }

    static WebResourceResponse reply(String mime, String text) {
        try {
            return reply(mime, text.getBytes("UTF-8"));
        } catch (java.io.UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static WebResourceResponse reply(String mime, byte[] data) {
        WebResourceResponse r = new WebResourceResponse(mime, "utf-8", new ByteArrayInputStream(data));
        r.setResponseHeaders(Collections.singletonMap("Access-Control-Allow-Origin", "*"));
        return r;
    }
}
