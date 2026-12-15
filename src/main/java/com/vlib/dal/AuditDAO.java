package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.AuditLog;
import com.vlib.model.PageResult;

/** Nhật ký thao tác (bảng audit_logs). */
public class AuditDAO extends DBContext {

    public void insert(String username, String action, String detail) {
        String sql = "INSERT INTO audit_logs (at, username, action, detail) VALUES (NOW(), ?, ?, ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, username);
            st.setString(2, cut(action, 100));
            st.setString(3, cut(detail, 500));
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public PageResult<AuditLog> search(String q, String user, int page, int size) {
        String key = q == null ? "" : q.trim();
        String u = user == null ? "" : user.trim();
        String like = "%" + key + "%";
        String where = " FROM audit_logs WHERE (? = '' OR username = ?) AND (? = '' OR action LIKE ? OR detail LIKE ?)";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*)" + where)) {
                bind(st, u, key, like);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<AuditLog> list = new ArrayList<>();
            try (PreparedStatement st = connection.prepareStatement("SELECT *" + where + " ORDER BY id DESC LIMIT ? OFFSET ?")) {
                bind(st, u, key, like);
                st.setInt(6, size);
                st.setInt(7, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) {
                        AuditLog a = new AuditLog();
                        a.setId(rs.getLong("id"));
                        Timestamp t = rs.getTimestamp("at");
                        a.setAt(t == null ? null : t.toLocalDateTime());
                        a.setUsername(rs.getString("username"));
                        a.setAction(rs.getString("action"));
                        a.setDetail(rs.getString("detail"));
                        list.add(a);
                    }
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public List<String> users() {
        List<String> list = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement("SELECT DISTINCT username FROM audit_logs ORDER BY username");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) list.add(rs.getString(1));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    private void bind(PreparedStatement st, String u, String key, String like) throws SQLException {
        st.setString(1, u);
        st.setString(2, u);
        st.setString(3, key);
        st.setString(4, like);
        st.setString(5, like);
    }

    private static String cut(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
