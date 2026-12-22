package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Tự nâng cấp CSDL khi ứng dụng khởi động, để thành viên đã chạy vlib.sql bản cũ
 * không phải chạy lại script. Sprint 1–3 và Sprint 5 chỉ THÊM cột/bảng. Sprint 4 chuyển cột chữ
 * books.author / books.publisher sang bảng authors, book_authors, publishers rồi mới bỏ cột cũ.
 * Script tương ứng để chạy tay: database/migrations/*.sql
 */
public class SchemaDAO extends DBContext {

    public void upgrade() {
        // Sprint 1: trạng thái tài khoản (ACTIVE | LOCKED)
        addColumn("users", "status", "VARCHAR(10) NOT NULL DEFAULT 'ACTIVE'");

        // Sprint 2: tình trạng bản sao (GOOD | DAMAGED | LOST | RETIRED)
        addColumn("book_copies", "status", "VARCHAR(10) NOT NULL DEFAULT 'GOOD'");
        // Giá sách để tính tiền đền khi làm mất
        addColumn("books", "price", "INT NOT NULL DEFAULT 0");
        // Tiền đền sách mất ghi trên phiếu mượn
        addColumn("loans", "lost_fee", "INT NOT NULL DEFAULT 0");
        // Ngày sách đặt trước bắt đầu được giữ (để tự hủy sau N ngày)
        addColumn("reservations", "ready_date", "DATE NULL");

        // Sprint 2: phiếu thu phí trễ hạn / đền sách
        boolean newFineTable = !tableExists("fine_payments");
        exec("CREATE TABLE IF NOT EXISTS fine_payments ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " reader_id INT NOT NULL,"
           + " loan_id INT NULL,"
           + " amount INT NOT NULL,"
           + " paid_at DATETIME NOT NULL,"
           + " collected_by VARCHAR(150) NOT NULL,"
           + " note VARCHAR(255),"
           + " FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE,"
           + " FOREIGN KEY (loan_id) REFERENCES loans(id) ON DELETE SET NULL)");
        if (newFineTable) {
            // Phí của phiếu đã trả trước khi có chức năng thu phí: coi như đã thu, để độc giả cũ không bị chặn mượn
            exec("INSERT INTO fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note) "
               + "SELECT reader_id, id, DATEDIFF(return_date, due_date) * fine_per_day, DATE_ADD(return_date, INTERVAL 10 HOUR), "
               + "'he-thong', 'Thu trước khi có chức năng thu phí' FROM loans "
               + "WHERE return_date IS NOT NULL AND return_date > due_date");
        }

        // Sprint 3: nhật ký email đã gửi (chống gửi trùng, xem lại khi demo)
        exec("CREATE TABLE IF NOT EXISTS email_logs ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " to_email VARCHAR(150) NOT NULL,"
           + " subject VARCHAR(255) NOT NULL,"
           + " body TEXT NOT NULL,"
           + " kind VARCHAR(20) NOT NULL,"          // DUE_SOON | OVERDUE | READY | RESET | TEST
           + " reader_id INT NULL,"
           + " loan_ids VARCHAR(500) NULL,"          // các phiếu được nhắc trong email này, ví dụ 12,15
           + " status VARCHAR(10) NOT NULL,"         // SENT | FAILED | LOGGED (chưa cấu hình SMTP)
           + " error VARCHAR(255) NULL,"
           + " created_at DATETIME NOT NULL)");

        // Sprint 3: quên mật khẩu (lưu mã đã băm, dùng 1 lần, hết hạn sau 30 phút)
        exec("CREATE TABLE IF NOT EXISTS password_resets ("
           + " token_hash CHAR(64) PRIMARY KEY,"
           + " user_id INT NOT NULL,"
           + " expires_at DATETIME NOT NULL,"
           + " used TINYINT NOT NULL DEFAULT 0,"
           + " FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE)");

        // Sprint 3: nhật ký thao tác
        exec("CREATE TABLE IF NOT EXISTS audit_logs ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " at DATETIME NOT NULL,"
           + " username VARCHAR(150) NOT NULL,"
           + " action VARCHAR(100) NOT NULL,"
           + " detail VARCHAR(500) NOT NULL)");

        upgradeSprint4();
    }

    /**
     * Sprint 4: tác giả, nhà xuất bản và đánh giá thành bảng riêng.
     * Chạy lại nhiều lần vẫn an toàn: bước nào xong rồi thì bỏ qua.
     */
    private void upgradeSprint4() {
        exec("CREATE TABLE IF NOT EXISTS publishers ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " name VARCHAR(150) NOT NULL UNIQUE,"
           + " address VARCHAR(255), phone VARCHAR(20), email VARCHAR(150), website VARCHAR(255))");
        exec("CREATE TABLE IF NOT EXISTS authors ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " name VARCHAR(150) NOT NULL UNIQUE,"
           + " nationality VARCHAR(60), bio TEXT)");
        exec("CREATE TABLE IF NOT EXISTS book_authors ("
           + " book_id INT NOT NULL, author_id INT NOT NULL, position INT NOT NULL DEFAULT 1,"
           + " PRIMARY KEY (book_id, author_id),"
           + " FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE,"
           + " FOREIGN KEY (author_id) REFERENCES authors(id))");
        exec("CREATE TABLE IF NOT EXISTS reviews ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " book_id INT NOT NULL, reader_id INT NOT NULL, stars INT NOT NULL,"
           + " comment VARCHAR(1000), created_at DATETIME NOT NULL, hidden TINYINT NOT NULL DEFAULT 0,"
           + " UNIQUE KEY uq_review_book_reader (book_id, reader_id),"
           + " FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE,"
           + " FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE)");

        // books.publisher (chữ) -> publishers + books.publisher_id (khóa ngoại)
        if (!columnExists("books", "publisher_id")) {
            exec("ALTER TABLE books ADD COLUMN publisher_id INT NULL");
            exec("ALTER TABLE books ADD FOREIGN KEY (publisher_id) REFERENCES publishers(id)");
        }
        if (columnExists("books", "publisher")) {
            exec("INSERT IGNORE INTO publishers (name) SELECT DISTINCT TRIM(publisher) FROM books "
               + "WHERE publisher IS NOT NULL AND TRIM(publisher) <> ''");
            exec("UPDATE books b JOIN publishers p ON p.name = TRIM(b.publisher) SET b.publisher_id = p.id WHERE b.publisher_id IS NULL");
            exec("ALTER TABLE books DROP COLUMN publisher");
        }

        // books.author (chữ, nhiều tên cách nhau dấu phẩy) -> authors + book_authors
        if (columnExists("books", "author")) {
            try (PreparedStatement st = connection.prepareStatement("SELECT id, author FROM books");
                 ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    long bookId = rs.getLong(1);
                    int position = 1;
                    for (String name : AuthorDAO.splitNames(rs.getString(2))) {
                        long authorId = authorId(name);
                        try (PreparedStatement link = connection.prepareStatement(
                                "INSERT IGNORE INTO book_authors (book_id, author_id, position) VALUES (?, ?, ?)")) {
                            link.setLong(1, bookId);
                            link.setLong(2, authorId);
                            link.setInt(3, position++);
                            link.executeUpdate();
                        }
                    }
                }
            } catch (SQLException e) {
                throw new DataException(e);
            }
            exec("ALTER TABLE books DROP COLUMN author");
        }

        // Điểm sao giờ tính từ bảng reviews, không gõ tay nữa
        if (columnExists("books", "rating")) exec("ALTER TABLE books DROP COLUMN rating");

        // US-15: tên file ảnh bìa đã tải lên
        addColumn("books", "cover_url", "VARCHAR(255) NULL");

        upgradeSprint5();
    }

    /** Sprint 5: thông tin chi tiết cho độc giả, nhân viên, sách, bản sao, phiếu mượn. */
    private void upgradeSprint5() {
        addColumn("readers", "student_code", "VARCHAR(20) NULL UNIQUE");
        addColumn("readers", "gender", "VARCHAR(5) NULL");
        addColumn("readers", "birth_date", "DATE NULL");
        addColumn("readers", "address", "VARCHAR(255) NULL");

        boolean newStaffCode = !columnExists("users", "staff_code");
        addColumn("users", "staff_code", "VARCHAR(20) NULL UNIQUE");
        addColumn("users", "email", "VARCHAR(150) NULL UNIQUE");
        addColumn("users", "phone", "VARCHAR(20) NULL");
        addColumn("users", "gender", "VARCHAR(5) NULL");
        addColumn("users", "birth_date", "DATE NULL");
        addColumn("users", "position", "VARCHAR(60) NULL");
        addColumn("users", "created_at", "DATETIME NULL");
        addColumn("users", "last_login_at", "DATETIME NULL");
        if (newStaffCode) {
            // Nhân viên đã có: cấp mã NV theo id
            exec("UPDATE users SET staff_code = CONCAT('NV', LPAD(id, 4, '0')) WHERE role <> 'READER'");
            exec("UPDATE users SET created_at = NOW() WHERE created_at IS NULL");
        }

        addColumn("categories", "description", "VARCHAR(255) NULL");
        addColumn("authors", "birth_year", "INT NULL");
        addColumn("books", "language", "VARCHAR(30) NOT NULL DEFAULT 'Tiếng Việt'");
        if (!columnExists("book_copies", "acquired_date")) {
            addColumn("book_copies", "acquired_date", "DATE NULL");
            exec("UPDATE book_copies c JOIN books b ON b.id = c.book_id SET c.acquired_date = b.created_date");
        }
        addColumn("loans", "issued_by", "VARCHAR(150) NULL");
        addColumn("loans", "returned_by", "VARCHAR(150) NULL");
        // Lịch sử đặt trước: yêu cầu đã đóng được giữ lại thay vì xóa
        addColumn("reservations", "closed_date", "DATE NULL");
        addColumn("reservations", "closed_by", "VARCHAR(150) NULL");

        upgradeSprint6();
        // Sprint 7: mã vạch in trên bìa khi khác ISBN (mã hàng hóa 893... của sách Việt Nam)
        addColumn("books", "barcode", "VARCHAR(20) NULL UNIQUE");
    }

    /** Sprint 6: nhận phí bằng chuyển khoản VietQR, tự xác nhận qua webhook SePay. */
    private void upgradeSprint6() {
        addColumn("settings", "bank_bin", "VARCHAR(6) NULL");
        addColumn("settings", "bank_account", "VARCHAR(30) NULL");
        addColumn("settings", "bank_holder", "VARCHAR(100) NULL");
        addColumn("fine_payments", "method", "VARCHAR(10) NOT NULL DEFAULT 'CASH'");
        exec("CREATE TABLE IF NOT EXISTS payment_requests ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " code VARCHAR(20) NOT NULL UNIQUE,"
           + " reader_id INT NOT NULL,"
           + " amount INT NOT NULL,"
           + " loan_ids VARCHAR(500) NOT NULL,"
           + " status VARCHAR(10) NOT NULL DEFAULT 'PENDING',"
           + " created_at DATETIME NOT NULL,"
           + " created_by VARCHAR(150) NOT NULL,"
           + " paid_at DATETIME NULL,"
           + " paid_via VARCHAR(10) NULL,"
           + " confirmed_by VARCHAR(150) NULL,"
           + " bank_ref VARCHAR(100) NULL,"
           + " received_amount INT NOT NULL DEFAULT 0,"
           + " FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE)");
        exec("CREATE TABLE IF NOT EXISTS bank_transactions ("
           + " id INT AUTO_INCREMENT PRIMARY KEY,"
           + " sepay_id BIGINT NOT NULL UNIQUE,"
           + " gateway VARCHAR(50) NULL,"
           + " account_number VARCHAR(30) NULL,"
           + " amount INT NOT NULL,"
           + " content VARCHAR(255) NULL,"
           + " reference_code VARCHAR(100) NULL,"
           + " received_at DATETIME NOT NULL,"
           + " matched_code VARCHAR(20) NULL,"
           + " result VARCHAR(255) NULL)");
    }

    /** Id tác giả theo tên; chưa có thì thêm mới. */
    private long authorId(String name) throws SQLException {
        try (PreparedStatement find = connection.prepareStatement("SELECT id FROM authors WHERE name = ?")) {
            find.setString(1, name);
            try (ResultSet rs = find.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        }
        try (PreparedStatement ins = connection.prepareStatement("INSERT INTO authors (name) VALUES (?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ins.setString(1, name);
            ins.executeUpdate();
            try (ResultSet keys = ins.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        }
    }

    private void addColumn(String table, String column, String definition) {
        if (!columnExists(table, column)) exec("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
    }

    private boolean tableExists(String table) {
        String sql = "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, table);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private boolean columnExists(String table, String column) {
        String sql = "SELECT COUNT(*) FROM information_schema.COLUMNS "
                   + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, table);
            st.setString(2, column);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void exec(String sql) {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
