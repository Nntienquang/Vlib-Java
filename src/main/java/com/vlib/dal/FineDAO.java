package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.FinePayment;

/** Phiếu thu phí trễ hạn / đền sách (bảng fine_payments). */
public class FineDAO extends DBContext {

    public void insert(long readerId, Long loanId, long amount, String collectedBy, String note) {
        insert(readerId, loanId, amount, collectedBy, note, "CASH");
    }

    /** method: CASH (tiền mặt tại quầy) | TRANSFER (chuyển khoản). */
    public void insert(long readerId, Long loanId, long amount, String collectedBy, String note, String method) {
        String sql = "INSERT INTO fine_payments (reader_id, loan_id, amount, paid_at, collected_by, note, method) VALUES (?, ?, ?, NOW(), ?, ?, ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, readerId);
            if (loanId == null) st.setNull(2, Types.INTEGER); else st.setLong(2, loanId);
            st.setLong(3, amount);
            st.setString(4, collectedBy);
            st.setString(5, note);
            st.setString(6, method);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Lịch sử nộp phí của một độc giả, mới nhất trước. */
    public List<FinePayment> byReader(long readerId) {
        return query("WHERE f.reader_id = ? ORDER BY f.paid_at DESC, f.id DESC", readerId);
    }

    private List<FinePayment> query(String tail, long param) {
        List<FinePayment> list = new ArrayList<>();
        String sql = "SELECT f.*, r.name AS r_name, r.code AS r_code, b.title AS b_title FROM fine_payments f "
                   + "JOIN readers r ON r.id = f.reader_id "
                   + "LEFT JOIN loans l ON l.id = f.loan_id LEFT JOIN book_copies bc ON bc.code = l.copy_code "
                   + "LEFT JOIN books b ON b.id = bc.book_id " + tail;
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, param);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    FinePayment f = new FinePayment();
                    f.setId(rs.getLong("id"));
                    f.setReaderId(rs.getLong("reader_id"));
                    f.setReaderName(rs.getString("r_name"));
                    f.setReaderCode(rs.getString("r_code"));
                    long lid = rs.getLong("loan_id");
                    f.setLoanId(rs.wasNull() ? null : lid);
                    f.setBookTitle(rs.getString("b_title"));
                    f.setAmount(rs.getLong("amount"));
                    Timestamp t = rs.getTimestamp("paid_at");
                    f.setPaidAt(t == null ? null : t.toLocalDateTime());
                    f.setCollectedBy(rs.getString("collected_by"));
                    f.setNote(rs.getString("note"));
                    f.setMethod(rs.getString("method"));
                    list.add(f);
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    /** Tổng tiền đã thu trong khoảng ngày (cho báo cáo). */
    public long totalBetween(LocalDate from, LocalDate to) {
        String sql = "SELECT COALESCE(SUM(amount), 0) FROM fine_payments WHERE DATE(paid_at) BETWEEN ? AND ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setDate(1, java.sql.Date.valueOf(from));
            st.setDate(2, java.sql.Date.valueOf(to));
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
