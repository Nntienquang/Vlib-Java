-- =========================================================
-- Nâng cấp CSDL lên Sprint 5: thông tin chi tiết cho độc giả, nhân viên và danh mục.
-- KHÔNG BẮT BUỘC: ứng dụng tự thêm các cột này khi khởi động (SchemaDAO.upgradeSprint5).
-- Chỉ chạy tay nếu muốn nâng cấp CSDL cũ mà không mở ứng dụng. Chạy 1 lần.
-- =========================================================
USE vlib;

-- Độc giả: mã sinh viên / mã cán bộ, giới tính, ngày sinh, địa chỉ
ALTER TABLE readers ADD COLUMN student_code VARCHAR(20) NULL UNIQUE,
                    ADD COLUMN gender VARCHAR(5) NULL,
                    ADD COLUMN birth_date DATE NULL,
                    ADD COLUMN address VARCHAR(255) NULL;

-- Nhân viên (thủ thư, quản trị): mã nhân viên, email, điện thoại, giới tính, ngày sinh, chức vụ
ALTER TABLE users ADD COLUMN staff_code VARCHAR(20) NULL UNIQUE,
                  ADD COLUMN email VARCHAR(150) NULL UNIQUE,
                  ADD COLUMN phone VARCHAR(20) NULL,
                  ADD COLUMN gender VARCHAR(5) NULL,
                  ADD COLUMN birth_date DATE NULL,
                  ADD COLUMN position VARCHAR(60) NULL,
                  ADD COLUMN created_at DATETIME NULL,
                  ADD COLUMN last_login_at DATETIME NULL;
UPDATE users SET staff_code = CONCAT('NV', LPAD(id, 4, '0')) WHERE role <> 'READER';
UPDATE users SET created_at = NOW() WHERE created_at IS NULL;

-- Danh mục
ALTER TABLE categories ADD COLUMN description VARCHAR(255) NULL;
ALTER TABLE authors ADD COLUMN birth_year INT NULL;
ALTER TABLE books ADD COLUMN language VARCHAR(30) NOT NULL DEFAULT 'Tiếng Việt';
ALTER TABLE book_copies ADD COLUMN acquired_date DATE NULL;
UPDATE book_copies c JOIN books b ON b.id = c.book_id SET c.acquired_date = b.created_date;

-- Phiếu mượn: ai cho mượn, ai nhận trả
ALTER TABLE loans ADD COLUMN issued_by VARCHAR(150) NULL,
                  ADD COLUMN returned_by VARCHAR(150) NULL;

-- Đặt trước: giữ lịch sử (FULFILLED | CANCELLED | EXPIRED) thay vì xóa dòng
ALTER TABLE reservations ADD COLUMN closed_date DATE NULL,
                         ADD COLUMN closed_by VARCHAR(150) NULL;
