package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;

/** Thống kê cho trang Tổng quan (dùng GROUP BY). */
public class StatsDAO extends DBContext {

    /** Số lượt mượn theo từng tháng trong 12 tháng gần nhất. Key: "T10", "T11"... */
    public Map<String, Integer> monthlyLoans() {
        Map<String, Integer> result = new LinkedHashMap<>();
        YearMonth now = YearMonth.now();
        for (int i = 11; i >= 0; i--) result.put(key(now.minusMonths(i)), 0);
        String sql = "SELECT YEAR(borrow_date) y, MONTH(borrow_date) m, COUNT(*) total FROM loans "
                   + "WHERE borrow_date >= ? GROUP BY YEAR(borrow_date), MONTH(borrow_date)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, java.sql.Date.valueOf(now.minusMonths(11).atDay(1)));
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    String k = key(YearMonth.of(rs.getInt("y"), rs.getInt("m")));
                    if (result.containsKey(k)) result.put(k, rs.getInt("total"));
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return result;
    }

    /**
     * So sánh cùng kỳ: số lượt mượn từ ngày 1 đến hôm nay của tháng này,
     * với cùng khoảng ngày của tháng trước. Trả về {thangNay, cungKyThangTruoc}.
     */
    public int[] samePeriodLoans() {
        java.time.LocalDate today = java.time.LocalDate.now();
        java.time.LocalDate start = today.withDayOfMonth(1);
        java.time.LocalDate prevStart = start.minusMonths(1);
        int day = Math.min(today.getDayOfMonth(), prevStart.lengthOfMonth());
        java.time.LocalDate prevEnd = prevStart.withDayOfMonth(day);
        String sql = "SELECT SUM(borrow_date BETWEEN ? AND ?), SUM(borrow_date BETWEEN ? AND ?) FROM loans";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, java.sql.Date.valueOf(start));
            st.setDate(2, java.sql.Date.valueOf(today));
            st.setDate(3, java.sql.Date.valueOf(prevStart));
            st.setDate(4, java.sql.Date.valueOf(prevEnd));
            try (ResultSet rs = st.executeQuery()) {
                rs.next();
                return new int[] {rs.getInt(1), rs.getInt(2)};
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private static String key(YearMonth ym) { return "T" + ym.getMonthValue(); }
}
