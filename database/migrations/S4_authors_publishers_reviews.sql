-- =========================================================
-- Nâng cấp CSDL lên Sprint 4: tác giả, nhà xuất bản, đánh giá thành bảng riêng.
-- KHÔNG BẮT BUỘC: ứng dụng tự làm đúng các bước này khi khởi động (SchemaDAO.upgradeSprint4).
-- Chỉ chạy tay nếu muốn nâng cấp CSDL cũ mà không mở ứng dụng. Cần MySQL 8 (dùng WITH RECURSIVE).
-- Chạy 1 lần trên CSDL vlib bản Sprint 3 (bảng books còn cột author, publisher, rating).
-- =========================================================
USE vlib;

CREATE TABLE IF NOT EXISTS publishers (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(150) NOT NULL UNIQUE,
  address VARCHAR(255), phone VARCHAR(20), email VARCHAR(150), website VARCHAR(255)
);
CREATE TABLE IF NOT EXISTS authors (
  id INT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(150) NOT NULL UNIQUE,
  nationality VARCHAR(60), bio TEXT
);
CREATE TABLE IF NOT EXISTS book_authors (
  book_id INT NOT NULL, author_id INT NOT NULL, position INT NOT NULL DEFAULT 1,
  PRIMARY KEY (book_id, author_id),
  FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE,
  FOREIGN KEY (author_id) REFERENCES authors(id)
);
CREATE TABLE IF NOT EXISTS reviews (
  id INT AUTO_INCREMENT PRIMARY KEY,
  book_id INT NOT NULL, reader_id INT NOT NULL, stars INT NOT NULL,
  comment VARCHAR(1000), created_at DATETIME NOT NULL, hidden TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uq_review_book_reader (book_id, reader_id),
  FOREIGN KEY (book_id) REFERENCES books(id) ON DELETE CASCADE,
  FOREIGN KEY (reader_id) REFERENCES readers(id) ON DELETE CASCADE
);

-- 1. Nhà xuất bản: cột chữ books.publisher -> bảng publishers + khóa ngoại books.publisher_id
ALTER TABLE books ADD COLUMN publisher_id INT NULL;
ALTER TABLE books ADD FOREIGN KEY (publisher_id) REFERENCES publishers(id);
INSERT IGNORE INTO publishers (name)
  SELECT DISTINCT TRIM(publisher) FROM books WHERE publisher IS NOT NULL AND TRIM(publisher) <> '';
UPDATE books b JOIN publishers p ON p.name = TRIM(b.publisher) SET b.publisher_id = p.id;

-- 2. Tác giả: "A, B, C" trong books.author -> từng dòng (book_id, tên, thứ tự) bằng truy vấn đệ quy
INSERT IGNORE INTO authors (name)
WITH RECURSIVE parts (book_id, name, rest, position) AS (
  SELECT id, TRIM(SUBSTRING_INDEX(author, ',', 1)),
         IF(LOCATE(',', author) > 0, SUBSTRING(author, LOCATE(',', author) + 1), ''), 1
  FROM books
  UNION ALL
  SELECT book_id, TRIM(SUBSTRING_INDEX(rest, ',', 1)),
         IF(LOCATE(',', rest) > 0, SUBSTRING(rest, LOCATE(',', rest) + 1), ''), position + 1
  FROM parts WHERE rest <> ''
)
SELECT DISTINCT name FROM parts WHERE name <> '';

INSERT IGNORE INTO book_authors (book_id, author_id, position)
WITH RECURSIVE parts (book_id, name, rest, position) AS (
  SELECT id, TRIM(SUBSTRING_INDEX(author, ',', 1)),
         IF(LOCATE(',', author) > 0, SUBSTRING(author, LOCATE(',', author) + 1), ''), 1
  FROM books
  UNION ALL
  SELECT book_id, TRIM(SUBSTRING_INDEX(rest, ',', 1)),
         IF(LOCATE(',', rest) > 0, SUBSTRING(rest, LOCATE(',', rest) + 1), ''), position + 1
  FROM parts WHERE rest <> ''
)
SELECT p.book_id, a.id, p.position FROM parts p JOIN authors a ON a.name = p.name WHERE p.name <> '';

-- 3. Bỏ các cột cũ (dữ liệu đã nằm ở bảng mới); điểm sao giờ tính từ bảng reviews
ALTER TABLE books DROP COLUMN publisher;
ALTER TABLE books DROP COLUMN author;
ALTER TABLE books DROP COLUMN rating;

-- 4. Ảnh bìa tải lên (US-15)
ALTER TABLE books ADD COLUMN cover_url VARCHAR(255) NULL;
