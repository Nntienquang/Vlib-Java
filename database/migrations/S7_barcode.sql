-- Sprint 7: mã vạch in trên bìa khi khác ISBN (vd mã hàng hóa 893... của sách Việt Nam).
-- Ứng dụng tự thêm cột khi khởi động (SchemaDAO); file để chạy tay nếu cần.
USE vlib;
ALTER TABLE books ADD COLUMN barcode VARCHAR(20) NULL UNIQUE;
