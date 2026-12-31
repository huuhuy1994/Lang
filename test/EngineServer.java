import com.huuhuy.lang.core.*; import com.sun.net.httpserver.*; import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*;
/** Cho trình duyệt thử nghiệm hỏi bộ máy lọc thật. */
public class EngineServer {
    static Map<String,String> q(HttpExchange x) throws Exception { Map<String,String> m = new HashMap<>(); for (String s : x.getRequestURI().getRawQuery().split("&")) { int i = s.indexOf('='); m.put(s.substring(0, i), URLDecoder.decode(s.substring(i + 1), "UTF-8")); } return m; }
    static void out(HttpExchange x, String s) throws IOException { byte[] b = s.getBytes("UTF-8"); x.getResponseHeaders().add("Access-Control-Allow-Origin", "*"); x.sendResponseHeaders(200, b.length == 0 ? -1 : b.length); if (b.length > 0) x.getResponseBody().write(b); x.close(); }
    interface H { String get(Map<String,String> q) throws Exception; }
    static HttpHandler h(H f) { return x -> { try { out(x, f.get(q(x))); } catch (Exception e) { e.printStackTrace(); x.close(); } }; }
    public static void main(String[] a) throws Exception {
        AdEngine e = new AdEngine(); for (String f : new String[]{"ag_2_optimized","ag_11_optimized","ag_18_optimized","abpvn_ublock","ua_filters","ua_quick-fixes","ua_filters-mobile"}) e.load(new FileInputStream("/tmp/lists/" + f + ".txt")); e.load(new FileInputStream("app/src/main/assets/lang.txt")); e.load(new FileInputStream(a[0]));
        StringBuilder g = new StringBuilder("["); for (String s : e.generic()) AdEngine.quote(g.length() > 1 ? g.append(',') : g, s); g.append("]");
        String js = new String(Files.readAllBytes(Paths.get("app/src/main/assets/page.js")), "UTF-8").replace("__BR__", "zzbr").replace("__G__", g);
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 8199), 0);
        s.createContext("/js", h(q -> js)); s.createContext("/c", h(q -> e.page(q.get("u"), new ArrayList<>()))); s.createContext("/b", h(q -> { AdEngine.Block b = e.match(q.get("u"), q.get("p"), Integer.parseInt(q.get("t"))); return b == null ? "0" : "1" + (b.redirect == null ? "" : b.redirect); }));
        s.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8)); s.start(); System.out.println("ok");
    }
}
