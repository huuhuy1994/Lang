# Lặng

Ứng dụng Android chặn quảng cáo và trình theo dõi, không cần root. Gồm hai phần:

- **Lọc DNS toàn máy** qua VPN cục bộ: `app/src/main/java/com/huuhuy/lang/core` (Java thuần) và `LangVpnService`.
- **Trình duyệt chặn trong trang**: `core/AdEngine` hiểu cú pháp EasyList, AdGuard, uBlock Origin; `assets/page.js` ẩn phần tử và vá trang; `assets/lang.txt` là luật riêng của app.

## Build

`./build.sh` tạo APK trên Ubuntu/Debian; các gói cần cài ghi ở đầu tệp. Đặt phiên bản: `CODE=101 NAME=3.0.1 ./build.sh`.

Giao diện sửa trong `tools/` (`index.src.html`, `ui.js`, `browser.src.html`, `browser.js`), `build.sh` ghép vào `assets/`. Kính lỏng dùng chung cho cả hai trang: `kinh.css` là màu, viền, khối; `kinh.js` vẽ nền có dải sáng và bẻ cong nền ở mép từng tấm kính. Máy vẽ không kịp thì tự chuyển sang kính nhẹ.

**Tự đổi khi chậm** (Cài đặt, Máy chủ DNS, mặc định tắt): đo lại mỗi 10 phút, chỉ đổi giữa Cloudflare, Google, Quad9, AdGuard khi máy đang dùng mất kết nối hoặc chậm hơn 150 ms và có máy nhanh hơn hẳn. Cấu hình NextDNS và máy chủ tự nhập không bao giờ bị đổi.

## Build, phát hành và tự cập nhật

Ứng dụng tự cập nhật, không cần tải và cài lại:

1. Mỗi thay đổi mã trên `main` được GitHub Actions kiểm thử, ký và đăng thành một bản phát hành mới, kèm `update.json` (mã phiên bản, dung lượng, SHA-256). Chỉ sửa tệp `.md` thì không phát hành.
2. Ứng dụng đọc `update.json` khoảng 6 giờ một lần, tự tải bản mới, đối chiếu SHA-256 và chữ ký rồi cài khi bạn không dùng tới. Dữ liệu giữ nguyên.
3. Điều kiện: đã bật “Cho phép cài ứng dụng từ nguồn này” cho ứng dụng (hỏi một lần khi mở), và mọi bản đều ký cùng một khóa.

Muốn tắt hoặc cập nhật ngay: ô “Tự cập nhật” trong phần cài đặt của ứng dụng. Mã nằm ở `AutoUpdate.java`, kịch bản phát hành ở `tools/phat-hanh.sh`.

Khóa ký nằm trong secret `KHOA_KY` (Settings > Secrets and variables > Actions), là một dòng JSON gồm `ks` (tệp khóa dạng base64), `pass`, `alias`. Không đưa tệp khóa hay mật khẩu vào repo.

Máy không có secret thì workflow chỉ dựng thử, không phát hành.

## Cập nhật luật không cần cài lại app

App đọc `app/src/main/assets/lang.txt` từ nhánh `main` của repo công khai `huuhuy1994/Lang`, 6 giờ một lần. Sửa tệp đó, tăng số ở dòng `! Phiên bản:` rồi đẩy lên là mọi máy tự nhận. Cú pháp nằm ở đầu tệp. App chỉ nhận luật, không tải hay chạy mã từ repo.

## Kiểm tra

- `test/GuardTest.java`: hẹn giờ, làm sạch liên kết, phát hiện trang giả.

- `test/CoreTest.java`: phân tích danh sách, gói tin IPv4/IPv6, DNS qua TLS và HTTPS.
- `test/tun_test.py`: chạy phần lọc trên card mạng ảo của Linux (cần quyền root).
- `test/EngineTest.java`, `test/web_test.py`, `test/picker_test.py`: bộ máy lọc trang, chạy trong Chromium bằng Playwright.
- `test/fake/`: phần quản lý bộ lọc và thống kê với các lớp Android giả.

## Khoá ký

`signing/` chứa khoá ký. Mất khoá này thì bản mới không cài đè lên bản cũ được. Không đưa lên GitHub, `.gitignore` đã loại sẵn.
