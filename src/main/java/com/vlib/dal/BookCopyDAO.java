package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.vlib.model.Book;
import com.vlib.model.BookCopy;

/** Truy vấn bảng book_copies (bản sao có mã QR). */
public class BookCopyDAO extends DBContext {

    /** Lấy tất cả bản sao, gắn với đối tượng Book tương ứng (books: id -> Book), kèm số lần đã mượn. */
    public List<BookCopy> getAll(Map<Long, Book> books) {
        List<BookCopy> list = new ArrayList<>();
        String sql = "SELECT bc.code, bc.book_id, bc.shelf, bc.status, bc.acquired_date, "
                   + " (SELECT COUNT(*) FROM loans l WHERE l.copy_code = bc.code) AS loan_count "
                   + "FROM book_copies bc ORDER BY bc.code";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Book b = books.get(rs.getLong("book_id"));
                if (b == null) continue;
                BookCopy c = new BookCopy(rs.getString("code"), b);
                c.setShelf(rs.getString("shelf"));
                c.setCondition(rs.getString("status"));
                c.setLoanCount(rs.getInt("loan_count"));
                java.sql.Date acq = rs.getDate("acquired_date");
                c.setAcquiredDate(acq == null ? "" : com.vlib.service.Fmt.date(acq.toLocalDate()));
                list.add(c);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    public void insert(String code, long bookId, String shelf) {
        String sql = "INSERT INTO book_copies (code, book_id, shelf, status, acquired_date) VALUES (?, ?, ?, 'GOOD', CURDATE())";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, code);
            st.setLong(2, bookId);
            st.setString(3, shelf);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đổi vị trí kệ cho mọi bản sao của một đầu sách. */
    public void updateShelf(long bookId, String shelf) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE book_copies SET shelf = ? WHERE book_id = ?")) {
            st.setString(1, shelf);
            st.setLong(2, bookId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đổi tình trạng vật lý: GOOD | DAMAGED | LOST | RETIRED. */
    public void updateCondition(String code, String condition) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE book_copies SET status = ? WHERE code = ?")) {
            st.setString(1, condition);
            st.setString(2, code);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số thứ tự lớn nhất đã dùng trong mã bản sao của một đầu sách (BK000105 -> 5). */
    public int maxIndex(long bookId) {
        String sql = "SELECT code FROM book_copies WHERE book_id = ?";
        int max = 0;
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, bookId);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    String code = rs.getString(1);
                    try { max = Math.max(max, Integer.parseInt(code.substring(code.length() - 2))); }
                    catch (RuntimeException ignored) { }
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return max;
    }

    /** Chỉ xóa bản sao chưa từng được mượn (điều kiện nằm ngay trong câu SQL). Trả về số dòng đã xóa. */
    public int deleteIfUnused(String code) {
        String sql = "DELETE FROM book_copies WHERE code = ? AND NOT EXISTS (SELECT 1 FROM loans l WHERE l.copy_code = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, code);
            st.setString(2, code);
            return st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
