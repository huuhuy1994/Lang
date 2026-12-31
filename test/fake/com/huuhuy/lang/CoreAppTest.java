package com.huuhuy.lang;
import com.huuhuy.lang.core.*; import java.io.*; import java.net.*; import java.util.*;  import org.json.*;
public class CoreAppTest {
  static int ok, bad; static void t(String n, boolean c){ if(c) ok++; else {bad++; System.out.println("  HỎNG: "+n);} }
  static JSONObject list(Core c,String id) throws Exception { JSONArray a=c.lists(); for(int i=0;i<a.length();i++) if(a.getJSONObject(i).getString("id").equals(id)) return a.getJSONObject(i); return null; }
  static void waitIdle(Core c) throws Exception { for(int i=0;i<200&&(c.updating()||i<4);i++) Thread.sleep(50); Thread.sleep(700); }
  public static void main(String[] x) throws Exception {
    File d=new File("/tmp/fakefiles"); if(d.exists()) for(File f:d.listFiles()) { if(f.isDirectory()) for(File g:f.listFiles()) g.delete(); f.delete(); } d.mkdirs();
    final int[] hits={0,0}; final String[] body={"0.0.0.0 mot.test\n0.0.0.0 hai.test\n"};
    com.sun.net.httpserver.HttpServer s=com.sun.net.httpserver.HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
    s.createContext("/l", e->{ hits[0]++; String tag="\""+body[0].hashCode()+"\""; e.getResponseHeaders().add("ETag",tag); if(tag.equals(e.getRequestHeaders().getFirst("If-None-Match"))){hits[1]++; e.sendResponseHeaders(304,-1);} else {byte[] b=body[0].getBytes(); e.sendResponseHeaders(200,b.length); e.getResponseBody().write(b);} e.close(); });
    s.createContext("/html", e->{ byte[] b="<html><body>khong phai danh sach</body></html>".getBytes(); e.sendResponseHeaders(200,b.length); e.getResponseBody().write(b); e.close(); }); s.start(); String base="http://127.0.0.1:"+s.getAddress().getPort();
    Core c=Core.get(new android.content.Context()); c.awaitRules();
    // tắt các danh sách cần mạng thật
    for(String id:"abpvn adguard hagezi popup webbase webmobile webvn webcookie".split(" ")) c.prefs.edit().putBoolean("list_"+id,false).apply(); c.rebuild(); Thread.sleep(700);
    t("danh sách nhúng "+c.rules.size(), c.rules.size()==17886+85360+4975); t("chặn quảng cáo Việt", c.rules.check("media1.admicro.vn").blocked() && !c.rules.check("vnexpress.net").blocked());
    t("đếm hiển thị", list(c,"hostsvn").getInt("n")==17886 && list(c,"hostsvn").getBoolean("ready"));
    c.prefs.edit().putString("custom","[{\"id\":\"c1\",\"name\":\"Thử\",\"url\":\""+base+"/l\"},{\"id\":\"c2\",\"name\":\"Hỏng\",\"url\":\""+base+"/html\"},{\"id\":\"c3\",\"name\":\"Mất\",\"url\":\"http://127.0.0.1:1/x\"}]").putBoolean("list_c2",false).putBoolean("list_c3",false).apply();
    c.setList("c1",true); waitIdle(c); t("tải danh sách riêng", c.rules.check("a.mot.test").blocked() && "Thử".equals(c.rules.check("a.mot.test").source) && list(c,"c1").getInt("n")==2);
    for(String id:new String[]{"hostsvn","steven","vnthreat"}) c.prefs.edit().putBoolean("list_"+id,false).apply();
    c.updateAll(); waitIdle(c); t("lần sau dùng 304", hits[1]==1 && c.rules.check("mot.test").blocked());
    body[0]="ba.test\n"; c.updateAll(); waitIdle(c); t("nội dung mới thay cũ", c.rules.check("ba.test").blocked() && !c.rules.check("mot.test").blocked());
    c.setList("c2",true); c.setList("c3",true); waitIdle(c); t("báo lỗi trang không phải danh sách: "+list(c,"c2").optString("err"), list(c,"c2").optString("err").contains("Không thấy")); t("báo lỗi mạng", list(c,"c3").optString("err").contains("Chưa tải")); t("lỗi không ảnh hưởng danh sách khác", c.rules.check("ba.test").blocked());
    c.removeList("c1"); Thread.sleep(400); t("xoá danh sách", !c.rules.check("ba.test").blocked() && list(c,"c1")==null);
    t("đường dẫn sai", c.addList("","ftp://x.y/z")!=null && c.addList("","http://a.b/c")!=null);
    t("luật riêng", c.addRule("deny","https://Xau.vn/abc")==null && c.addRule("deny","xau")!=null); Thread.sleep(300); t("chặn tay", c.rules.check("m.xau.vn").code==Rules.DENIED);
    c.addRule("allow","xau.vn"); Thread.sleep(300); t("chuyển sang cho phép", c.rules.check("m.xau.vn").code==Rules.ALLOWED && c.set("deny").isEmpty()); c.removeRule("allow","xau.vn"); Thread.sleep(300); t("bỏ luật", c.rules.check("xau.vn").code==Rules.PASS);
    c.toggleIn("services","tiktok",true); c.rebuild(); Thread.sleep(300); t("chặn TikTok", "TikTok".equals(c.rules.check("api.tiktokv.com").source));
    // ---- danh sách trang web
    s.createContext("/w", e->{ StringBuilder w=new StringBuilder("[Adblock Plus 2.0]\n! ghi chú\n!#if env_chromium\n"); for(int i=0;i<40;i++) w.append("||w"+i+".test^\n"); byte[] b=w.append("!#endif\n").toString().getBytes(); e.sendResponseHeaders(200,b.length); e.getResponseBody().write(b); e.close(); });
    java.lang.reflect.Constructor<?> k=Catalog.Source.class.getDeclaredConstructors()[0]; java.lang.reflect.Method dl=Core.class.getDeclaredMethod("download",Catalog.Source.class,String.class); dl.setAccessible(true);
    Object src=k.newInstance("wt","web","W","",base+"/w",null,true); dl.invoke(c,src,base+"/w"); String saved=new String(java.nio.file.Files.readAllBytes(c.webFile("wt").toPath()),"UTF-8"); t("lưu bộ lọc trang", saved.contains("!#if env_chromium") && !saved.contains("ghi chú") && saved.contains("||w39.test^"));
    try { dl.invoke(c,k.newInstance("wh","web","W","",base+"/html",null,true),base+"/html"); t("từ chối trang html", false); } catch (java.lang.reflect.InvocationTargetException e) { t("từ chối trang html", e.getCause().getMessage().contains("không phải bộ lọc") && !c.webFile("wh").exists()); }
    // ---- DNS riêng tư và đường vòng
    t("có DNS riêng tư thì không bịt đường vòng", !c.bypassOn() && !c.rules.check("dns.google").blocked()); Compat.pd=null; c.rebuild(); Thread.sleep(500); t("bịt đường vòng", c.rules.check("dns.google").code==Rules.BYPASS && c.rules.check("mask.icloud.com").code==Rules.BYPASS); Compat.pd="abc.dns.nextdns.io";
    // ---- mức chặn: dựng sẵn tệp giả để không cần mạng
    for(String id:"abpvn adguard hagezi ultimate popup oppo phish".split(" ")) try(OutputStream w=new FileOutputStream(new File(d,"lists/"+id+".bin"))){ FilterList.parse(new ByteArrayInputStream((id+".lv.test\n").getBytes())).write(w); } new File(d,"lists/webannoy.txt").createNewFile();
    c.setLevel("max"); Thread.sleep(900); t("mức tối đa", c.level().equals("max") && c.rules.check("ultimate.lv.test").blocked() && !c.rules.check("hagezi.lv.test").blocked()); c.setLevel("balanced"); Thread.sleep(900); t("mức cân bằng", c.level().equals("balanced") && !c.rules.check("ultimate.lv.test").blocked() && c.rules.check("adguard.lv.test").blocked());
    c.setLevel("strong"); Thread.sleep(900); t("mức mạnh", c.level().equals("strong") && c.rules.check("hagezi.lv.test").blocked()); c.prefs.edit().putBoolean("list_popup",false).apply(); t("tự chọn", c.level().equals("custom")); t("t.co không bị chặn", !c.rules.check("t.co").blocked()); JSONArray sc=c.score(); int all=0,hit=0; for(int i=0;i<sc.length();i++){ all+=sc.getJSONObject(i).getInt("all"); hit+=sc.getJSONObject(i).getInt("hit"); } t("chấm điểm "+hit+"/"+all, sc.length()==5 && all==97 && hit>80);
    // ---- nâng cấp từ 1.0: tệp định dạng cũ phải được bỏ và tải lại
    try(DataOutputStream w=new DataOutputStream(new FileOutputStream(new File(d,"lists/adguard.bin")))){ w.writeInt(0x4C414E31); w.writeInt(0); w.writeInt(0); } c.setList("adguard",false); Thread.sleep(400); c.prefs.edit().putBoolean("list_adguard",true).apply(); c.rebuild(); Thread.sleep(500); t("bỏ tệp định dạng cũ", !new File(d,"lists/adguard.bin").exists() && c.rules.check("doubleclick.net").blocked());
    // ---- 2.1
    t("bắt trang giả", c.rules.check("vietc0mbank-login.com").code==Rules.LOOKALIKE && c.rules.check("vietcombank.com.vn").code==Rules.PASS); LangVpnService.current=new LangVpnService(); c.onQuery("vietc0mbank-login.com",1,c.rules.check("vietc0mbank-login.com"),null,0,false); t("báo trang giả", "vietc0mbank-login.com=Vietcombank".equals(LangVpnService.warned)); LangVpnService.current=null;
    c.prefs.edit().putBoolean("lookalike",false).apply(); c.rebuild(); Thread.sleep(500); t("tắt được phát hiện trang giả", !c.rules.check("vietc0mbank-login.com").blocked()); c.prefs.edit().putBoolean("lookalike",true).apply(); c.rebuild(); Thread.sleep(400);
    Calendar now=Calendar.getInstance(); int mm=now.get(Calendar.HOUR_OF_DAY)*60+now.get(Calendar.MINUTE); c.toggleIn("timed","netflix",true); c.prefs.edit().putInt("schedFrom",(mm+1435)%1440).putInt("schedTo",(mm+30)%1440).apply(); c.rebuild(); Thread.sleep(500); t("trong giờ thì chặn", c.rules.check("www.netflix.com").code==Rules.SERVICE);
    c.prefs.edit().putInt("schedFrom",(mm+60)%1440).putInt("schedTo",(mm+90)%1440).apply(); java.lang.reflect.Field lm=Core.class.getDeclaredField("lastMinute"); lm.setAccessible(true); lm.set(c,0); c.timeCheck(); Thread.sleep(500); t("hết giờ tự mở lại", !c.rules.check("www.netflix.com").blocked()); c.toggleIn("timed","netflix",false);
    t("chưa đặt PIN thì không khoá", !c.locked()); c.setPin("2468"); t("vừa đặt thì đang mở", c.hasPin() && !c.locked()); c.unlockedUntil=0; t("rời app thì khoá", c.locked()); t("mã sai", c.unlock("0000")!=null && c.locked()); t("mã đúng", c.unlock("2468")==null && !c.locked()); t("không lưu mã dạng chữ", !c.prefs.m.toString().contains("2468"));
    c.unlockedUntil=0; for(int i=0;i<5;i++) c.unlock("111"+i); t("sai 5 lần phải chờ", c.unlock("2468").startsWith("Thử lại sau") && c.locked()); c.prefs.edit().remove("pinWait").apply(); t("chờ xong mở được", c.unlock("2468")==null); c.setPin(null); t("bỏ PIN", !c.hasPin() && !c.locked());
    final String[] own={"! Phiên bản: 2027010101\n!dns-block luatmoi.test\n!dns-allow ultimate.lv.test\n! App: 9 3.0 https://github.com/huuhuy1994/Lang/releases\nx.vn##.qc\n"}; s.createContext("/own", e->{ byte[] b=own[0].getBytes("UTF-8"); e.sendResponseHeaders(200,b.length); e.getResponseBody().write(b); e.close(); });
    long bundled=c.ownRules().version; t("luật đi kèm "+bundled, bundled>2026000000L); int wf=WebFilter.n; t("nhận luật mới", c.takeOwn(base+"/own") && c.ownRules().version==2027010101L && WebFilter.n>wf); Thread.sleep(600); t("luật mới có tác dụng", c.rules.check("a.luatmoi.test").blocked() && "Lặng".equals(c.rules.check("a.luatmoi.test").source)); t("báo có app mới", "3.0".equals(c.state().optString("newApp")));
    own[0]="! Phiên bản: 5\n!dns-block cu.test\n"; c.takeOwn(base+"/own"); t("không nhận luật cũ hơn", c.ownRules().version==2027010101L); own[0]="<html>lỗi</html>"; boolean threw=false; try { c.takeOwn(base+"/own"); } catch(IOException e) { threw=true; } t("từ chối tệp lạ", threw && c.ownRules().version==2027010101L); t("chưa có tệp thì bỏ qua", c.takeOwn(base+"/khongco"));
    c.stats.reset(); c.setLevel("max"); Thread.sleep(900); for(String q:new String[]{"phish.lv.test","ok.vn"}) c.onQuery(q,1,c.rules.check(q),null,0,false); JSONArray fx=c.stats.recent(c,180000); t("sửa nhanh", fx.length()==1 && fx.getJSONObject(0).getString("d").equals("phish.lv.test") && fx.getJSONObject(0).getJSONArray("by").length()==1); c.stats.reset(); c.setLevel("strong"); Thread.sleep(700);
    t("gương AdGuard", "https://filters.adtidy.org/extension/ublock/filters/2_optimized.txt".equals(Core.mirror("https://raw.githubusercontent.com/AdguardTeam/FiltersRegistry/master/platforms/extension/ublock/filters/2_optimized.txt")));
    t("gương tải", "https://cdn.jsdelivr.net/gh/bigdargon/hostsVN@master/extensions/threat/hosts".equals(Core.mirror("https://raw.githubusercontent.com/bigdargon/hostsVN/master/extensions/threat/hosts")) && Core.mirror("https://a.b/c")==null);
    Rules.Verdict v=c.rules.check("api.tiktokv.com"), p=c.rules.check("ok.vn");
    for(int i=0;i<3;i++) c.onQuery("api.tiktokv.com",new int[]{1,28,65}[i],v,"com.x",0,false); c.onQuery("ok.vn",1,p,null,31,false); c.onQuery("ok.vn",1,p,"gone",0,true);
    JSONArray l=c.stats.log(c); t("gộp nhật ký", l.length()==3 && l.getJSONObject(2).getInt("k")==3 && l.getJSONObject(2).getString("q").equals("A AAAA HTTPS") && l.getJSONObject(2).getString("al").equals("Nhãn com.x") && l.getJSONObject(0).getInt("f")==1);
    JSONObject st=c.state(); t("trạng thái", st.getInt("blocked")==3 && st.getInt("total")==5 && st.getJSONArray("week").length()==7 && st.getJSONArray("week").getJSONObject(6).getInt("t")==5 && st.getJSONArray("top").getJSONObject(0).getInt("n")==3 && st.has("pdns"));
    for (String kk:"level webTotal on starting paused rules updating dns total blocked ht hb top week allTotal allBlocked since logv".split(" ")) t("khoá "+kk, st.has(kk));
    c.stats.save(true); Stats s2=new Stats(d); JSONObject o=new JSONObject(); s2.fill(o); t("lưu và đọc lại", o.getInt("blocked")==3 && o.getLong("allTotal")==5);
    String raw=new String(java.nio.file.Files.readAllBytes(new File(d,"stats.json").toPath()),"UTF-8"); String day=new JSONObject(raw).getString("day");
    try(Writer w=new FileWriter(new File(d,"stats.json"))){w.write(raw.replace("\"day\":\""+day+"\"","\"day\":\"2026-12-30\""));} o=new JSONObject(); new Stats(d).fill(o); t("sang ngày mới", o.getInt("blocked")==0 && o.getLong("allTotal")==5);
    try(Writer w=new FileWriter(new File(d,"stats.json"))){w.write("{hỏng");} o=new JSONObject(); new Stats(d).fill(o); t("tệp hỏng không làm sập", o.getInt("total")==0);
    for(int i=0;i<5000;i++) c.onQuery("d"+i+".tiktok.com",1,v,null,0,false); t("giới hạn bộ nhớ", c.stats.log(c).length()==400);
    System.out.println("Đạt "+ok+", hỏng "+bad); System.exit(bad);
  }
}
