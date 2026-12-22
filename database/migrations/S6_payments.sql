-- Sprint 6: nộp phí chuyển khoản VietQR + tự xác nhận qua webhook SePay.
-- Ứng dụng tự chạy các lệnh này khi khởi động (SchemaDAO.upgradeSprint6); file để chạy tay nếu cần.
USE vlib;

ALTER TABLE settings ADD COLUMN bank_bin VARCHAR(6) NULL;
ALTER TABLE settings ADD COLUMN bank_account VARCHAR(30) NULL;
ALTER TABLE settings ADD COLUMN bank_holder VARCHAR(100) NULL;
ALTER TABLE fine_payments ADD COLUMN method VARCHAR(10) NOT NULL DEFAULT 'CASH';

CREATE TABLE IF NOT EXISTS payment_requests (
  id INT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(20) NOT NULL UNIQUE,
  reader_id INT NOT NULL,
  amount INT NOT NULL,
  loan_ids VARCHAR(500) NOT NULL,
  status VARCHAR(10) NOT NULL DEFAULT 'PENDING',
  created_at DATETIME NOT NULL,
  created_by VARCHAR(150) NOT NULL,
  paid_at DATETIME NULL,
  paid_via VARCHAR(10) NULL,
  confirmed_by VARCHAR(150) NULL,
  bank_ref VARCHAR(100) NULL,
  received_amount INT NOT NULL DEFAULT 0,
  FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS bank_transactions (
  id INT AUTO_INCREMENT PRIMARY KEY,
  sepay_id BIGINT NOT NULL UNIQUE,
  gateway VARCHAR(50) NULL,
  account_number VARCHAR(30) NULL,
  amount INT NOT NULL,
  content VARCHAR(255) NULL,
  reference_code VARCHAR(100) NULL,
  received_at DATETIME NOT NULL,
  matched_code VARCHAR(20) NULL,
  result VARCHAR(255) NULL
);
