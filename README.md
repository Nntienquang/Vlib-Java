# VLib – Website quản lý thư viện (Spring MVC + JSP)

Giao diện (FE) hoàn chỉnh cho đồ án học phần **Phát triển ứng dụng với Java**, viết đúng công nghệ của môn:
**Servlet, JSP + JSTL/EL, Spring MVC (cấu hình XML), Maven, Tomcat 10, JDK 17**.

Dữ liệu lưu trong **MySQL**, truy cập bằng **JDBC** qua package `dal` (`DBContext` + các DAO),
theo đúng cấu trúc bài thực hành tuần 5–6. Phần web dùng **Spring MVC** (chương 4).

---

## 1. Chạy dự án

**Bước 1 – Tạo CSDL.** Mở MySQL Workbench → *File → Open SQL Script* → chọn `database/vlib.sql` → bấm ⚡ (Execute).
Script tạo CSDL `vlib` gồm 16 bảng và dữ liệu mẫu. Chạy lại bất cứ lúc nào để đưa dữ liệu về như ban đầu.

**Bước 2 – Sửa mật khẩu MySQL** trong `src/main/resources/db.properties` cho đúng máy mình
(chưa có file này thì copy từ `db.properties.example`; file này nằm trong `.gitignore`, không bị đưa lên GitHub):
```
db.user=root
db.password=mat_khau_cua_ban
```

**Bước 3 – Chạy trên Tomcat 10.1**
- *Eclipse:* Import → Existing Maven Projects → chuột phải dự án → Maven → Update Project → Run on Server.
- *IntelliJ:* mở thư mục có `pom.xml` → Load Maven → Run/Debug Configurations → Tomcat Server → Local,
  Deployment: `vlib:war exploded`, Application context `/vlib`.

Mở `http://localhost:8080/vlib/` (hoặc cổng bạn đặt).

Kiểm tra riêng kết nối CSDL: chạy hàm `main` trong `dal/DBContext.java`, in ra "Ket noi thanh cong" là được.

**Tài khoản demo**

| Vai trò | Tên đăng nhập | Mật khẩu |
|---|---|---|
| Quản trị viên | `admin` | `admin123` |
| Thủ thư | `thuthu` | `123456` |
| Độc giả | `docgia` (hoặc mã thẻ `DG2026001`) | `123456` |

**Thử nhanh màn hình quét QR**: đăng nhập admin → *Mượn / trả bằng QR* → gõ `DG2026001`, Enter → gõ `BK000301`, Enter → *Xác nhận cho mượn*.
Chuyển sang tab *Nhận trả* → gõ `BK000401` (sách quá hạn, hệ thống tự tính phí).

Mã hợp lệ: thẻ `DG2026001` … `DG2026010`; sách `BK` + mã sách 4 số + số bản 2 số, ví dụ `BK000102` = sách 1, bản 02.
Ảnh QR của mọi mã: `http://localhost:8080/vlib/qr/BK000102`.

> Camera trình duyệt chỉ chạy trên `localhost` hoặc HTTPS. Muốn dùng điện thoại quét, chạy qua ngrok.

---

## 2. Cấu trúc thư mục

```
vlib/
├── pom.xml                         Thư viện: spring-webmvc 6, JSTL 3, Jackson, ZXing
├── src/main/java/com/vlib/
│   ├── config/GlobalModelAdvice    Dữ liệu dùng chung cho mọi JSP (settings, menu)
│   ├── filter/AuthFilter           Servlet Filter: bắt đăng nhập, phân quyền /admin
│   ├── model/                      Book, BookCopy, Reader, Loan, Reservation, Settings, SessionUser
│   ├── service/LibraryService      Nghiệp vụ: quy tắc mượn trả, gọi DAO
│   ├── dal/                        ★ JDBC: DBContext + BookDAO, ReaderDAO, LoanDAO... (mẫu tuần 5–6)
│   ├── controller/                 Trang độc giả: Home, Auth, Catalog, Account, Qr
│   ├── controller/admin/           Trang quản trị: Dashboard, Book, Label, Reader, Loan, Settings, Circulation
│   └── controller/api/             JSON cho AJAX: CirculationApi (quét QR), ChatApi (chatbot)
├── src/main/resources/db.properties   Thông tin kết nối MySQL
├── database/vlib.sql               Script tạo bảng + dữ liệu mẫu
├── src/main/webapp/
│   ├── WEB-INF/web.xml             DispatcherServlet, CharacterEncodingFilter, AuthFilter
│   ├── WEB-INF/configs/spring-config-mvc.xml   ViewResolver: /WEB-INF/views/ + tên + .jsp
│   ├── WEB-INF/views/              Toàn bộ JSP
│   │   ├── common/*.jspf           Mảnh dùng chung: head, header, sidebar, chatbot, bìa sách...
│   │   ├── home.jsp, auth/, catalog/, account/
│   │   └── admin/ (dashboard, circulation, books/, readers/, loans, labels, settings)
│   └── resources/
│       ├── css/app.css             Design system: màu, chữ, nút, bảng, sáng/tối
│       └── js/app.js, chat.js, circulation.js
└── tools/preview/                  Công cụ dựng bản xem trước tĩnh (không cần Tomcat)
```

## 3. Danh sách màn hình

| Đường dẫn | JSP | Nội dung |
|---|---|---|
| `/` | home.jsp | Trang chủ: tìm kiếm, sách mới, mượn nhiều, chủ đề |
| `/login`, `/register` | auth/ | Đăng nhập (có nút tài khoản demo), đăng ký thẻ |
| `/books` | catalog/list.jsp | Tra cứu: lọc chủ đề, còn sách, sắp xếp, tìm không dấu |
| `/books/{id}` | catalog/detail.jsp | Chi tiết, danh sách bản sao, đặt trước |
| `/account` | account/index.jsp | Thẻ thư viện có QR, sách đang mượn, gia hạn, lịch sử |
| `/admin` | admin/dashboard.jsp | Thống kê, biểu đồ, quá hạn, hoạt động |
| `/admin/circulation` | admin/circulation.jsp | ★ Mượn/trả bằng QR (webcam, máy quét USB, nhập tay) |
| `/admin/books` | admin/books/list.jsp, form.jsp | Đầu sách: thêm/sửa/xóa, nhập/xuất Excel |
| `/admin/labels` | admin/labels.jsp | Bản sao và in nhãn QR hàng loạt |
| `/admin/readers` | admin/readers/list.jsp | Độc giả: cấp thẻ, khóa/mở khóa |
| `/admin/loans` | admin/loans.jsp | Phiếu mượn, quá hạn, gửi email nhắc, hàng chờ đặt trước |
| `/admin/settings` | admin/settings.jsp | Quy định mượn trả, email, AI |

Giao diện có chế độ sáng/tối, chạy tốt trên điện thoại, bìa sách được tạo bằng CSS nên không cần ảnh.

## 4. Quy ước cho cả nhóm

- **Không viết HTML lặp lại**: header, sidebar, bìa sách… nằm trong `common/*.jspf`, dùng `<%@ include file="..." %>`.
- **Trang mới**: copy một JSP cùng loại, đổi `pageTitle` và `nav`. Biến Model cần có ghi ở dòng chú thích đầu mỗi JSP.
- **Thông báo sau khi lưu**: trong Controller dùng `ra.addFlashAttribute("toast", "Đã lưu")` rồi `redirect:`.
- **Hỏi xác nhận**: thêm `data-confirm="Nội dung?"` vào nút submit.
- Màu sắc chỉ dùng biến CSS (`var(--primary)`…), không viết mã màu trực tiếp để giữ chế độ tối.

## 5. Kiến trúc và đối chiếu với bài thực hành

```
Trình duyệt ──► AuthFilter (Servlet Filter) ──► DispatcherServlet (Spring MVC)
                                                     │
                                       @Controller (package controller)
                                                     │
                                      LibraryService (package service)
                                                     │
                                 DAO kế thừa DBContext (package dal, JDBC)
                                                     │
                                                  MySQL
```

| Nội dung bài thực hành | Trong VLib |
|---|---|
| Tuần 2: Servlet, `web.xml` | `web.xml` khai báo `DispatcherServlet`, filter UTF-8 |
| Tuần 3: đăng nhập, chuyển trang, `include` | `AuthController` + `login.jsp`; `AuthFilter` chặn trang cần đăng nhập; `common/*.jspf` |
| Tuần 4: EL, JSTL | Mọi JSP dùng `${...}`, `c:forEach`, `c:if`, `c:choose`, không dùng scriptlet |
| Tuần 5: `model` / `dal` / `controller`, `DBContext`, DAO, `PreparedStatement` | `dal/DBContext.java`, `BookDAO`, `ReaderDAO`, `LoanDAO`... cùng cấu trúc, cùng cách viết |
| Tuần 6: CRUD thêm/sửa/xóa, JS xác nhận xóa | Đầu sách: `BookDAO.insert/update/delete`; nút xóa có hộp xác nhận |
| Chương 4: Spring MVC | `@Controller`, `@GetMapping/@PostMapping`, `InternalResourceViewResolver` |
| Chương 5: JDBC, transaction | `LoanDAO.checkout`: `setAutoCommit(false)`, `SELECT ... FOR UPDATE`, `commit/rollback` |

**Các bảng (16):** `categories`, `books`, `book_copies`, `readers`, `users`, `loans`, `reservations`, `settings` (Sprint 1); `fine_payments`, `email_logs`, `password_resets`, `audit_logs` (Sprint 2–3); `publishers`, `authors`, `book_authors`, `reviews` (Sprint 4). Sprint 5 không thêm bảng, chỉ thêm cột thông tin chi tiết (xem mục 7e).

**Quan hệ chính:** `categories` 1–n `books`; `publishers` 1–n `books`; `books` n–n `authors` qua bảng nối `book_authors`; `books` 1–n `book_copies` 1–n `loans` n–1 `readers`; `readers` 1–1 `users`; `readers` n–n `books` qua `reservations` (đặt trước) và `reviews` (đánh giá, mỗi người 1 đánh giá / sách).

**Việc có thể làm thêm:** gửi email nhắc hạn (JavaMail), nhập/xuất Excel (Apache POI), xuất nhãn PDF, chatbot AI.

> Thư mục `src/main/resources/mock/` không còn được dùng, có thể xóa.

## 7. Sprint 1 (đã xong)

| Story | Nội dung | File chính |
|---|---|---|
| US-51, 52 | Phân trang bằng SQL (`LIMIT ? OFFSET ?` + `COUNT(*)`), dùng chung cho mọi danh sách | `model/PageResult.java`, `controller/Paging.java`, `views/common/pagination.jspf` |
| US-12, 36 | Đầu sách (sắp xếp theo tên, năm, lượt mượn) và trang Tra cứu (12 sách/trang) | `BookDAO.search` |
| US-17, 25 | Độc giả; Phiếu mượn có lọc trạng thái và khoảng ngày mượn | `ReaderDAO.search`, `LoanDAO.search` |
| US-07, 08, 09 | Quản lý người dùng: tìm, lọc vai trò, tạo thủ thư, đổi vai trò, khóa, đặt lại mật khẩu | `UserAdminController`, `UserDAO`, `views/admin/users/list.jsp` |
| US-10 | Quản lý chủ đề: thêm, đổi tên, xóa (chặn khi còn sách) | `CategoryAdminController`, `CategoryDAO`, `views/admin/categories.jsp` |
| US-03, 04 | Đăng ký lưu đúng mật khẩu, báo trùng email; đổi mật khẩu cho mọi vai trò | `AuthController`, `AccountController`, `views/account/password.jsp` |
| US-13, 53 | Kiểm tra dữ liệu phía server, lỗi hiện dưới từng ô, giữ dữ liệu đã nhập | `service/FormErrors.java` |
| US-46 | Tổng quan so sánh cùng kỳ tháng trước | `StatsDAO.samePeriodLoans` |

- **Phân quyền mới:** `/admin/users` và `/admin/settings` chỉ dành cho Quản trị viên (kiểm tra trong `AuthFilter`).
- **CSDL:** thêm cột `users.status`. Ứng dụng **tự thêm cột** ở lần chạy đầu (`dal/SchemaDAO`), nên không cần chạy lại `vlib.sql`.
- Tài khoản bị khóa không đăng nhập được; hệ thống luôn giữ ít nhất một quản trị viên hoạt động.

## 7b. Sprint 2–3 (đã xong, đã kiểm thử)

| Nhóm | Chức năng | Trang / lớp chính |
|---|---|---|
| Bản sao | Đánh dấu Hỏng / Mất / Thanh lý / Khôi phục, xóa bản nhập nhầm, in nhãn QR A4 (Lưu PDF) | `/admin/labels`, `LabelController`, `labels-print.jsp` |
| Độc giả | Hồ sơ (đang mượn, lịch sử, phí, đặt trước), sửa, gia hạn thẻ, xóa thẻ chưa mượn, in thẻ, biên nhận | `/admin/readers/{id}`, `ReaderAdminController` |
| Phiếu mượn | Gia hạn hộ, báo mất (đền theo giá sách), thu phí (một phần / đủ), tab Nợ phí, nhắc email thật | `LoanAdminController`, `FineDAO` |
| Đặt trước | Chỉ đặt sách đã hết, hủy (độc giả / thủ thư), giữ sách N ngày rồi tự chuyển người kế tiếp | `ReservationDAO`, `job/DailyJobs` |
| Email | Nhắc sắp hạn, quá hạn (7:00 mỗi ngày), sách sẵn sàng, đặt lại mật khẩu; nhật ký email | `service/mail/*`, `/admin/emails`, `mail.properties` |
| Excel | Nhập sách từ .xlsx (báo từng dòng), xuất sách / độc giả / phiếu mượn / báo cáo theo bộ lọc | `service/excel/*`, `BookImportService` |
| Báo cáo | Theo khoảng ngày: lượt mượn, trả trễ, phí, top sách, độc giả hay trễ, theo chủ đề | `/admin/reports`, `ReportDAO` |
| Tài khoản | Quên mật khẩu qua email (link 30 phút, dùng 1 lần), khóa 5 phút sau 5 lần sai | `AuthController`, `LoginGuard` |
| Bảo mật | Chống CSRF, chống XSS, phiên mới sau đăng nhập, trang lỗi 403 / 404 / 500, nhật ký thao tác | `CsrfFilter`, `ErrorAdvice`, `AuditInterceptor`, `/admin/audit` |

- **Không thêm thư viện mới**: Excel đọc/ghi bằng `java.util.zip` + XML, email gửi bằng Socket SMTP, PDF in bằng trình duyệt (Lưu dưới dạng PDF).
- **CSDL tự nâng cấp** khi chạy (`dal/SchemaDAO`). Muốn dữ liệu demo mới nhất thì chạy lại `database/vlib.sql`.
- **Gửi email thật bằng Gmail**: xem hướng dẫn trong `src/main/resources/mail.properties`. Mặc định chỉ ghi vào Nhật ký email.
- **Kiểm thử**: `mvn test` hoặc Eclipse Run As > JUnit Test (64 test, gồm test DAO) và `tools/qa` (190 ca HTTP + 6 ca giao diện, xem `tools/qa/README.md`).

## 7c. Sprint 4: tác giả, nhà xuất bản, đánh giá (đã xong, đã kiểm thử)

| Chức năng | Trang / lớp chính |
|---|---|
| Tác giả: thêm, sửa (tên, quốc tịch, giới thiệu), xóa tác giả không còn sách; một sách nhiều tác giả | `/admin/authors`, `AuthorAdminController`, `AuthorDAO`, bảng `authors` + `book_authors` |
| Nhà xuất bản: thêm, sửa thông tin liên hệ, xóa nhà xuất bản không còn sách | `/admin/publishers`, `PublisherAdminController`, `PublisherDAO` |
| Form sách giữ ô Tác giả / Nhà xuất bản dạng chữ (có gợi ý), tự tìm hoặc tạo bản ghi; nhập Excel cũng vậy | `LibraryService.saveBook`, `BookDAO.setAuthors` |
| Độc giả đã mượn sách thì chấm 1–5 sao và nhận xét, sửa / xóa đánh giá của mình; điểm sách là trung bình | `/books/{id}#reviews`, `CatalogController`, `ReviewDAO` |
| Thủ thư ẩn / hiện / xóa nhận xét không phù hợp | `/admin/reviews`, `ReviewAdminController` |

- **CSDL cũ tự nâng cấp** khi chạy ứng dụng: tách cột chữ `books.author`, `books.publisher` sang bảng mới rồi bỏ cột cũ (`SchemaDAO.upgradeSprint4`). Script chạy tay: `database/migrations/S4_authors_publishers_reviews.sql`. Muốn có đánh giá mẫu thì chạy lại `database/vlib.sql`.

## 7d. Hoàn thiện backlog và deploy

| Mục | Làm gì | Ở đâu |
|---|---|---|
| US-58 dữ liệu demo | 100 đầu sách, 30 độc giả, ~1.250 phiếu mượn trải đều 12 tháng, ~300 đánh giá | `database/vlib.sql` |
| US-15 ảnh bìa | Tải JPG/PNG ≤ 2 MB ở form sách (kiểm tra theo nội dung file), lưu ngoài thư mục web; 100 sách mẫu có sẵn ảnh bìa đóng gói trong `src/main/resources/seed-covers`; không có ảnh thì dùng bìa tạo bằng CSS | `CoverStorage`, `CoverController`, `/covers/{tên}` |
| US-48 trợ lý AI | Gemini gọi hàm Java (tra sách, sách đang mượn, quy định, gợi ý), chỉ trả lời chủ đề thư viện; không có khóa hoặc lỗi thì trả lời theo từ khóa | `service/ai/*`, `ChatApiController` |
| US-50 AI khi nhập sách | Nút ✨ AI gợi ý tóm tắt và chủ đề, thủ thư sửa trước khi lưu | `AiApiController`, `books/form.jsp` |
| US-57 GitHub | `.gitignore` chặn mật khẩu; GitHub Actions tự build và chạy test mỗi lần push | `.gitignore`, `.github/workflows/ci.yml` |
| US-27 + deploy | Cài lên VPS Ubuntu bằng một lệnh, HTTPS miễn phí (camera điện thoại quét QR cần HTTPS) | `deploy/` |

**Cấu hình bằng biến môi trường** (ưu tiên hơn file, dùng trên VPS): `VLIB_DB_URL`, `VLIB_DB_USER`, `VLIB_DB_PASSWORD`,
`VLIB_UPLOAD_DIR`, `VLIB_BASE_URL`, `VLIB_MAIL_*`, `VLIB_GEMINI_API_KEY`, `VLIB_GEMINI_MODEL`. Mẫu đầy đủ: `deploy/vlib.env.example`.

**Bật AI trên máy dev (Eclipse):** Run Configurations > Tomcat > Environment > thêm `VLIB_GEMINI_API_KEY` = khóa lấy ở https://aistudio.google.com.

**Deploy lên VPS:** `cd deploy && sudo DOMAIN=ten-mien EMAIL=email bash setup-vps.sh ../vlib.war` (chi tiết trong tài liệu hướng dẫn deploy).

## 7e. Thông tin chi tiết cho người dùng và danh mục

| Bảng | Cột mới | Dùng ở đâu |
|---|---|---|
| `readers` | `student_code` (mã sinh viên / cán bộ, duy nhất; bắt buộc với sinh viên), `gender`, `birth_date`, `address` | Cấp thẻ, sửa thẻ, tự đăng ký, hồ sơ độc giả, in thẻ, tìm kiếm, xuất Excel; đăng nhập được bằng mã SV |
| `users` | `staff_code` (NV0001, tự sinh), `email` (duy nhất, dùng lấy lại mật khẩu), `phone`, `gender`, `birth_date`, `position`, `created_at`, `last_login_at` | Trang Người dùng, trang Hồ sơ của tôi (`/admin/profile`, bấm tên mình ở góc dưới menu) |
| `categories` | `description` | Trang Chủ đề, trang tra cứu |
| `authors` | `birth_year` | Trang Tác giả |
| `books` | `language` | Form sách, trang sách, xuất Excel |
| `book_copies` | `acquired_date` (ngày nhập kho) | Trang Bản sao |
| `loans` | `issued_by`, `returned_by` (thủ thư cho mượn / nhận trả) | Trang Phiếu mượn, hồ sơ độc giả, xuất Excel |
| `reservations` | `closed_date`, `closed_by`; trạng thái thêm `FULFILLED` (đã nhận), `CANCELLED` (đã hủy), `EXPIRED` (hết hạn giữ) | Trang Đặt trước (`/admin/reservations`): yêu cầu đã đóng được giữ làm lịch sử thay vì xóa |

Phân trang: mọi danh sách đều chia trang và giữ bộ lọc khi chuyển trang (đầu sách, bản sao, chủ đề, tác giả, NXB, đánh giá, độc giả, phiếu mượn, đặt trước, người dùng, email, nhật ký thao tác, tra cứu, lịch sử mượn trong hồ sơ độc giả và trang Sách của tôi, đánh giá ở trang sách). Mở trang vượt quá trang cuối thì tự về trang cuối (`config/PagingInterceptor`). Độc giả tự sửa số điện thoại, địa chỉ, giới tính, ngày sinh ở `/account/profile`.

CSDL cũ tự thêm các cột này khi chạy ứng dụng (`SchemaDAO.upgradeSprint5`); script chạy tay: `database/migrations/S5_profile_fields.sql`. Muốn có dữ liệu mẫu cho các cột mới thì chạy lại `database/vlib.sql`.

## 7f. Nộp phí chuyển khoản VietQR, tự xác nhận qua SePay

- **Bật**: Quản trị → Cài đặt → *Nhận phí chuyển khoản*: chọn ngân hàng, nhập số tài khoản, tên chủ tài khoản.
- **Độc giả**: trang *Sách của tôi* có nút **Nộp qua QR** khi còn nợ phí (phiếu đã trả). Trang `/account/payments/VLIBxxxxxxxx` hiện mã VietQR có sẵn số tiền và nội dung, tự chuyển sang “Đã thanh toán” khi tiền về.
- **Thủ thư**: chi tiết độc giả → *Tạo mã QR chuyển khoản* (cho độc giả quét tại quầy); menu **Thanh toán** (`/admin/payments`) xem yêu cầu, xác nhận tay, hủy, và đối soát giao dịch SePay báo về (kể cả giao dịch chuyển thiếu, sai nội dung).
- **Tự động**: SePay gọi `POST /api/payments/sepay` (header `Authorization: Apikey <VLIB_SEPAY_API_KEY>`). Hệ thống tìm mã `VLIB` + 8 số trong nội dung, đủ tiền thì ghi phiếu thu `TRANSFER` cho từng phiếu mượn theo số **còn nợ lúc đó** (đã nộp tiền mặt một phần thì báo phần dư để hoàn). Gửi lại cùng giao dịch không bị ghi trùng (`bank_transactions.sepay_id` duy nhất).
- **Mã QR** tạo ngay trong ứng dụng theo chuẩn EMVCo/NAPAS (`service/payment/VietQr`), không gọi dịch vụ ngoài.
- Bảng mới: `payment_requests`, `bank_transactions`; cột mới `settings.bank_*`, `fine_payments.method`. CSDL cũ tự nâng cấp (`SchemaDAO.upgradeSprint6`), script tay: `database/migrations/S6_payments.sql`.

## 7g. Mã vạch: nhãn Code 128 và ISBN trên bìa sách

- **Nhãn bản sao** (`/admin/labels` → In) và **thẻ độc giả** in kèm cả mã QR lẫn mã vạch **Code 128** (`/qr/bar/{mã}`): camera điện thoại / máy quét 2D đọc QR, máy quét laser USB giá rẻ đọc mã vạch.
- **Quầy mượn trả** nhận thêm **mã vạch ISBN (EAN-13) in sẵn trên bìa**, kể cả ISBN-10 hay có gạch ngang:
  - Cho mượn: hệ thống tự chọn một bản sao cho mượn được của đầu sách đó (ưu tiên bản đang giữ cho chính độc giả); quét lần nữa chọn bản tiếp theo.
  - Nhận trả: nếu chỉ một cuốn cùng ISBN đang được mượn thì nhận luôn; nhiều cuốn thì yêu cầu quét nhãn BK để biết đúng cuốn.
- **Thêm sách**: đặt con trỏ vào ô ISBN rồi quét mã vạch trên bìa sau; Enter của máy quét không gửi form.
- Camera ở quầy (cần HTTPS) đọc QR, Code 128, EAN-13/8, Code 39, UPC-A.
- **Mã vạch bìa khác ISBN** (cột `books.barcode`): nhiều sách Việt Nam in mã hàng hóa `893…` thay cho ISBN. Nhập vào ô *Mã vạch trên bìa* (máy quét gõ vào ô ISBN sẽ tự chuyển sang), hoặc cột *Mã vạch* khi nhập Excel. Mã trùng với sách khác bị chặn khi lưu; nếu dữ liệu vẫn trùng, quầy không đoán mà yêu cầu quét nhãn BK.
- **Test không cần sách thật**: *Đầu sách → In mã vạch bìa* (`/admin/books/barcodes`) vẽ lại mã vạch EAN-13 của mọi sách (`/qr/ean/{mã}`), quét thẳng trên màn hình hoặc in ra; trang sách cũng hiện mã vạch cho thủ thư. Dữ liệu mẫu có 3 sách mang mã thử `893…` (sách 2, 5, 11) cạnh 100 ISBN 978….

## 7h. Thêm sách bằng mã: tự điền thông tin, quét bằng camera

- **Form thêm sách**: nút camera cạnh ô ISBN mở webcam/điện thoại quét mã vạch bìa (chọn được camera, báo rõ khi chưa cho phép, camera bận hay hình đen).
- **Tự điền**: có ISBN là gọi `GET /admin/books/lookup?code=…` (`service/BookLookupService`): sách đã có trong thư viện thì báo để tăng số bản; chưa có thì tra **Open Library** (rồi Google Books dự phòng) và điền tên, tác giả, năm, NXB, số trang, ngôn ngữ vào các ô còn trống. Mã 893 không tra được: bấm *Tra theo tên sách* (`?title=…`) để chọn trong danh sách gợi ý. Chủ đề, kệ, số bản thủ thư tự chọn.
- **Sách tái bản / sách mới chưa có trên mạng** (không nguồn miễn phí nào có đủ ISBN Việt Nam): vẫn giữ ISBN vừa quét, đoán NXB từ tiền tố (978-604-0 Giáo dục VN, 978-604-1 Trẻ, 978-604-2 Kim Đồng) và đưa con trỏ vào ô Tên sách. Gõ tên (có dấu hay không dấu đều được) là tự gợi ý: **ấn bản đã có trong thư viện lên đầu** (chép cả chủ đề, kệ, giá), sau đó tới Open Library. Lưu xong, lần sau quét ISBN đó là nhận ra ngay, kể cả ở quầy mượn/trả.
- **Giải mã trên máy chủ** (`POST /admin/scan/decode`, `service/BarcodeDecoder`): bộ quét JavaScript trong trình duyệt hay bỏ sót mã vạch nhỏ trên webcam laptop, nên cứ ~1,2 giây trình duyệt gửi thêm 1 khung hình gốc (xin độ phân giải tới 1920×1080) lên máy chủ. ZXing bản Java tăng tương phản, unsharp mask (giống `cv2.addWeighted` + `GaussianBlur`), phóng to vùng khung ngắm và quét từng ô chồng nhau, trả về mọi mã đọc được; trình duyệt ưu tiên ISBN/mã 893, bỏ QR quảng cáo trên bìa. Chỉ nhân viên gọi được, tối đa 2 ảnh xử lý cùng lúc, ảnh không được lưu. Dùng cho cả form thêm sách và quầy mượn/trả.
- Cấu hình: `VLIB_BOOK_LOOKUP=false` để tắt; `VLIB_GOOGLE_BOOKS_KEY` (tùy chọn) để Google Books không bị giới hạn lượt gọi chung.

### 7i. Đăng ký mượn trực tuyến (Sprint 8)

- **Còn sách trên kệ:** độc giả bấm **Đăng ký mượn** ở trang sách → hệ thống giữ ngay 1 cuốn (`reservations.status = READY`, `ready_date = hôm nay`), gửi email báo, độc giả đến quầy nhận trong số ngày giữ (Cài đặt, mặc định 3). Áp đúng điều kiện mượn ở quầy: thẻ hoạt động, không quá hạn, không nợ phí, số cuốn đang mượn + đang giữ chưa vượt tối đa.
- **Hết sách:** như cũ, **Đặt trước** để xếp hàng; có người trả thì người đứng đầu được giữ sách và nhận email.
- **Sách của tôi:** dải thông báo "N cuốn đang được giữ cho bạn", mục *Đăng ký mượn & đặt trước* ghi hạn nhận và kệ; hủy được.
- **Quầy:** quét thẻ độc giả là hiện danh sách sách đang giữ (tên, kệ, mã BK, hạn), bấm **Thêm vào phiếu** để thêm đúng cuốn đã giữ. Cho mượn xong yêu cầu chuyển *Đã nhận sách*; quá hạn giữ thì tự hủy (tác vụ mỗi giờ) và chuyển cho người kế tiếp.
- **Camera trên điện thoại:** khung ngắm do VLib tự vẽ trên phần video đang thấy (thư viện quét cả khung hình), máy chủ chỉ nhận phần đang hiển thị; quét nhầm loại mã (nhãn BK, thẻ DG, QR quảng cáo) thì báo rõ.
- **Phân trang:** lịch sử nộp phí (Sách của tôi, hồ sơ độc giả) và giao dịch SePay có phân trang riêng (`ppage`, `tpage`) không làm mất trang của bảng chính.

## 8. Bản xem trước không cần Tomcat

```
python3 tools/preview/build_preview.py      # tạo thư mục preview/, mở preview/index.html
```
Công cụ này render chính các file JSP với dữ liệu mock để duyệt giao diện nhanh; dự án thật vẫn chạy bằng Tomcat.
