-- Nâng cấp CSDL cho Sprint 2 và Sprint 3 (bản sao, phí, đặt trước, email, quên mật khẩu, nhật ký).
-- KHÔNG cần chạy tay: ứng dụng tự chạy các lệnh tương đương khi khởi động (lớp dal/SchemaDAO).
-- Chỉ chạy file này nếu muốn nâng cấp bằng MySQL Workbench. Chạy 2 lần sẽ báo lỗi "Duplicate column" ở các lệnh ALTER, bỏ qua được.
USE vlib;

ALTER TABLE book_copies  ADD COLUMN status VARCHAR(10) NOT NULL DEFAULT 'GOOD';
ALTER TABLE books        ADD COLUMN price INT NOT NULL DEFAULT 0;
ALTER TABLE loans        ADD COLUMN lost_fee INT NOT NULL DEFAULT 0;
ALTER TABLE reservations ADD COLUMN ready_date DATE NULL;

CREATE TABLE IF NOT EXISTS fine_payments (
  id INT AUTO_INCREMENT PRIMARY KEY, reader_id INT NOT NULL, loan_id INT NULL, amount INT NOT NULL,
  paid_at DATETIME NOT NULL, collected_by VARCHAR(150) NOT NULL, note VARCHAR(255),
  FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE,
  FOREIGN KEY (loan_id) REFERENCES loans(id) ON DELETE SET NULL);

-- Phí của phiếu đã trả trước khi có chức năng thu phí: coi như đã thu, để độc giả cũ không bị chặn mượn
INSERT INTO fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note)
SELECT reader_id, id, DATEDIFF(return_date, due_date) * fine_per_day, DATE_ADD(return_date, INTERVAL 10 HOUR), 'he-thong', 'Thu trước khi có chức năng thu phí'
FROM loans WHERE return_date IS NOT NULL AND return_date > due_date;

CREATE TABLE IF NOT EXISTS email_logs (
  id INT AUTO_INCREMENT PRIMARY KEY, to_email VARCHAR(150) NOT NULL, subject VARCHAR(255) NOT NULL, body TEXT NOT NULL,
  kind VARCHAR(20) NOT NULL, reader_id INT NULL, loan_ids VARCHAR(500) NULL, status VARCHAR(10) NOT NULL,
  error VARCHAR(255) NULL, created_at DATETIME NOT NULL);

CREATE TABLE IF NOT EXISTS password_resets (
  token_hash CHAR(64) PRIMARY KEY, user_id INT NOT NULL, expires_at DATETIME NOT NULL, used TINYINT NOT NULL DEFAULT 0,
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE);

CREATE TABLE IF NOT EXISTS audit_logs (
  id INT AUTO_INCREMENT PRIMARY KEY, at DATETIME NOT NULL, username VARCHAR(150) NOT NULL,
  action VARCHAR(100) NOT NULL, detail VARCHAR(500) NOT NULL);
