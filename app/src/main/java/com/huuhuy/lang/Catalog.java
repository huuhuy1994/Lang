package com.huuhuy.lang;

import com.huuhuy.lang.core.DomainSet;
import com.huuhuy.lang.core.FilterList;
import com.huuhuy.lang.core.Rules;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/** Danh mục bộ lọc và nhóm ứng dụng có sẵn. */
final class Catalog {
    static final class Source {
        final String id, group, name, desc, url, asset;
        final boolean on;

        Source(String id, String group, String name, String desc, String url, String asset, boolean on) {
            this.id = id;
            this.group = group;
            this.name = name;
            this.desc = desc;
            this.url = url;
            this.asset = asset;
            this.on = on;
        }
    }

    private static final String VN = "https://raw.githubusercontent.com/bigdargon/hostsVN/master/";
    private static final String SB = "https://raw.githubusercontent.com/StevenBlack/hosts/master/";
    private static final String AG = "https://adguardteam.github.io/HostlistsRegistry/assets/filter_";

    private static final String UBO = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/";
    private static final String WEB = "https://raw.githubusercontent.com/AdguardTeam/FiltersRegistry/master/platforms/extension/ublock/filters/";

    /** Các danh sách do mức chặn quản lý; danh sách gia đình và danh sách tự thêm không bị đụng tới. */
    static final String MANAGED = "hostsvn abpvn steven adguard hagezi ultimate popup oppo vnthreat phish webannoy";
    static final String[][] LEVELS = {
            {"balanced", "hostsvn abpvn steven adguard vnthreat"},
            {"strong", "hostsvn abpvn steven adguard hagezi popup vnthreat"},
            {"max", "hostsvn abpvn steven adguard ultimate popup oppo vnthreat phish webannoy"},
    };

    static final Source[] SOURCES = {
            new Source("hostsvn", "ads", "hostsVN", "Quảng cáo trên web và ứng dụng Việt Nam", VN + "hosts", "lists/hostsvn.bin", true),
            new Source("abpvn", "ads", "ABPVN", "Bổ sung cho các trang phim, truyện, báo Việt", AG + "16.txt", null, true),
            new Source("steven", "ads", "StevenBlack", "Quảng cáo và theo dõi quốc tế", SB + "hosts", "lists/steven.bin", true),
            new Source("adguard", "ads", "AdGuard DNS", "Quảng cáo trong ứng dụng, cập nhật hằng ngày", AG + "1.txt", null, true),
            new Source("hagezi", "ads", "HaGeZi Pro", "Quảng cáo và theo dõi, bao phủ rộng", AG + "48.txt", null, true),
            new Source("ultimate", "ads", "HaGeZi Ultimate", "Chặn gắt nhất, đôi khi phải cho phép lại vài trang", AG + "49.txt", null, false),
            new Source("popup", "ads", "Cửa sổ bật lên", "Trang tự mở thêm tab quảng cáo", AG + "59.txt", null, true),
            new Source("oppo", "ads", "Theo dõi của OPPO và realme", "Thống kê hệ thống ColorOS, realme UI", AG + "66.txt", null, false),
            new Source("vnthreat", "safe", "Lừa đảo tại Việt Nam", "Trang giả ngân hàng, giả cơ quan nhà nước", VN + "extensions/threat/hosts", "lists/vnthreat.bin", true),
            new Source("phish", "safe", "Lừa đảo quốc tế", "Dữ liệu Phishing Army", AG + "18.txt", null, false),
            new Source("tif", "safe", "Mã độc toàn cầu", "Danh sách HaGeZi TIF, rất lớn, nên tải bằng Wi-Fi", AG + "44.txt", null, false),
            new Source("gamble", "family", "Cờ bạc, cá độ", "Gồm nhiều nhà cái nhắm vào người Việt", VN + "extensions/gambling/hosts", null, false),
            new Source("adultvn", "family", "Nội dung người lớn", "Danh sách của hostsVN", VN + "extensions/adult/hosts", null, false),
            new Source("adult", "family", "Nội dung người lớn, mở rộng", "Danh sách của StevenBlack", SB + "alternates/porn-only/hosts", null, false),
            new Source("webbase", "web", "Quảng cáo trong trang", "AdGuard Base và EasyList, gồm luật cho YouTube bản web", WEB + "2_optimized.txt", null, true),
            new Source("webmobile", "web", "Trang di động", "Khung quảng cáo dành riêng cho điện thoại", WEB + "11_optimized.txt", null, true),
            new Source("webvn", "web", "ABPVN cho trang Việt", "Báo, phim, truyện, bóng đá tiếng Việt", "https://raw.githubusercontent.com/abpvn/abpvn/master/filter/abpvn_ublock.txt", null, true),
            new Source("webubo", "web", "uBlock Origin", "Vá nhanh cho YouTube, Facebook và trang chống chặn quảng cáo", UBO + "filters.txt " + UBO + "quick-fixes.txt " + UBO + "filters-mobile.txt", null, true),
            new Source("webcookie", "web", "Thông báo cookie", "Ẩn bảng xin đồng ý cookie", WEB + "18_optimized.txt", null, true),
            new Source("webannoy", "web", "Khung làm phiền", "Mời tải ứng dụng, đăng ký nhận tin, hộp trò chuyện", WEB + "14_optimized.txt", null, false),
    };

    static final String[][] SERVICES = {
            {"tiktok", "TikTok", "tiktok.com tiktokv.com tiktokv.us tiktokcdn.com tiktokcdn-us.com ttwstatic.com musical.ly muscdn.com byteoversea.com ibyteimg.com ibytedtos.com"},
            {"youtube", "YouTube", "youtube.com youtu.be ytimg.com googlevideo.com youtubei.googleapis.com youtube.googleapis.com youtube-nocookie.com youtubekids.com"},
            {"facebook", "Facebook", "facebook.com fbcdn.net facebook.net fb.com fbsbx.com fb.watch fb.gg"},
            {"instagram", "Instagram", "instagram.com cdninstagram.com ig.me"},
            {"threads", "Threads", "threads.net threads.com"},
            {"x", "X (Twitter)", "x.com twitter.com twimg.com t.co"},
            {"discord", "Discord", "discord.com discord.gg discordapp.com discordapp.net discord.media"},
            {"roblox", "Roblox", "roblox.com rbxcdn.com rbx.com"},
            {"netflix", "Netflix", "netflix.com nflxvideo.net nflximg.net nflxext.com nflxso.net"},
    };

    private Catalog() {}

    static List<Rules.Named> services(Set<String> on) {
        List<Rules.Named> r = new ArrayList<Rules.Named>();
        for (String[] s : SERVICES) {
            if (on.contains(s[0])) {
                r.add(new Rules.Named(s[1], new FilterList(DomainSet.of(Arrays.asList(s[2].split(" "))), DomainSet.EMPTY)));
            }
        }
        return r;
    }
}
