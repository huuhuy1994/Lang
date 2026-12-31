# Lặng 2.1

Ứng dụng Android chặn quảng cáo và trình theo dõi, không cần root. Gồm hai phần:

- **Lọc DNS toàn máy** qua VPN cục bộ: `app/src/main/java/com/huuhuy/lang/core` (Java thuần) và `LangVpnService`.
- **Trình duyệt chặn trong trang**: `core/AdEngine` hiểu cú pháp EasyList, AdGuard, uBlock Origin; `assets/page.js` ẩn phần tử và vá trang; `assets/lang.txt` là luật riêng của app.

## Build

`./build.sh` tạo APK trên Ubuntu/Debian; các gói cần cài ghi ở đầu tệp. Tăng phiên bản: `CODE=4 NAME=2.2 ./build.sh`.

Giao diện sửa trong `tools/` (`index.src.html`, `ui.js`, `browser.src.html`, `browser.js`), `build.sh` ghép vào `assets/`.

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
