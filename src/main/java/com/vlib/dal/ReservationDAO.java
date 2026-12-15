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
        String sql = "SELECT * FROM reservations ORDER BY id";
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

    /** Hủy một yêu cầu đặt trước. Các vị trí phía sau tự lùi lên vì vị trí tính theo thứ tự id. */
    public void delete(long id) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM reservations WHERE id = ?")) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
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
