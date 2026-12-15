package com.vlib.dal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Báo cáo theo khoảng ngày (US-47). Mỗi hàm là một câu SQL có GROUP BY / SUM,
 * tham số from, to luôn truyền qua dấu ? của PreparedStatement.
 */
public class ReportDAO extends DBContext {

    /** Các con số tổng hợp trong khoảng [from, to]. */
    public Map<String, Long> summary(LocalDate from, LocalDate to) {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("loans", scalar("SELECT COUNT(*) FROM loans WHERE borrow_date BETWEEN ? AND ?", from, to));
        m.put("returns", scalar("SELECT COUNT(*) FROM loans WHERE return_date BETWEEN ? AND ?", from, to));
        m.put("lateReturns", scalar("SELECT COUNT(*) FROM loans WHERE return_date BETWEEN ? AND ? AND return_date > due_date", from, to));
        m.put("fineIncurred", scalar("SELECT COALESCE(SUM(GREATEST(DATEDIFF(return_date, due_date), 0) * fine_per_day + lost_fee), 0) "
                + "FROM loans WHERE return_date BETWEEN ? AND ?", from, to));
        m.put("fineCollected", scalar("SELECT COALESCE(SUM(amount), 0) FROM fine_payments WHERE DATE(paid_at) BETWEEN ? AND ?", from, to));
        m.put("newReaders", scalar("SELECT COUNT(*) FROM readers WHERE join_date BETWEEN ? AND ?", from, to));
        m.put("activeReaders", scalar("SELECT COUNT(DISTINCT reader_id) FROM loans WHERE borrow_date BETWEEN ? AND ?", from, to));
        return m;
    }

    /** Sách được mượn nhiều nhất trong khoảng ngày. */
    public List<Map<String, Object>> topBooks(LocalDate from, LocalDate to, int limit) {
        String sql = "SELECT b.id, b.title, " + BookDAO.AUTHOR_SQL + " AS author, c.name AS category, COUNT(*) AS total FROM loans l "
                   + "JOIN book_copies bc ON bc.code = l.copy_code JOIN books b ON b.id = bc.book_id "
                   + "JOIN categories c ON c.slug = b.category "
                   + "WHERE l.borrow_date BETWEEN ? AND ? GROUP BY b.id, b.title, c.name "
                   + "ORDER BY total DESC, b.title LIMIT " + Math.max(1, Math.min(limit, 100));
        return rows(sql, from, to, "id", "title", "author", "category", "total");
    }

    /** Độc giả hay trễ hạn: số phiếu trả trễ hoặc đang quá hạn, tổng số ngày trễ. */
    public List<Map<String, Object>> lateReaders(LocalDate from, LocalDate to, int limit) {
        String sql = "SELECT r.id, r.code, r.name, COUNT(*) AS late_count, "
                   + " CAST(SUM(DATEDIFF(COALESCE(l.return_date, CURDATE()), l.due_date)) AS SIGNED) AS late_days "
                   + "FROM loans l JOIN readers r ON r.id = l.reader_id "
                   + "WHERE l.due_date BETWEEN ? AND ? AND COALESCE(l.return_date, CURDATE()) > l.due_date "
                   + "GROUP BY r.id, r.code, r.name ORDER BY late_count DESC, late_days DESC LIMIT " + Math.max(1, Math.min(limit, 100));
        return rows(sql, from, to, "id", "code", "name", "late_count", "late_days");
    }

    /** Lượt mượn theo chủ đề. */
    public List<Map<String, Object>> byCategory(LocalDate from, LocalDate to) {
        String sql = "SELECT c.name AS category, COUNT(*) AS total FROM loans l "
                   + "JOIN book_copies bc ON bc.code = l.copy_code JOIN books b ON b.id = bc.book_id "
                   + "JOIN categories c ON c.slug = b.category "
                   + "WHERE l.borrow_date BETWEEN ? AND ? GROUP BY c.name ORDER BY total DESC";
        return rows(sql, from, to, "category", "total");
    }

    /** Lượt mượn theo từng ngày (ngày không có lượt nào được thêm vào với giá trị 0). */
    public Map<LocalDate, Long> byDay(LocalDate from, LocalDate to) {
        Map<LocalDate, Long> m = new LinkedHashMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) m.put(d, 0L);
        String sql = "SELECT borrow_date, COUNT(*) FROM loans WHERE borrow_date BETWEEN ? AND ? GROUP BY borrow_date";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, Date.valueOf(from));
            st.setDate(2, Date.valueOf(to));
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) m.put(rs.getDate(1).toLocalDate(), rs.getLong(2));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return m;
    }

    private long scalar(String sql, LocalDate from, LocalDate to) {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, Date.valueOf(from));
            st.setDate(2, Date.valueOf(to));
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private List<Map<String, Object>> rows(String sql, LocalDate from, LocalDate to, String... cols) {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, Date.valueOf(from));
            st.setDate(2, Date.valueOf(to));
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    for (String c : cols) m.put(c, rs.getObject(c));
                    list.add(m);
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }
}
