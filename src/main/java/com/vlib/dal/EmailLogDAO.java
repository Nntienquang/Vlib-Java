package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.vlib.model.EmailLog;
import com.vlib.model.PageResult;

/** Nhật ký email (bảng email_logs). */
public class EmailLogDAO extends DBContext {

    public void insert(EmailLog e) {
        String sql = "INSERT INTO email_logs (to_email, subject, body, kind, reader_id, loan_ids, status, error, created_at) "
                   + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW())";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, e.getTo());
            st.setString(2, e.getSubject());
            st.setString(3, e.getBody());
            st.setString(4, e.getKind());
            if (e.getReaderId() == null) st.setNull(5, Types.INTEGER); else st.setLong(5, e.getReaderId());
            st.setString(6, e.getLoanIds());
            st.setString(7, e.getStatus());
            st.setString(8, e.getError() == null ? null : e.getError().substring(0, Math.min(250, e.getError().length())));
            st.executeUpdate();
        } catch (SQLException ex) {
            throw new DataException(ex);
        }
    }

    /** Id các phiếu đã được nhắc (sắp hạn / quá hạn) trong ngày hôm nay, để không nhắc trùng. */
    public Set<Long> loansRemindedToday() {
        Set<Long> ids = new HashSet<>();
        String sql = "SELECT loan_ids FROM email_logs WHERE kind IN ('DUE_SOON', 'OVERDUE') AND status <> 'FAILED' "
                   + "AND DATE(created_at) = CURDATE() AND loan_ids IS NOT NULL";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                for (String s : rs.getString(1).split(",")) {
                    if (!s.isBlank()) ids.add(Long.parseLong(s.trim()));
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return ids;
    }

    public PageResult<EmailLog> search(String kind, int page, int size) {
        return search(kind, page, size, true);
    }

    /** includeReset = false: bỏ email đặt lại mật khẩu (thủ thư không được xem, chỉ quản trị viên). */
    public PageResult<EmailLog> search(String kind, int page, int size, boolean includeReset) {
        String k = kind == null ? "" : kind;
        String hide = includeReset ? "" : " AND kind <> 'RESET'";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM email_logs WHERE (? = '' OR kind = ?)" + hide)) {
                st.setString(1, k);
                st.setString(2, k);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<EmailLog> list = new ArrayList<>();
            try (PreparedStatement st = connection.prepareStatement(
                    "SELECT * FROM email_logs WHERE (? = '' OR kind = ?)" + hide + " ORDER BY id DESC LIMIT ? OFFSET ?")) {
                st.setString(1, k);
                st.setString(2, k);
                st.setInt(3, size);
                st.setInt(4, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) list.add(map(rs));
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public EmailLog getById(long id) {
        try (PreparedStatement st = connection.prepareStatement("SELECT * FROM email_logs WHERE id = ?")) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private EmailLog map(ResultSet rs) throws SQLException {
        EmailLog e = new EmailLog();
        e.setId(rs.getLong("id"));
        e.setTo(rs.getString("to_email"));
        e.setSubject(rs.getString("subject"));
        e.setBody(rs.getString("body"));
        e.setKind(rs.getString("kind"));
        long rid = rs.getLong("reader_id");
        e.setReaderId(rs.wasNull() ? null : rid);
        e.setLoanIds(rs.getString("loan_ids"));
        e.setStatus(rs.getString("status"));
        e.setError(rs.getString("error"));
        Timestamp t = rs.getTimestamp("created_at");
        e.setCreatedAt(t == null ? null : t.toLocalDateTime());
        return e;
    }
}
