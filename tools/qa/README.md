# Bộ kiểm thử tự động VLib

| Lệnh | Kiểm tra gì | Số ca |
|---|---|---|
| Eclipse: chuột phải `src/test/java` > Run As > JUnit Test (hoặc chuột phải dự án > Run As > Maven test) | Quy tắc nghiệp vụ (phí trễ, phân trang, kiểm tra dữ liệu, khóa đăng nhập, Excel, email) và tầng DAO trên MySQL thật (thêm/sửa/xóa, tìm kiếm, mượn/trả có transaction, đặt trước, báo mất, tác giả, nhà xuất bản, đánh giá, mã sinh viên). Test DAO tự bỏ qua nếu MySQL chưa chạy | 55 |
| `python e2e.py` | Chức năng qua HTTP trên máy chủ thật: đăng nhập, phân quyền, CSRF, XSS, SQL Injection, sách, bản sao, độc giả, mượn/trả, phí, đặt trước, email, báo cáo, nhật ký, cài đặt, tác giả, nhà xuất bản, đánh giá, ảnh bìa, thông tin chi tiết độc giả / nhân viên, phân quyền nhật ký email, phiên đăng nhập, trang Đặt trước, phân trang mọi danh sách, trợ lý AI | 162 |
| `python ui.py` | Giao diện trong trình duyệt Chromium: màn hình quét QR, form, hộp thoại thu phí, lỗi JavaScript, màn hình điện thoại | 8 |

Kết quả chạy ngày 18/12/2026: 161/161 ca HTTP ở `/vlib` (3 ca AI bỏ qua khi chưa có khóa), 162/162 ca ở gốc `/` như trên VPS (có Gemini giả lập) và 8/8 ca giao diện đạt (cả khi chạy ở `/vlib` và ở gốc `/` như trên VPS), 56/56 test JUnit đạt, 36 lỗi phát hiện và đã sửa. Chi tiết trong bảng "VLib Test Case & Kết quả kiểm thử".

## Chạy e2e.py và ui.py

1. **Nạp lại dữ liệu mẫu**: chạy `database/vlib.sql` trong MySQL Workbench (bộ test sửa dữ liệu, nên mỗi lần chạy nên nạp lại).
2. **Chạy Tomcat** như bình thường, rồi **khởi động lại Tomcat** trước mỗi lần chạy (để xóa bộ đếm đăng nhập sai của ca TC-AUTH-05).
3. Cài thư viện Python: `pip install requests pymysql playwright openpyxl` rồi `playwright install chromium`.
4. Đặt biến môi trường (PowerShell):
   ```
   $env:VLIB_BASE = "http://localhost:8080/vlib"     # đường dẫn trang chủ VLib trên máy bạn
   $env:VLIB_DB_PASSWORD = "mat-khau-mysql-cua-ban"
   ```
   Mặc định đã là `http://localhost:8080/vlib` (cổng Tomcat của Eclipse). Nếu Eclipse đặt cổng hoặc đường dẫn khác (xem tab Servers > nháy đúp Tomcat: Ports và Modules > Path), sửa VLIB_BASE cho khớp.
5. `python e2e.py` (khoảng 1–2 phút) rồi `python ui.py`. Kết quả ghi ra `results.json`, `ui_results.json`.

`fake_smtp.py` là máy chủ SMTP giả (cổng 2525) để thử gửi email thật mà không cần Gmail: đặt `mail.enabled=true`, `mail.host=127.0.0.1`, `mail.port=2525`, `mail.ssl=false`, `mail.username=qa@vlib.test` trong `mail.properties`, biến môi trường `VLIB_MAIL_PASSWORD=matkhau-ung-dung`, thư nhận được nằm trong thư mục `inbox/`.

## Kiểm thử trợ lý AI mà không cần khóa Gemini

`fake_gemini.py` là máy chủ Gemini giả (cổng 2526), trả lời đúng định dạng thật, kể cả gọi hàm.

1. `python fake_gemini.py`
2. Chạy Tomcat với biến môi trường `VLIB_GEMINI_API_KEY=test-key` và `VLIB_GEMINI_BASE=http://127.0.0.1:2526/v1beta`
   (Eclipse: Run Configurations > Tomcat > Environment).
3. `python e2e.py`: các ca TC-AI-02..04 chạy. Không bật AI thì 3 ca này ghi "Bỏ qua", không tính là lỗi.

## Kiểm thử bản đã deploy

Đặt `VLIB_BASE` là địa chỉ website, ví dụ `$env:VLIB_BASE = "https://thuvien.example.com"`. Bộ `e2e.py` sửa dữ liệu và cần đọc CSDL,
nên chỉ chạy trên bản thử nghiệm, KHÔNG chạy trên website thật đang dùng.
