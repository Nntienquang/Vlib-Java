package com.vlib.dal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.Book;
import com.vlib.model.PageResult;

/** CRUD bảng books (giống CategoryDAO bài tuần 5–6). */
public class BookDAO extends DBContext {

    /**
     * Tên tác giả của sách b, nối bằng dấu phẩy theo thứ tự trên bìa (bảng book_authors).
     * Dùng làm cột "author" trong câu SELECT nên Book.getAuthor() và các trang JSP giữ nguyên.
     */
    public static final String AUTHOR_SQL =
            "(SELECT GROUP_CONCAT(a.name ORDER BY ba.position SEPARATOR ', ') FROM book_authors ba "
          + "JOIN authors a ON a.id = ba.author_id WHERE ba.book_id = b.id)";

    /** Các cột chung khi đọc sách: tên chủ đề, tên NXB, tác giả, điểm sao trung bình và số lượt đánh giá. */
    private static final String COLUMNS =
            "b.*, c.name AS category_name, p.name AS publisher, " + AUTHOR_SQL + " AS author, "
          + "(SELECT AVG(r.stars) FROM reviews r WHERE r.book_id = b.id AND r.hidden = 0) AS rating, "
          + "(SELECT COUNT(*) FROM reviews r WHERE r.book_id = b.id AND r.hidden = 0) AS rating_count";

    private static final String FROM =
            " FROM books b JOIN categories c ON c.slug = b.category LEFT JOIN publishers p ON p.id = b.publisher_id";

    public List<Book> getAll() {
        List<Book> list = new ArrayList<>();
        String sql = "SELECT " + COLUMNS + FROM + " ORDER BY b.id";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    public Book getById(long id) {
        String sql = "SELECT " + COLUMNS + FROM + " WHERE b.id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Thêm sách, trả về id vừa tạo. */
    public long insert(Book b) {
        String sql = "INSERT INTO books (isbn, title, category, publisher_id, publish_year, pages, "
                   + "description, shelf, cover_hue, cover_style, price, language, barcode, created_date) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,CURDATE())";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(st, b);
            st.setString(13, b.getBarcode());
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void update(Book b) {
        String sql = "UPDATE books SET isbn=?, title=?, category=?, publisher_id=?, publish_year=?, pages=?, "
                   + "description=?, shelf=?, cover_hue=?, cover_style=?, price=?, language=?, barcode=? WHERE id=?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            fill(st, b);
            st.setString(13, b.getBarcode());
            st.setLong(14, b.getId());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Gán danh sách tác giả cho sách (bảng nối book_authors): xóa liên kết cũ rồi thêm lại theo thứ tự.
     * Hai bước trong một transaction để không bao giờ còn sách "mất" tác giả giữa chừng.
     */
    public void setAuthors(long bookId, List<Long> authorIds) {
        try {
            connection.setAutoCommit(false);
            try (PreparedStatement del = connection.prepareStatement("DELETE FROM book_authors WHERE book_id = ?")) {
                del.setLong(1, bookId);
                del.executeUpdate();
            }
            try (PreparedStatement ins = connection.prepareStatement(
                    "INSERT INTO book_authors (book_id, author_id, position) VALUES (?, ?, ?)")) {
                int position = 1;
                for (Long authorId : authorIds) {
                    ins.setLong(1, bookId);
                    ins.setLong(2, authorId);
                    ins.setInt(3, position++);
                    ins.executeUpdate();
                }
            }
            connection.commit();
        } catch (SQLException e) {
            try { connection.rollback(); } catch (SQLException ignored) { }
            throw new DataException(e);
        } finally {
            try { connection.setAutoCommit(true); } catch (SQLException ignored) { }
        }
    }

    /** Ghi tên file ảnh bìa (null = bỏ ảnh, quay về bìa CSS). */
    public void setCover(long bookId, String coverUrl) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE books SET cover_url = ? WHERE id = ?")) {
            st.setString(1, coverUrl);
            st.setLong(2, bookId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số phiếu mượn (cả đã trả) của mọi bản sao thuộc đầu sách. Có lịch sử thì không xóa đầu sách. */
    public int countLoans(long bookId) {
        String sql = "SELECT COUNT(*) FROM loans l JOIN book_copies bc ON bc.code = l.copy_code WHERE bc.book_id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, bookId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Xóa sách chưa từng được mượn: bản sao và đặt trước bị xóa theo (ON DELETE CASCADE). */
    public void delete(long id) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM books WHERE id = ?")) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /* ================= Tìm kiếm + phân trang bằng SQL ================= */

    /** Câu SELECT gốc: thêm tổng bản sao, số bản không ai mượn và số bản đang giữ cho người đặt trước. */
    private static final String BASE =
            "SELECT " + COLUMNS + ", "
          + " (SELECT COUNT(*) FROM book_copies bc WHERE bc.book_id = b.id AND bc.status IN ('GOOD','DAMAGED')) AS total_copies, "
          + " (SELECT COUNT(*) FROM book_copies bc WHERE bc.book_id = b.id AND bc.status = 'GOOD' AND NOT EXISTS "
          + "     (SELECT 1 FROM loans l WHERE l.copy_code = bc.code AND l.return_date IS NULL)) AS free_copies, "
          + " (SELECT COUNT(*) FROM reservations r WHERE r.book_id = b.id AND r.status = 'READY') AS held_copies "
          + FROM + " "
          + "WHERE (? = '' OR b.category = ?) "
          + "  AND (? = '' OR b.title LIKE ? OR b.isbn LIKE ? OR p.name LIKE ? "
          + "       OR EXISTS (SELECT 1 FROM book_authors ba JOIN authors a ON a.id = ba.author_id "
          + "                  WHERE ba.book_id = b.id AND a.name LIKE ?))";

    /**
     * Tìm sách theo từ khóa, chủ đề; chỉ lấy sách còn trên kệ nếu availableOnly.
     * sort: new | popular | title | year | relevant (mặc định theo mã).
     * Ví dụ SQL sinh ra: ... ORDER BY b.borrow_count DESC LIMIT 10 OFFSET 20
     */
    public PageResult<Book> search(String q, String cat, String sort, boolean availableOnly, int page, int size) {
        String key = q == null ? "" : q.trim();
        String category = cat == null ? "" : cat.trim();
        String like = "%" + key + "%";
        String where = " WHERE (? = 0 OR t.free_copies - t.held_copies > 0)";
        String order = switch (sort == null ? "" : sort) {
            case "new" -> "t.created_date DESC, t.id DESC";
            case "popular" -> "t.borrow_count DESC, t.id";
            case "title" -> "t.title, t.id";
            case "year" -> "t.publish_year DESC, t.id";
            default -> "t.id";
        };
        String countSql = "SELECT COUNT(*) FROM (" + BASE + ") t" + where;
        String pageSql = "SELECT * FROM (" + BASE + ") t" + where + " ORDER BY " + order + " LIMIT ? OFFSET ?";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement(countSql)) {
                int i = bindFilters(st, category, key, like);
                st.setInt(i, availableOnly ? 1 : 0);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Book> list = new ArrayList<>();
            try (PreparedStatement st = connection.prepareStatement(pageSql)) {
                int i = bindFilters(st, category, key, like);
                st.setInt(i++, availableOnly ? 1 : 0);
                st.setInt(i++, size);
                st.setInt(i, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        Book b = map(rs);
                        b.setTotalCopies(rs.getInt("total_copies"));
                        b.setAvailableCopies(Math.max(0, rs.getInt("free_copies") - rs.getInt("held_copies")));
                        list.add(b);
                    }
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Gán 7 tham số lọc của câu BASE (tìm theo tên, ISBN, nhà xuất bản, tác giả), trả về vị trí tham số tiếp theo. */
    private int bindFilters(PreparedStatement st, String category, String key, String like) throws SQLException {
        st.setString(1, category);
        st.setString(2, category);
        st.setString(3, key);
        st.setString(4, like);
        st.setString(5, like);
        st.setString(6, like);
        st.setString(7, like);
        return 8;
    }

    /** ISBN đã dùng cho sách khác chưa (excludeId = sách đang sửa, null khi thêm mới). */
    public boolean isbnExists(String isbn, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM books WHERE REPLACE(isbn, '-', '') = REPLACE(?, '-', '') AND id <> ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, isbn);
            st.setLong(2, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Mã vạch trên bìa đã dùng cho sách khác chưa (so cả với ISBN của sách khác). */
    public boolean barcodeExists(String code, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM books WHERE (barcode = ? OR REPLACE(isbn, '-', '') = ?) AND id <> ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, code);
            st.setString(2, code);
            st.setLong(3, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void fill(PreparedStatement st, Book b) throws SQLException {
        st.setString(1, b.getIsbn());
        st.setString(2, b.getTitle());
        st.setString(3, b.getCategory());
        if (b.getPublisherId() == null) st.setNull(4, java.sql.Types.INTEGER); else st.setLong(4, b.getPublisherId());
        st.setInt(5, b.getYear());
        st.setInt(6, b.getPages());
        st.setString(7, b.getDescription());
        st.setString(8, b.getShelf());
        st.setInt(9, b.getHue());
        st.setInt(10, b.getV());
        st.setInt(11, b.getPrice());
        st.setString(12, b.getLanguage() == null || b.getLanguage().isBlank() ? "Tiếng Việt" : b.getLanguage());
    }

    private Book map(ResultSet rs) throws SQLException {
        Book b = new Book();
        b.setId(rs.getLong("id"));
        b.setIsbn(rs.getString("isbn"));
        b.setBarcode(rs.getString("barcode"));
        b.setTitle(rs.getString("title"));
        b.setAuthor(rs.getString("author"));
        b.setCategory(rs.getString("category"));
        b.setCategoryName(rs.getString("category_name"));
        b.setPublisher(rs.getString("publisher"));
        long publisherId = rs.getLong("publisher_id");
        b.setPublisherId(rs.wasNull() ? null : publisherId);
        b.setYear(rs.getInt("publish_year"));
        b.setPages(rs.getInt("pages"));
        b.setDescription(rs.getString("description"));
        b.setShelf(rs.getString("shelf"));
        b.setHue(rs.getInt("cover_hue"));
        b.setV(rs.getInt("cover_style"));
        b.setRating(rs.getDouble("rating"));
        b.setRatingCount(rs.getInt("rating_count"));
        b.setBorrowCount(rs.getInt("borrow_count"));
        b.setPrice(rs.getInt("price"));
        b.setCoverUrl(rs.getString("cover_url"));
        b.setLanguage(rs.getString("language"));
        Date created = rs.getDate("created_date");
        b.setAddedOffset((int) ChronoUnit.DAYS.between(LocalDate.now(), created.toLocalDate()));
        return b;
    }
}
