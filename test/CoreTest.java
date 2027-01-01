import com.huuhuy.lang.core.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;
import java.security.KeyStore;

public class CoreTest {
    static int pass, fail;
    static void ok(String n, boolean c) { if (c) pass++; else { fail++; System.out.println("  HỎNG: " + n); } }

    static byte[] ipQuery(byte[] dns, int sport, int dport, boolean tcp) {
        int l4 = tcp ? 20 : 8;
        byte[] b = new byte[20 + l4 + (tcp ? 0 : dns.length)];
        b[0] = 0x45; b[2] = (byte)(b.length>>8); b[3] = (byte)b.length; b[8] = 64; b[9] = (byte)(tcp?6:17);
        byte[] s = {10,111,(byte)222,1}, d = {10,111,(byte)222,2};
        System.arraycopy(s,0,b,12,4); System.arraycopy(d,0,b,16,4);
        b[20]=(byte)(sport>>8); b[21]=(byte)sport; b[22]=(byte)(dport>>8); b[23]=(byte)dport;
        if (tcp) { b[27]=7; b[32]=0x50; b[33]=2; }
        else { int l=8+dns.length; b[24]=(byte)(l>>8); b[25]=(byte)l; System.arraycopy(dns,0,b,28,dns.length); }
        return b;
    }
    static int sum(byte[] b, int from, int to, long s) { for (int i=from;i<to;i+=2) s += ((b[i]&255)<<8) | (i+1<to ? b[i+1]&255 : 0); while (s>>16!=0) s=(s&0xffff)+(s>>16); return (int)s; }
    static boolean goodChecksums(byte[] r) {
        long ps = 0; for (int i=12;i<20;i+=2) ps += ((b(r,i))<<8)|b(r,i+1); ps += b(r,9) + r.length-20;
        return sum(r,0,20,0)==0xffff && sum(r,20,r.length,ps)==0xffff;
    }
    static int b(byte[] r,int i){return r[i]&255;}
    static byte[] v6(int proto, byte[] l4) { byte[] r=new byte[40+l4.length]; r[0]=0x60; r[4]=(byte)(l4.length>>8); r[5]=(byte)l4.length; r[6]=(byte)proto; r[7]=64; r[8]=(byte)0xfd; r[23]=1; r[24]=0x20; r[39]=9; System.arraycopy(l4,0,r,40,l4.length); return r; }
    static byte[] udp(byte[] d,int s,int t) { byte[] r=new byte[8+d.length]; r[0]=(byte)(s>>8); r[1]=(byte)s; r[2]=(byte)(t>>8); r[3]=(byte)t; r[4]=(byte)(r.length>>8); r[5]=(byte)r.length; System.arraycopy(d,0,r,8,d.length); return r; }
    static byte[] tcp(int s,int t,long seq,long ack,int fl,byte[] d) { byte[] r=new byte[20+d.length]; r[0]=(byte)(s>>8); r[1]=(byte)s; r[2]=(byte)(t>>8); r[3]=(byte)t; for(int i=0;i<4;i++){ r[4+i]=(byte)(seq>>(24-8*i)); r[8+i]=(byte)(ack>>(24-8*i)); } r[12]=0x50; r[13]=(byte)fl; System.arraycopy(d,0,r,20,d.length); return r; }
    static boolean good6(byte[] r) { if (r==null || r[0]!=0x60 || ((b(r,4)<<8)|b(r,5))!=r.length-40) return false; long s=b(r,6)+r.length-40; for(int i=8;i<40;i+=2) s+=(b(r,i)<<8)|b(r,i+1); return sum(r,40,r.length,s)==0xffff; }
    static byte[] body(byte[] ip) { return Arrays.copyOfRange(ip, 28, ip.length); }

    /** Máy chủ giả: trả 93.184.216.34; tên "alias.*" trả CNAME tới ads.tracker.test. */
    static byte[] serve(byte[] q) {
        Dns.Question qu = Dns.parseQuery(q);
        try {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            o.write(q, 0, 2); o.write(0x81); o.write(0x80); o.write(new byte[]{0,1});
            boolean alias = qu.name.startsWith("alias.");
            o.write(new byte[]{0,(byte)(alias?2:1),0,0,0,0});
            o.write(q, 12, qu.end-12);
            if (alias) {
                byte[] t = Dns.query(0, "ads.tracker.test", 1); int tl = t.length-12-4;
                o.write(new byte[]{(byte)0xc0,12,0,5,0,1,0,0,1,0,0,(byte)tl}); int at=o.size(); o.write(t,12,tl);
                o.write(new byte[]{(byte)(0xc0|at>>8),(byte)at,0,1,0,1,0,0,1,0,0,4,1,2,3,4});
            } else if (qu.type == 1) o.write(new byte[]{(byte)0xc0,12,0,1,0,1,0,0,1,0x2c,0,4,93,(byte)184,(byte)216,34});
            else { byte[] r=o.toByteArray(); r[7]=0; return r; }
            return o.toByteArray();
        } catch (IOException e) { throw new RuntimeException(e); }
    }

    static SSLContext ctx() throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12"); ks.load(new FileInputStream("/tmp/t.p12"), "123456".toCharArray());
        KeyManagerFactory k = KeyManagerFactory.getInstance("SunX509"); k.init(ks, "123456".toCharArray());
        TrustManagerFactory t = TrustManagerFactory.getInstance("PKIX"); t.init(ks);
        SSLContext c = SSLContext.getInstance("TLS"); c.init(k.getKeyManagers(), t.getTrustManagers(), null); return c;
    }
    static volatile int dotConns;
    static ServerSocket dotServer(SSLContext c, final int closeAfter) throws Exception {
        final ServerSocket ss = c.getServerSocketFactory().createServerSocket(0);
        Thread t = new Thread(() -> { while (true) try { final Socket s = ss.accept(); dotConns++; Thread w = new Thread(() -> {
            try { DataInputStream in = new DataInputStream(s.getInputStream()); OutputStream out = s.getOutputStream(); int n=0;
                while (true) { byte[] q = new byte[in.readUnsignedShort()]; in.readFully(q); final byte[] a = serve(q); final int dl=(int)(Math.random()*20);
                    new Thread(() -> { try { Thread.sleep(dl); byte[] f=new byte[a.length+2]; f[0]=(byte)(a.length>>8); f[1]=(byte)a.length; System.arraycopy(a,0,f,2,a.length); synchronized(out){out.write(f);out.flush();} } catch(Exception e){} }).start();
                    if (++n == closeAfter) { Thread.sleep(60); s.close(); return; } } } catch (Exception e) {} }); w.setDaemon(true); w.start(); } catch (Exception e) { return; } });
        t.setDaemon(true); t.start(); return ss;
    }

    public static void main(String[] a) throws Exception {
        // ---- phân tích danh sách
        String txt = "# c\n0.0.0.0 ads.example.com\n127.0.0.1 localhost\n127.0.0.1\ttrack.vn # ghi chú\n||pop.net^\n||cond.net^$denyallow=ok.cond.net|x.com\n||pre.\n/^zz\\.banner[0-9]+\\./\n/^139\\.45\\.197\\.2(4[0-9]|5[0-4])/\n||gone.net^\n||gone.net^$badfilter\n||rw.net^$dnsrewrite=ad-block.dns.adguard.com\n||part.net^$dnstype=AAAA\n||all.org^$important\n@@||good.pop.net^\n*.wild.io\nplain.xyz\n1.2.3.4\n/regex/\n||ad*.star.com^\n0.0.0.0 0.0.0.0\n";
        FilterList l = FilterList.parse(new ByteArrayInputStream(txt.getBytes("UTF-8")));
        for (String s : new String[]{"ads.example.com","x.ads.example.com","track.vn","pop.net","a.b.pop.net","all.org","wild.io","q.wild.io","plain.xyz"}) ok("chặn "+s, l.block.matches(s));
        for (String s : new String[]{"example.com","notads.example.com","xtrack.vn","y.x.com","star.com","localhost","com","net"}) ok("không chặn "+s, !l.block.matches(s));
        for (String z : new String[]{"cond.net","b.cond.net","ads7.star.com","q.adsx.star.com","zz.banner12.vn","pre.anything.io","rw.net"}) ok("nâng cao chặn "+z, l.blocks(z));
        for (String z : new String[]{"x.com.cond.net.vn","ok.cond.net","star.com","bads.star.com","banner.vn","apre.x.io","gone.net","part.net"}) ok("nâng cao không chặn "+z, !l.blocks(z));
        ok("chặn theo IP", l.blocksAddress("139.45.197.243") && !l.blocksAddress("139.45.197.23"));
        ok("ngoại lệ", l.allow.matches("good.pop.net") && !l.allow.matches("pop.net"));
        ByteArrayOutputStream bo = new ByteArrayOutputStream(); l.write(bo);
        FilterList l2 = FilterList.read(new ByteArrayInputStream(bo.toByteArray()));
        ok("ghi/đọc", l2.block.size()==l.block.size() && l2.block.matches("a.pop.net") && l2.allow.size()==1 && l2.blocks("ads7.star.com") && l2.blocksAddress("139.45.197.243"));

        // ---- luật ưu tiên
        List<Rules.Named> ls = new ArrayList<>(); ls.add(new Rules.Named("T", l));
        List<Rules.Named> sv = new ArrayList<>(); sv.add(new Rules.Named("TikTok", new FilterList(DomainSet.of(Arrays.asList("tiktok.com")), DomainSet.EMPTY)));
        Rules r = new Rules(DomainSet.of(Arrays.asList("ads.example.com","ok.bad.com")), DomainSet.of(Arrays.asList("bad.com","x.ok.bad.com")), ls, sv, true, true, true, Bypass.HOSTS);
        ok("cho phép thắng danh sách", r.check("ads.example.com").code==Rules.ALLOWED);
        ok("chặn tay", r.check("www.bad.com").code==Rules.DENIED);
        ok("cho phép cụ thể hơn", r.check("a.ok.bad.com").code==Rules.ALLOWED);
        ok("chặn cụ thể hơn", r.check("x.ok.bad.com").code==Rules.DENIED);
        ok("dịch vụ", r.check("v.tiktok.com").code==Rules.SERVICE);
        ok("ngoại lệ trong danh sách", r.check("good.pop.net").code==Rules.PASS);
        ok("safesearch", "forcesafesearch.google.com".equals(r.check("www.google.com.vn").target) && "forcesafesearch.google.com".equals(r.check("google.com").target) && r.check("mail.google.com").target==null && r.check("google.dev").target==null);
        ok("đường vòng DNS", r.check("chrome.cloudflare-dns.com").code==Rules.BYPASS && r.check("cloudflare.com").code==Rules.PASS); ok("youtube", "restrict.youtube.com".equals(r.check("www.youtube.com").target));

        ok("đổi DNS khi chậm", Upstream.better(400, new long[]{-1, 30, 60, 90}) == 1 && Upstream.better(-1, new long[]{-1, -1, 500, 90}) == 3
            && Upstream.better(120, new long[]{-1, 10, 10, 10}) == -1 && Upstream.better(200, new long[]{-1, 150, 190, -1}) == -1 && Upstream.better(-1, new long[]{-1, -1, -1, -1}) == -1);
        ok("mã NextDNS", "a1b2c4".equals(Upstream.nextDnsId("https://my.nextdns.io/a1b2c4/setup")) && "abc123".equals(Upstream.nextDnsId("ABC123")) && "a1b2c3".equals(Upstream.nextDnsId("a1b2c3.dns.nextdns.io")) && "a1b2c3".equals(Upstream.nextDnsId("https://dns.nextdns.io/a1b2c3")) && Upstream.nextDnsId("nextdns.io")==null && Upstream.nextDnsId("1234567")==null);
        ok("chuẩn hoá", "a.b.com".equals(DomainHash.normalize(" https://A.b.com:443/x?y ")) && DomainHash.normalize("1.2.3.4")==null && DomainHash.normalize("abc")==null && DomainHash.normalize("có dấu.vn")==null);

        // ---- đường ống với máy chủ DoT thật (cục bộ)
        SSLContext c = ctx(); HostnameVerifier any = (h,s)->true;
        ServerSocket ds = dotServer(c, 1000000);
        Upstream up = new Upstream(new DotTransport("localhost", ds.getLocalPort(), c.getSocketFactory(), any));
        final BlockingQueue<byte[]> out = new LinkedBlockingQueue<>(); final List<String> log = Collections.synchronizedList(new ArrayList<>());
        Pipeline p = new Pipeline(out::add, (n,t,v,ap,ms,f)->log.add(n+"/"+t+"/"+v.code+"/"+v.source+"/"+f), null);
        p.setRules(r); p.setUpstream(up);
        byte[] q = Dns.query(0x1234, "pop.net", 1); byte[] pk = ipQuery(q, 5555, 53, false);
        p.handle(pk, pk.length); byte[] rep = out.poll(1, TimeUnit.SECONDS);
        Dns.Response pr = Dns.parseResponse(body(rep), 1);
        ok("chặn -> 0.0.0.0", pr.addresses.size()==1 && Arrays.equals(pr.addresses.get(0), new byte[4]) && body(rep)[0]==0x12 && goodChecksums(rep) && b(rep,15)==2 && b(rep,19)==1 && ((b(rep,22)<<8)|b(rep,23))==5555);
        q = Dns.query(7, "pop.net", 65); pk = ipQuery(q, 5555, 53, false); p.handle(pk, pk.length); pr = Dns.parseResponse(body(out.poll(1, TimeUnit.SECONDS)), 65);
        ok("chặn HTTPS -> rỗng", pr.rcode==0 && pr.addresses.isEmpty());
        q = Dns.query(8, "VnExpress.net", 1); pk = ipQuery(q, 5556, 53, false); p.handle(pk, pk.length); rep = out.poll(3, TimeUnit.SECONDS); pr = Dns.parseResponse(body(rep), 1);
        ok("cho qua", pr.addresses.size()==1 && b(pr.addresses.get(0),0)==93 && body(rep)[1]==8 && goodChecksums(rep));
        q = Dns.query(9, "vnexpress.NET", 1); pk = ipQuery(q, 5557, 53, false); p.handle(pk, pk.length); rep = out.poll(3, TimeUnit.SECONDS);
        ok("bộ nhớ đệm giữ hoa/thường", body(rep)[1]==9 && new String(body(rep), 12, 15, "ISO-8859-1").contains("NET"));
        q = Dns.query(10, "alias.shop.vn", 1); pk = ipQuery(q, 5558, 53, false);
        p.setRules(new Rules(DomainSet.EMPTY, DomainSet.of(Arrays.asList("tracker.test")), ls, sv, false,false,true,null));
        p.handle(pk, pk.length); pr = Dns.parseResponse(body(out.poll(3, TimeUnit.SECONDS)), 1);
        ok("chặn CNAME nguỵ trang", Arrays.equals(pr.addresses.get(0), new byte[4])); Thread.sleep(50);
        ok("nhật ký CNAME", log.toString().contains("alias.shop.vn/1/5/ads.tracker.test/false"));
        p.setPausedUntil(System.currentTimeMillis()+60000); q=Dns.query(11,"pop.net",1); pk=ipQuery(q,1,53,false); p.handle(pk,pk.length); pr=Dns.parseResponse(body(out.poll(3,TimeUnit.SECONDS)),1);
        ok("tạm dừng thì cho qua", b(pr.addresses.get(0),0)==93); p.setPausedUntil(0);
        p.handle(pk,pk.length); pr=Dns.parseResponse(body(out.poll(3,TimeUnit.SECONDS)),1); ok("hết tạm dừng chặn lại", pr.addresses.get(0)[0]==0);
        p.setRules(r); q=Dns.query(12,"www.google.com",1); pk=ipQuery(q,1,53,false); p.handle(pk,pk.length); rep=out.poll(3,TimeUnit.SECONDS);
        ok("safesearch trả tên gốc", Dns.parseResponse(body(rep),1).addresses.size()==1 && new String(body(rep),"ISO-8859-1").contains("www"));
        q=Dns.query(12,"use-application-dns.net",1); pk=ipQuery(q,1,53,false); p.handle(pk,pk.length); ok("canary Firefox", (body(out.poll(1,TimeUnit.SECONDS))[3]&15)==3);
        pk = ipQuery(null, 4000, 853, true); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("TCP bị từ chối", rep.length==40 && rep[33]==20 && goodChecksums(rep) && b(rep,31)==8);
        // ---- IPv6 bằng gói dựng sẵn
        p.setRules(r); byte[] dq=Dns.query(21,"pop.net",28); pk=v6(17, udp(dq,7777,53)); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS);
        ok("IPv6 chặn", good6(rep) && b(rep,6)==17 && ((b(rep,42)<<8)|b(rep,43))==7777 && b(rep,23)==9 && b(rep,39)==1 && Dns.parseResponse(Arrays.copyOfRange(rep,48,rep.length),28).addresses.get(0).length==16);
        pk=v6(6, tcp(7778,443,100,0,2,new byte[0])); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 TCP từ chối", good6(rep) && rep[53]==20 && b(rep,51)==101);
        pk=v6(6, tcp(7779,53,100,0,2,new byte[0])); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 TCP 53 bắt tay", good6(rep) && rep[53]==18 && b(rep,51)==101);
        long sq=((long)b(rep,44)<<24|b(rep,45)<<16|b(rep,46)<<8|b(rep,47))+1; byte[] fr=new byte[dq.length+2]; fr[1]=(byte)dq.length; System.arraycopy(dq,0,fr,2,dq.length);
        pk=v6(6, tcp(7779,53,101,sq,24,fr)); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 TCP xác nhận", good6(rep) && rep[53]==16); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 TCP trả lời", good6(rep) && rep[53]==24 && rep.length>90);
        pk=v6(17, udp(new byte[50],7780,443)); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 QUIC từ chối", good6(rep) && rep[40]==1 && rep[41]==4);
        byte[] pg=new byte[40]; pg[0]=(byte)128; pg[5]=9; pk=v6(58,pg); p.handle(pk,pk.length); rep=out.poll(1,TimeUnit.SECONDS); ok("IPv6 ping", good6(rep) && b(rep,40)==129 && rep[45]==9);
        // gói rác
        Random rnd = new Random(1); for (int i=0;i<200000;i++){ byte[] g=new byte[rnd.nextInt(90)]; rnd.nextBytes(g); if(g.length>9&&rnd.nextBoolean()){g[0]=0x45;g[2]=0;g[3]=(byte)g.length;g[6]=g[7]=0;g[9]=(byte)(rnd.nextInt(4)==0?1:rnd.nextBoolean()?17:6);} if(g.length>24){g[22]=0;g[23]=54;} p.handle(g,g.length); if(g.length>50){g[0]=0x60;g[4]=0;g[5]=(byte)(g.length-40);g[6]=(byte)(rnd.nextInt(3)==0?58:rnd.nextBoolean()?17:6); p.handle(g,g.length);} } Thread.sleep(200); out.clear();
        byte[] base = serve(Dns.query(1,"alias.a.vn",1)); for (int i=0;i<200000;i++){ byte[] g=base.clone(); for(int k=0;k<4;k++) g[rnd.nextInt(g.length)]=(byte)rnd.nextInt(); Dns.parseResponse(g,1); g=Dns.query(1,"alias.a.vn",1); g[rnd.nextInt(g.length)]=(byte)rnd.nextInt(); Dns.parseQuery(g);} ok("chịu được gói hỏng", true);

        // ---- song song + máy chủ hay đóng kết nối
        ServerSocket flaky = dotServer(c, 7); dotConns=0;
        final Upstream u2 = new Upstream(new DotTransport("localhost", flaky.getLocalPort(), c.getSocketFactory(), any));
        final int[] good = {0}; int bad=0; for (int i=0;i<60;i++) { try { byte[] x=u2.query(Dns.query(i,"s"+i+".vn",1)); if (x[1]==(byte)i && Dns.parseQuery(Dns.query(i,"s"+i+".vn",1)).name.equals("s"+i+".vn")) good[0]++; } catch (IOException e) { bad++; } if (i%7==6) Thread.sleep(90); }
        ok("tự nối lại khi máy chủ đóng ("+good[0]+"/60, "+dotConns+" kết nối)", good[0]>=59);
        ExecutorService ex = Executors.newFixedThreadPool(40); final ConcurrentLinkedQueue<String> err = new ConcurrentLinkedQueue<>(); dotConns=0;
        for (int i=0;i<2000;i++){ final int k=i; ex.submit(()->{ try { String n="h"+k+".vn"; byte[] x=up.query(Dns.query(k&0xffff,n,1)); x[2]&=0x7f; if(!Dns.parseQuery(x).name.equals(n)||(((x[0]&255)<<8)|(x[1]&255))!=(k&0xffff)) err.add("sai "+n);} catch(Exception e){err.add(""+e);} }); }
        ex.shutdown(); ex.awaitTermination(30,TimeUnit.SECONDS); ok("2000 truy vấn song song, "+dotConns+" kết nối mới "+(err.isEmpty()?"":err.peek()), err.isEmpty() && dotConns<=1);

        // ---- DoT hỏng thì chuyển DoH
        com.sun.net.httpserver.HttpServer hs = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        hs.createContext("/dns-query", x -> { byte[] rq = x.getRequestBody().readAllBytes(); byte[] an = serve(rq); x.getResponseHeaders().add("Content-Type","application/dns-message"); x.sendResponseHeaders(200, an.length); x.getResponseBody().write(an); x.close(); }); hs.start();
        ServerSocket dead = new ServerSocket(0); int dp = dead.getLocalPort(); dead.close();
        Upstream u3 = new Upstream(new DotTransport("localhost", dp, c.getSocketFactory(), any), new DohTransport("http://127.0.0.1:"+hs.getAddress().getPort()+"/dns-query"));
        byte[] x = u3.query(Dns.query(0x4321,"a.vn",1)); ok("dự phòng HTTPS", x[0]==0x43 && x[1]==0x21 && "DNS qua HTTPS".equals(u3.label()));
        ok("đo tốc độ", u3.measure()>=1);
        Upstream u4 = new Upstream(new DotTransport("localhost", dp, c.getSocketFactory(), any)); long t0=System.currentTimeMillis(); try { u4.query(q); ok("phải lỗi", false);} catch(IOException e){ ok("báo lỗi", u4.error()!=null && System.currentTimeMillis()-t0<1000);} 
        SSLSocketFactory strict = (SSLSocketFactory) SSLSocketFactory.getDefault(); try { new Upstream(new DotTransport("localhost", ds.getLocalPort(), strict, any)).query(q); ok("phải từ chối chứng chỉ lạ", false);} catch(IOException e){ ok("từ chối chứng chỉ lạ", true);} 
        p.setUpstream(u4); q=Dns.query(3,"off.vn",1); pk=ipQuery(q,1,53,false); p.handle(pk,pk.length); ok("mất mạng -> SERVFAIL", (body(out.poll(3,TimeUnit.SECONDS))[3]&15)==2);
        p.shutdown();

        // ---- danh sách thật
        String[] must = {"google.com","www.google.com","facebook.com","zalo.me","chat.zalo.me","zing.vn","zingmp3.vn","vnexpress.net","tuoitre.vn","dantri.com.vn","kenh14.vn","24h.com.vn","shopee.vn","lazada.vn","tiki.vn","momo.vn","vietcombank.com.vn","techcombank.com.vn","bidv.com.vn","mbbank.com.vn","vnpay.vn","dichvucong.gov.vn","vneid.gov.vn","youtube.com","i.ytimg.com","github.com","play.google.com","android.clients.google.com","connectivitycheck.gstatic.com","grab.com","tiktok.com","instagram.com","netflix.com","fpt.vn","viettel.vn","coccoc.com","claude.ai","openai.com","outlook.com","icloud.com","whatsapp.com","telegram.org","oppo.com","heytapmobi.com","heytap.com","thegioididong.com"};
        for (String f : new String[]{"/tmp/lists/hostsVN/hosts","/tmp/lists/hosts/hosts","/tmp/lists/hostsVN/extensions/threat/hosts"}) {
            t0=System.nanoTime(); FilterList L = FilterList.parse(new FileInputStream(f)); long ms=(System.nanoTime()-t0)/1000000;
            StringBuilder w=new StringBuilder(); for (String m : must) if (L.blocks(m)&&!L.allows(m)) w.append(m).append(' ');
            System.out.println(f.replace("/tmp/lists/","")+": "+L.block.size()+" miền, "+ms+" ms"+(w.length()>0?"  CHẶN NHẦM: "+w:""));
            ok("không chặn nhầm trang phổ biến trong "+f, w.length()==0);
            if (f.endsWith("VN/hosts")) for (String m : new String[]{"doubleclick.net","googleads.g.doubleclick.net","adservice.google.com","pagead2.googlesyndication.com","admicro.vn","media1.admicro.vn","eclick.vn"}) System.out.println("   "+m+" -> "+(L.block.matches(m)?"chặn":"cho qua"));
        }
        System.out.println("Đạt " + pass + ", hỏng " + fail); System.exit(fail==0?0:1);
    }
}
