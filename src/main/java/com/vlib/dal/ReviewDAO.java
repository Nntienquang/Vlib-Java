package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.PageResult;
import com.vlib.model.Review;

/** Đánh giá sách: độc giả viết/sửa/xóa đánh giá của mình, thủ thư ẩn/hiện hoặc xóa. */
public class ReviewDAO extends DBContext {

    private static final String SELECT =
            "SELECT rv.*, b.title AS book_title, r.name AS reader_name, r.code AS reader_code FROM reviews rv "
          + "JOIN books b ON b.id = rv.book_id JOIN readers r ON r.id = rv.reader_id";

    /** Đánh giá của một đầu sách, mới nhất trước. includeHidden = false cho trang độc giả. */
    public List<Review> ofBook(long bookId, boolean includeHidden) {
        String sql = SELECT + " WHERE rv.book_id = ? AND (? = 1 OR rv.hidden = 0) ORDER BY rv.created_at DESC, rv.id DESC";
        List<Review> list = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, bookId);
            st.setInt(2, includeHidden ? 1 : 0);
            try (ResultSet rs = st.executeQuery()) { while (rs.next()) list.add(map(rs)); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    /** Đánh giá của một độc giả cho một sách (mỗi người chỉ 1 đánh giá / sách), null nếu chưa có. */
    public Review find(long bookId, long readerId) {
        try (PreparedStatement st = connection.prepareStatement(SELECT + " WHERE rv.book_id = ? AND rv.reader_id = ?")) {
            st.setLong(1, bookId);
            st.setLong(2, readerId);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public Review getById(long id) {
        try (PreparedStatement st = connection.prepareStatement(SELECT + " WHERE rv.id = ?")) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Độc giả đã từng mượn đầu sách này chưa (chỉ người đã mượn mới được đánh giá). */
    public boolean hasBorrowed(long readerId, long bookId) {
        String sql = "SELECT COUNT(*) FROM loans l JOIN book_copies bc ON bc.code = l.copy_code "
                   + "WHERE l.reader_id = ? AND bc.book_id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, readerId);
            st.setLong(2, bookId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Viết mới hoặc sửa đánh giá của mình. Khóa UNIQUE (book_id, reader_id) bảo đảm mỗi người 1 đánh giá:
     * INSERT ... ON DUPLICATE KEY UPDATE sửa dòng cũ thay vì báo lỗi trùng.
     */
    public void save(long bookId, long readerId, int stars, String comment) {
        String sql = "INSERT INTO reviews (book_id, reader_id, stars, comment, created_at) VALUES (?, ?, ?, ?, NOW()) "
                   + "ON DUPLICATE KEY UPDATE stars = VALUES(stars), comment = VALUES(comment), created_at = NOW()";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, bookId);
            st.setLong(2, readerId);
            st.setInt(3, stars);
            st.setString(4, comment);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Độc giả xóa đánh giá của chính mình. */
    public int deleteOwn(long bookId, long readerId) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM reviews WHERE book_id = ? AND reader_id = ?")) {
            st.setLong(1, bookId);
            st.setLong(2, readerId);
            return st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Danh sách cho thủ thư: lọc theo từ khóa, số sao, trạng thái (VISIBLE | HIDDEN | ""), có phân trang. */
    public PageResult<Review> search(String q, Integer stars, String status, int page, int size) {
        String key = q == null ? "" : q.trim();
        String st_ = status == null ? "" : status;
        String where = " WHERE (? = '' OR b.title LIKE ? OR r.name LIKE ? OR r.code LIKE ? OR rv.comment LIKE ?)"
                     + " AND (? = 0 OR rv.stars = ?)"
                     + " AND (? = '' OR (? = 'HIDDEN' AND rv.hidden = 1) OR (? = 'VISIBLE' AND rv.hidden = 0))";
        String from = " FROM reviews rv JOIN books b ON b.id = rv.book_id JOIN readers r ON r.id = rv.reader_id";
        try {
            long total;
            try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*)" + from + where)) {
                bind(ps, key, stars, st_);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Review> list = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(SELECT + where + " ORDER BY rv.created_at DESC, rv.id DESC LIMIT ? OFFSET ?")) {
                int i = bind(ps, key, stars, st_);
                ps.setInt(i++, size);
                ps.setInt(i, PageResult.offset(page, size));
                try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(map(rs)); }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void setHidden(long id, boolean hidden) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE reviews SET hidden = ? WHERE id = ?")) {
            st.setInt(1, hidden ? 1 : 0);
            st.setLong(2, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void delete(long id) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM reviews WHERE id = ?")) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private int bind(PreparedStatement st, String key, Integer stars, String status) throws SQLException {
        String like = "%" + key + "%";
        st.setString(1, key);
        for (int i = 2; i <= 5; i++) st.setString(i, like);
        int s = stars == null ? 0 : stars;
        st.setInt(6, s);
        st.setInt(7, s);
        st.setString(8, status);
        st.setString(9, status);
        st.setString(10, status);
        return 11;
    }

    private Review map(ResultSet rs) throws SQLException {
        Review r = new Review();
        r.setId(rs.getLong("id"));
        r.setBookId(rs.getLong("book_id"));
        r.setBookTitle(rs.getString("book_title"));
        r.setReaderId(rs.getLong("reader_id"));
        r.setReaderName(rs.getString("reader_name"));
        r.setReaderCode(rs.getString("reader_code"));
        r.setStars(rs.getInt("stars"));
        r.setComment(rs.getString("comment"));
        Timestamp t = rs.getTimestamp("created_at");
        r.setCreatedAt(t == null ? null : t.toLocalDateTime());
        r.setHidden(rs.getInt("hidden") == 1);
        return r;
    }
}
