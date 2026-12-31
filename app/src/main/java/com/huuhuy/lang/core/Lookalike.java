package com.huuhuy.lang.core;

import java.net.IDN;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Nhận ra tên miền giả ngân hàng, ví điện tử và cơ quan nhà nước Việt Nam chỉ từ cách đặt tên,
 * không cần chờ danh sách lừa đảo cập nhật.
 */
public final class Lookalike {
    /** Tên dài, đủ riêng để chỉ cần chứa trong tên miền lạ là đáng ngờ. */
    private static final String[][] LONG = {
            {"vietcombank", "Vietcombank"}, {"vietinbank", "VietinBank"}, {"techcombank", "Techcombank"},
            {"sacombank", "Sacombank"}, {"agribank", "Agribank"}, {"pvcombank", "PVcomBank"}, {"kienlongbank", "Kienlongbank"},
            {"vcbdigibank", "Vietcombank"}, {"bidvsmartbanking", "BIDV"}, {"zalopay", "ZaloPay"},
            {"shopee", "Shopee"}, {"lazada", "Lazada"}, {"dienmayxanh", "Điện máy XANH"}};
    /** Tên ngắn: chỉ tính khi phần còn lại của tên miền toàn là từ mồi hoặc chữ số. */
    private static final String[][] SHORT = {
            {"vpbank", "VPBank"}, {"vpb", "VPBank"}, {"tpbank", "TPBank"}, {"tpb", "TPBank"}, {"mbbank", "MB Bank"}, {"mb", "MB Bank"},
            {"hdbank", "HDBank"}, {"abbank", "ABBANK"}, {"bidv", "BIDV"}, {"vcb", "Vietcombank"}, {"acb", "ACB"}, {"acbbank", "ACB"},
            {"vib", "VIB"}, {"vibbank", "VIB"}, {"shb", "SHB"}, {"shbbank", "SHB"}, {"msbbank", "MSB"}, {"ocbbank", "OCB"}, {"seabank", "SeABank"},
            {"lpbank", "LPBank"}, {"eximbank", "Eximbank"}, {"namabank", "Nam A Bank"}, {"vietbank", "Vietbank"}, {"tcb", "Techcombank"},
            {"momo", "MoMo"}, {"vnpay", "VNPAY"}, {"viettelpay", "Viettel Money"}, {"viettelmoney", "Viettel Money"}, {"napas", "NAPAS"},
            {"evn", "EVN"}, {"tiki", "Tiki"},
            {"thegioididong", "Thế Giới Di Động"}, {"vnpost", "VNPost"}, {"viettelpost", "Viettel Post"}, {"ghtk", "GHTK"}};
    private static final String[] GOV = {"vneid", "vssid", "dichvucong", "bocongan", "tongcucthue", "thuedientu", "etaxmobile",
            "baohiemxahoi", "dinhdanhdientu", "chinhphuvn", "cancuoccongdan"};
    /** Từ mồi hay ghép với tên thương hiệu. Từ dài đứng trước để tách đúng. */
    private static final String[] BAIT = ("khachhangthanthiet chamsockhachhang khachhang nganhangso nganhang internetbanking smartbanking mobilebanking ebanking "
            + "banking tructuyen giaodich xacthuc xacminh xacnhan kichhoat nanghanmuc nanghan hanmuc hoantien nhantien nhanthuong nhanqua quatang trianthe "
            + "trian uudai khuyenmai tangqua trungthuong giaithuong suatang tuyendung tuyenctv congtacvien vieclam kiemtien chanle taixiu dangnhap dangky dangki "
            + "capnhat baomat thongbao thanhtoan hotro tuvan dichvu canhan doanhnghiep tindung thetindung vaytien vayvon vaynhanh giaingan "
            + "duyetvay phathanh mothe huythe rutien ruttien naptien napthe chuyentien vidientu online login signin verify secure support "
            + "update service account otp digital digi credit card cskh hotline center home portal app apk web vip plus pro new sale mall event gift "
            + "minigame giaitri lixi vietnam viet vn vay vi the thu mo ca nhan kh dv ctv qt tk ez ai le nap rut qua so su kien com net info the247").split(" ");
    private static final Set<String> REAL = new HashSet<String>(Arrays.asList(("techcombank.com vietcombank.com sacombank.com kienlongbank.com "
            + "eximbank.com seabank.com lazada.com lazada.sg lazada.com.my lazada.com.ph lazada.co.th lazada.co.id tiki.com momo.com momo.dm "
            + "shopeemobile.com shopeepay.com shopeesz.com shopeefood.com shopee.io shopee.com vibbank.com seabank.ph mb.com mb.io mb.gov.br "
            + "vib.com vib.be tpb.com acb.com acb.org tcb.com vcb.com vcb.org shb.com shb.de shb.org evn.at evn.com evn.bg evn.mk vpb.com mb.ntd.com "
            + "vietcombankmoney.com.au facebook.com sacombank-sbj.com dienmayxanh.com shopeepay.com.br "
            + "shopee.vn shopee.sg shopee.ph shopee.tw shopee.cn shopee.kr shopee.es shopee.pl shopee.fr shopee.in shopee.cl shopee.com.my shopee.com.br "
            + "shopee.com.mx shopee.com.co shopee.com.ar shopee.co.id shopee.co.th shopeepay.vn shopeepay.co.id shopeepay.co.th shopeefood.vn "
            + "shopeefood.co.id shopeekredit.co.id vpbanks.com.vn").split(" ")));
    /** Nơi cho dựng trang miễn phí: phần đứng trước mới là tên do người lập trang đặt. */
    private static final Set<String> HOSTING = new HashSet<String>(Arrays.asList(("weebly.com blogspot.com wixsite.com "
            + "vercel.app netlify.app pages.dev glitch.me zyrosite.com ihappy.info godaddysites.com webflow.io "
            + "myshopify.com wordpress.com ladi.me webcindario.com 000webhostapp.com").split(" ")));
    /** Từ mồi hầu như chỉ gặp ở trang lừa đảo khi đứng cạnh tên ngân hàng, dùng cho cả tên miền .vn. */
    private static final String[] HARD = folded("dangky dangki dangnhap ebanking ibanking mobilebanking internetbanking nhanqua xacthuc xacminh nanghan ruttien tuyenctv".split(" "));
    private static final Set<String> VENDORS = new HashSet<String>(Arrays.asList(("page.link onelink.me app.link go.link appsflyersdk.com "
            + "appsflyer.com adjust.com firebaseio.com firebaseapp.com web.app amazonaws.com cloudfront.net akamaized.net akamai.net edgekey.net "
            + "edgesuite.net azurewebsites.net azurefd.net windows.net googleapis.com aliyuncs.com cdn.cloudflare.net fastly.net zendesk.com "
            + "cloudflare.net azureedge.net trafficmanager.net incapdns.net impervadns.net sucuri.net kxcdn.com b-cdn.net cdn77.org llnwd.net "
            + "footprint.net cachefly.net gcdn.co vercel-dns.com freshdesk.com sharepoint.com service-now.com salesforce.com force.com atlassian.net").split(" ")));

    private static String[][] both() {
        String[][] a = Arrays.copyOf(LONG, LONG.length + SHORT.length);
        System.arraycopy(SHORT, 0, a, LONG.length, SHORT.length);
        return a;
    }

    private static final int CACHE = 1500;
    private static final Map<String, String> SEEN = new LinkedHashMap<String, String>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> e) {
            return size() > CACHE;
        }
    };

    private Lookalike() {}

    /** Trả về tên bị giả mạo, hoặc null nếu tên miền bình thường. */
    public static String check(String host) {
        if (host.length() < 6) return null;
        synchronized (SEEN) {
            String r = SEEN.get(host);
            if (r != null) return r.isEmpty() ? null : r;
        }
        String r = examine(host);
        synchronized (SEEN) {
            SEEN.put(host, r == null ? "" : r);
        }
        return r;
    }

    private static String examine(String host) {
        String[] labels = host.split("\\.");
        // Địa chỉ thật đặt làm phần đầu của một tên miền khác: vietcombank.com.vn.dangnhap.xyz
        if (host.endsWith(".vn") && host.indexOf("xn--") < 0) return inVietnam(host, labels);
        String site = AdEngine.site(host);
        if (REAL.contains(site) || VENDORS.contains(site)) return null;
        if (host.contains(".gov.vn.") || host.contains("-gov-vn") || host.contains("govvn") || host.contains("gov-vn")) return "cơ quan nhà nước";
        int own = labels.length - site.split("\\.").length;
        if (HOSTING.contains(site) && own > 0) own--;
        for (int i = 0; i < labels.length - 1; i++) {
            String raw = labels[i];
            String l = plain(raw);
            // Tên miền con thì chỉ xét khi trùng khít, vì nhiều hãng thật đặt tên mình ở dịch vụ của bên thứ ba.
            for (String g : GOV) if (i >= own ? l.contains(g) : raw.equals(g)) return "cơ quan nhà nước";
            if (i >= own) {
                for (String[] b : LONG) if (l.contains(fold(b[0]))) return b[1];
                for (String[] b : LONG) {
                    if (b[0].length() >= 9 && (close(l, fold(b[0])) || close(strip(l), fold(b[0])))) return b[1];
                }
                for (String[] b : SHORT) if (b[0].length() == 6 && b[0].endsWith("bank") && dressed(raw, l, fold(b[0]))) return b[1];
                boolean foreign = raw.startsWith("xn--");
                String bare = strip(l);
                boolean decorated = !bare.equals(l);
                for (String[] b : SHORT) {
                    String f = fold(b[0]);
                    boolean disguised = l.equals(f) && !raw.equals(b[0]) && (foreign || b[0].length() > 4);
                    if (disguised) return b[1];
                    if (decorated && bare.equals(f) && (b[0].length() > 3 || baits(l, f) > 1 || l.matches(".*(bank|the|vay|khachhang|cskh|canhan|dichvu|digi).*") && b[0].length() == 3)) {
                        return b[1];
                    }
                }
            }
        }
        String staff = service(labels, own);
        if (staff != null) return staff;
        // Tên thật nằm ở phần tên miền con của một trang lạ: vpbank.com.vn.abc.top, acb.vn-banks.xyz
        for (int i = 0; i < own; i++) {
            for (String[] b : both()) {
                if (!labels[i].equals(b[0]) || b[0].length() < 3) continue;
                String next = labels[i + 1];
                if (next.equals("vn") || next.startsWith("vn-") || next.startsWith("com-vn") || (next.equals("com") && labels.length > i + 3 && labels[i + 2].equals("vn"))) return b[1];
            }
        }
        return null;
    }

    /** Tên miền .vn phải đăng ký có giấy tờ nên ít bị giả; chỉ bắt những kiểu đặt tên lộ liễu. */
    private static String inVietnam(String host, String[] labels) {
        String site = AdEngine.site(host);
        int own = labels.length - site.split("\\.").length;
        if (REAL.contains(site)) return null;
        String l = plain(labels[own]);
        for (String[] b : LONG) {
            String f = fold(b[0]);
            if (!l.contains(f) || l.equals(f)) continue;
            for (String h : HARD) if (l.replace(f, "-").contains(h)) return b[1];
        }
        return service(labels, own);
    }

    /** Kiểu "acb.chamsockhachhang-uudai-tructuyen.com": tên ngân hàng đứng trước một tên miền toàn từ mồi. */
    private static String service(String[] labels, int own) {
        if (own < 1) return null;
        String l = plain(labels[own]), rest = l;
        for (String b : BAIT_FOLDED) if (b.length() >= 5) rest = rest.replace(b, "");
        if (l.length() - rest.length() < 12 || rest.length() > l.length() * 2 / 5) return null;
        for (int i = 0; i < own; i++) {
            for (String[] b : SHORT) if (labels[i].equals(b[0])) return b[1];
            for (String[] b : LONG) if (labels[i].equals(b[0])) return b[1];
        }
        return null;
    }

    /** "cskh-the-vpbank", "hotrotieudungtpbank", "mbbankvn": tên ngân hàng gắn thêm phần khác. */
    private static boolean dressed(String raw, String l, String f) {
        int at = l.indexOf(f);
        if (at < 0 || l.length() == f.length()) return false;
        if (at == 0 && l.length() - f.length() <= 2 && !l.endsWith("s")) return true;
        for (String part : raw.split("-")) if (raw.indexOf('-') >= 0 && fold(part).equals(f)) return true;
        String rest = l.substring(0, at) + "-" + l.substring(at + f.length());
        for (String b : BAIT_FOLDED) if (b.length() >= 4 && rest.contains(b)) return true;
        return false;
    }

    private static String[] folded(String[] a) {
        for (int i = 0; i < a.length; i++) a[i] = fold(a[i]);
        return a;
    }

    /** Bỏ dấu, đổi chữ trông giống nhau về một dạng, bỏ gạch nối. */
    private static String plain(String label) {
        String s = label;
        if (s.startsWith("xn--")) {
            try {
                s = IDN.toUnicode(s);
            } catch (RuntimeException e) {
                return label;
            }
        }
        s = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(s.length());
        String from = "\u0430\u0435\u043e\u0440\u0441\u0445\u0443\u0456\u0458\u04bb\u0501\u051b\u0455\u0261\u0131\u03bf\u03b1\u03bd\u03b9\u0111\u0138\u043a\u043c\u0442\u0432\u043d", to = "aeopcxyijhdqsgioavidkkmtbh";
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int k = from.indexOf(c);
            if (k >= 0) c = to.charAt(k);
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') b.append(c);
        }
        return fold(b.toString());
    }

    /** 0 và o, 1 l i, rn và m... được coi là một. Số đứng riêng vẫn giữ để tách ở bước sau. */
    private static String fold(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            boolean inWord = i > 0 && Character.isLetter(s.charAt(i - 1)) && i + 1 < s.length() && Character.isLetter(s.charAt(i + 1));
            if (inWord) {
                switch (c) {
                    case '0': c = 'o'; break;
                    case '1': c = 'i'; break;
                    case '3': c = 'e'; break;
                    case '4': c = 'a'; break;
                    case '5': c = 's'; break;
                    default: break;
                }
            }
            if (c == 'l') c = 'i';
            b.append(c);
        }
        return b.toString().replace("rn", "m").replace("vv", "w");
    }

    private static final String[] BAIT_FOLDED = new String[BAIT.length];

    static {
        for (int i = 0; i < BAIT.length; i++) BAIT_FOLDED[i] = fold(BAIT[i]);
    }

    /** Gọt từ mồi và chữ số ở hai đầu, để lại phần lõi. */
    private static String strip(String s) {
        boolean more = true;
        while (more && s.length() > 2) {
            more = false;
            if (Character.isDigit(s.charAt(0))) {
                s = s.substring(1);
                more = true;
                continue;
            }
            if (Character.isDigit(s.charAt(s.length() - 1))) {
                s = s.substring(0, s.length() - 1);
                more = true;
                continue;
            }
            for (String[] b : SHORT) if (s.equals(fold(b[0]))) return s;
            for (String b : BAIT_FOLDED) {
                if (s.length() - b.length() < 2) continue;
                if (s.startsWith(b)) {
                    s = s.substring(b.length());
                    more = true;
                    break;
                }
                if (s.endsWith(b)) {
                    s = s.substring(0, s.length() - b.length());
                    more = true;
                    break;
                }
            }
        }
        return s;
    }

    private static int baits(String l, String core) {
        return Math.max(0, l.length() - core.length()) / 3;
    }

    /** Sai khác đúng một ký tự: thiếu, thừa, thay hoặc đảo chỗ. */
    static boolean close(String a, String b) {
        int d = a.length() - b.length();
        if (d < -1 || d > 1 || a.equals(b)) return a.equals(b);
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        if (i == 0) return false;
        String x = a.substring(i), y = b.substring(i);
        if (d == 1) return x.substring(1).equals(y);
        if (d == -1) return y.substring(1).equals(x);
        if (x.substring(1).equals(y.substring(1))) return true;
        return x.length() > 1 && x.charAt(0) == y.charAt(1) && x.charAt(1) == y.charAt(0) && x.substring(2).equals(y.substring(2));
    }
}
