package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Mã đặt lại mật khẩu (bảng password_resets). Chỉ lưu mã đã băm SHA-256, không lưu mã gốc. */
public class PasswordResetDAO extends DBContext {

    public void insert(String tokenHash, long userId, int minutes) {
        String sql = "INSERT INTO password_resets (token_hash, user_id, expires_at, used) "
                   + "VALUES (?, ?, DATE_ADD(NOW(), INTERVAL ? MINUTE), 0)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, tokenHash);
            st.setLong(2, userId);
            st.setInt(3, minutes);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Id tài khoản nếu mã còn hạn và chưa dùng, ngược lại null. */
    public Long validUser(String tokenHash) {
        String sql = "SELECT user_id FROM password_resets WHERE token_hash = ? AND used = 0 AND expires_at > NOW()";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, tokenHash);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? rs.getLong(1) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đánh dấu đã dùng. Trả về false nếu mã đã bị dùng trước đó (hai tab cùng bấm). */
    public boolean markUsed(String tokenHash) {
        try (PreparedStatement st = connection.prepareStatement(
                "UPDATE password_resets SET used = 1 WHERE token_hash = ? AND used = 0 AND expires_at > NOW()")) {
            st.setString(1, tokenHash);
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
