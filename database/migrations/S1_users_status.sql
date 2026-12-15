-- Sprint 1: thêm trạng thái tài khoản (khóa / mở khóa) cho trang Quản lý người dùng.
-- Ứng dụng tự chạy thay đổi này ở lần khởi động đầu (dal/SchemaDAO). File để tham khảo hoặc chạy tay.
-- Nếu chạy lại toàn bộ database/vlib.sql thì KHÔNG cần chạy file này.
USE vlib;
ALTER TABLE users ADD COLUMN status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE';
