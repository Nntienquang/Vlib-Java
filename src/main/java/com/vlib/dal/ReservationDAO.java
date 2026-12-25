package com.vlib.dal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.vlib.model.Book;
import com.vlib.model.Reader;
import com.vlib.model.Reservation;
import com.vlib.service.Fmt;

/** Truy vấn bảng reservations (đặt trước sách). */
public class ReservationDAO extends DBContext {

    public List<Reservation> getAll(Map<Long, Reader> readers, Map<Long, Book> books) {
        List<Reservation> list = new ArrayList<>();
        // Chỉ nạp yêu cầu còn hiệu lực; lịch sử (đã nhận / hủy / hết hạn) đọc theo trang bằng search()
        String sql = "SELECT * FROM reservations WHERE status IN ('WAITING', 'READY') ORDER BY id";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Reader r = readers.get(rs.getLong("reader_id"));
                Book b = books.get(rs.getLong("book_id"));
                if (r == null || b == null) continue;
                Reservation x = new Reservation();
                x.setId(rs.getLong("id"));
                x.setReader(r);
                x.setBook(b);
                x.setCreatedDate(Fmt.date(rs.getDate("created_date").toLocalDate()));
                x.setStatus(rs.getString("status"));
                Date ready = rs.getDate("ready_date");
                x.setReadyOn(ready == null ? null : ready.toLocalDate());
                list.add(x);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    public void insert(long readerId, long bookId) {
        String sql = "INSERT INTO reservations (reader_id, book_id, created_date, status) VALUES (?, ?, CURDATE(), 'WAITING')";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, readerId);
            st.setLong(2, bookId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đăng ký mượn khi sách còn trên kệ: giữ sách ngay từ hôm nay (READY). Trả về id. */
    public long insertReady(long readerId, long bookId) {
        String sql = "INSERT INTO reservations (reader_id, book_id, created_date, status, ready_date) VALUES (?, ?, CURDATE(), 'READY', CURDATE())";
        try (PreparedStatement st = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            st.setLong(1, readerId);
            st.setLong(2, bookId);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Hủy một yêu cầu đặt trước. Các vị trí phía sau tự lùi lên vì vị trí tính theo thứ tự id. */
    public void delete(long id) {
        close(id, Reservation.CANCELLED, null);
    }

    /** Đóng yêu cầu (CANCELLED / EXPIRED / FULFILLED), giữ lại làm lịch sử. */
    public void close(long id, String status, String by) {
        try (PreparedStatement st = connection.prepareStatement(
                "UPDATE reservations SET status = ?, closed_date = CURDATE(), closed_by = ? WHERE id = ? AND status IN ('WAITING', 'READY')")) {
            st.setString(1, status);
            st.setString(2, by);
            st.setLong(3, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Trang quản lý đặt trước: lọc theo trạng thái (rỗng = tất cả), tìm theo tên / mã thẻ độc giả hoặc tên sách,
     * readerId khác null = chỉ của một độc giả. Mới nhất lên trước.
     */
    public com.vlib.model.PageResult<Reservation> search(String status, String q, Long readerId, int page, int size,
                                                         Map<Long, Reader> readers, Map<Long, Book> books) {
        String where = " FROM reservations x JOIN readers r ON r.id = x.reader_id JOIN books b ON b.id = x.book_id "
                     + "WHERE (? = '' OR x.status = ?) AND (? = '' OR r.name LIKE ? OR r.code LIKE ? OR b.title LIKE ?) "
                     + "AND (? = -1 OR x.reader_id = ?)";
        String st = status == null ? "" : status, k = q == null ? "" : q.trim(), like = "%" + k + "%";
        long rid = readerId == null ? -1 : readerId;
        try {
            long total;
            try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*)" + where)) {
                bind(ps, st, k, like, rid);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Reservation> list = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement("SELECT x.*" + where + " ORDER BY x.id DESC LIMIT ? OFFSET ?")) {
                bind(ps, st, k, like, rid);
                ps.setInt(9, size);
                ps.setInt(10, com.vlib.model.PageResult.offset(page, size));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Reservation x = map(rs, readers, books);
                        if (x != null) list.add(x);
                    }
                }
            }
            return new com.vlib.model.PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số yêu cầu theo từng trạng thái (cho các tab). */
    public Map<String, Long> countByStatus() {
        Map<String, Long> m = new java.util.HashMap<>();
        try (PreparedStatement ps = connection.prepareStatement("SELECT status, COUNT(*) FROM reservations GROUP BY status");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) m.put(rs.getString(1), rs.getLong(2));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return m;
    }

    private static void bind(PreparedStatement ps, String st, String k, String like, long rid) throws SQLException {
        ps.setString(1, st);
        ps.setString(2, st);
        ps.setString(3, k);
        ps.setString(4, like);
        ps.setString(5, like);
        ps.setString(6, like);
        ps.setLong(7, rid);
        ps.setLong(8, rid);
    }

    private static Reservation map(ResultSet rs, Map<Long, Reader> readers, Map<Long, Book> books) throws SQLException {
        Reader r = readers.get(rs.getLong("reader_id"));
        Book b = books.get(rs.getLong("book_id"));
        if (r == null || b == null) return null;
        Reservation x = new Reservation();
        x.setId(rs.getLong("id"));
        x.setReader(r);
        x.setBook(b);
        x.setCreatedDate(Fmt.date(rs.getDate("created_date").toLocalDate()));
        x.setStatus(rs.getString("status"));
        Date ready = rs.getDate("ready_date");
        x.setReadyOn(ready == null ? null : ready.toLocalDate());
        Date closed = rs.getDate("closed_date");
        x.setClosedDate(closed == null ? "" : Fmt.date(closed.toLocalDate()));
        x.setClosedBy(rs.getString("closed_by"));
        return x;
    }

    /** Người đứng đầu hàng chờ của đầu sách chuyển sang READY (sách được giữ từ hôm nay). Trả về id hoặc null. */
    public Long promoteNext(long bookId) {
        try {
            Long id = null;
            try (PreparedStatement q = connection.prepareStatement(
                    "SELECT id FROM reservations WHERE book_id = ? AND status = 'WAITING' ORDER BY id LIMIT 1")) {
                q.setLong(1, bookId);
                try (ResultSet rs = q.executeQuery()) { if (rs.next()) id = rs.getLong(1); }
            }
            if (id != null) {
                try (PreparedStatement up = connection.prepareStatement(
                        "UPDATE reservations SET status = 'READY', ready_date = CURDATE() WHERE id = ?")) {
                    up.setLong(1, id);
                    up.executeUpdate();
                }
            }
            return id;
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Các yêu cầu READY đã giữ quá holdDays ngày mà độc giả chưa đến lấy: trả về {id, book_id}. */
    public List<long[]> expiredHolds(int holdDays) {
        List<long[]> list = new ArrayList<>();
        String sql = "SELECT id, book_id FROM reservations WHERE status = 'READY' "
                   + "AND COALESCE(ready_date, created_date) < DATE_SUB(CURDATE(), INTERVAL ? DAY)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setInt(1, holdDays);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) list.add(new long[] { rs.getLong(1), rs.getLong(2) });
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }
}
