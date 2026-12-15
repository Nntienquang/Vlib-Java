package com.vlib.dal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.PageResult;
import com.vlib.model.SessionUser;
import com.vlib.model.UserAccount;

/** Đăng nhập và quản lý tài khoản (bảng users). */
public class UserDAO extends DBContext {

    /**
     * Kiểm tra đăng nhập. Độc giả đăng nhập được bằng tên tài khoản, mã thẻ hoặc email.
     * Trả về null nếu sai; ném DataException nếu đúng mật khẩu nhưng tài khoản bị khóa.
     */
    public SessionUser login(String login, String password) {
        String sql = "SELECT u.username, u.full_name, u.role, u.reader_id, u.avatar_hue, u.status "
                   + "FROM users u LEFT JOIN readers r ON r.id = u.reader_id "
                   + "WHERE (u.username = ? OR r.code = ? OR r.email = ?) AND u.password_hash = ? LIMIT 1";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, login);
            st.setString(2, login);
            st.setString(3, login);
            st.setString(4, sha256(password));
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next()) return null;
                if ("LOCKED".equals(rs.getString("status")))
                    throw new DataException("Tài khoản đã bị khóa. Hãy liên hệ quản trị viên thư viện.");
                long rid = rs.getLong("reader_id");
                Long readerId = rs.wasNull() ? null : rid;
                return new SessionUser(rs.getString("username"), rs.getString("full_name"),
                        rs.getString("role"), readerId, rs.getInt("avatar_hue"));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tạo tài khoản đăng nhập cho độc giả mới. */
    public void insertReaderAccount(String username, String password, String fullName, long readerId) {
        String sql = "INSERT INTO users (username, password_hash, full_name, role, reader_id, avatar_hue) "
                   + "SELECT ?, ?, ?, 'READER', id, avatar_hue FROM readers WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, username);
            st.setString(2, sha256(password));
            st.setString(3, fullName);
            st.setLong(4, readerId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Sửa thẻ độc giả thì cập nhật họ tên; tên đăng nhập đang là email cũ thì đổi theo email mới. */
    public void syncReaderAccount(long readerId, String fullName, String oldEmail, String newEmail) {
        String sql = "UPDATE users SET full_name = ?, "
                   + "username = CASE WHEN username = ? THEN ? ELSE username END WHERE reader_id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, fullName);
            st.setString(2, oldEmail);
            st.setString(3, newEmail);
            st.setLong(4, readerId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tìm id tài khoản theo email của thẻ độc giả hoặc tên đăng nhập (dùng cho quên mật khẩu). */
    public Long findIdByEmail(String email) {
        String sql = "SELECT u.id FROM users u LEFT JOIN readers r ON r.id = u.reader_id "
                   + "WHERE (r.email = ? OR u.username = ?) AND u.status = 'ACTIVE' LIMIT 1";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, email);
            st.setString(2, email);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? rs.getLong(1) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /* ================= Quản lý người dùng (chỉ ADMIN) ================= */

    /** Tìm tài khoản theo tên đăng nhập / họ tên, lọc vai trò, phân trang. */
    public PageResult<UserAccount> search(String q, String role, int page, int size) {
        String key = q == null ? "" : q.trim();
        String r = role == null ? "" : role.trim();
        String like = "%" + key + "%";
        String from = " FROM users u LEFT JOIN readers rd ON rd.id = u.reader_id "
                    + "WHERE (? = '' OR u.role = ?) AND (? = '' OR u.username LIKE ? OR u.full_name LIKE ? OR rd.code LIKE ?)";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*)" + from)) {
                bind(st, r, key, like);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<UserAccount> list = new ArrayList<>();
            String sql = "SELECT u.*, rd.code AS reader_code" + from
                       + " ORDER BY FIELD(u.role, 'ADMIN', 'LIBRARIAN', 'READER'), u.id LIMIT ? OFFSET ?";
            try (PreparedStatement st = connection.prepareStatement(sql)) {
                bind(st, r, key, like);
                st.setInt(7, size);
                st.setInt(8, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) list.add(map(rs));
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void bind(PreparedStatement st, String role, String key, String like) throws SQLException {
        st.setString(1, role);
        st.setString(2, role);
        st.setString(3, key);
        st.setString(4, like);
        st.setString(5, like);
        st.setString(6, like);
    }

    public UserAccount getById(long id) {
        String sql = "SELECT u.*, rd.code AS reader_code FROM users u LEFT JOIN readers rd ON rd.id = u.reader_id WHERE u.id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số lượng tài khoản theo vai trò, để hiện trên các tab lọc. */
    public int countByRole(String role) {
        String sql = "SELECT COUNT(*) FROM users WHERE (? = '' OR role = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, role);
            st.setString(2, role);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số admin còn hoạt động (hệ thống phải luôn còn ít nhất 1). */
    public int countActiveAdmins() {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 'ACTIVE'");
             ResultSet rs = st.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tạo tài khoản thủ thư hoặc quản trị viên. Trả về id. */
    public long insertStaff(String username, String fullName, String role, String password) {
        String sql = "INSERT INTO users (username, password_hash, full_name, role, avatar_hue, status) VALUES (?, ?, ?, ?, ?, 'ACTIVE')";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            st.setString(1, username);
            st.setString(2, sha256(password));
            st.setString(3, fullName);
            st.setString(4, role);
            st.setInt(5, Math.floorMod(username.hashCode(), 360));
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new DataException("Tên đăng nhập " + username + " đã tồn tại.");
            throw new DataException(e);
        }
    }

    public boolean usernameExists(String username) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM users WHERE username = ?")) {
            st.setString(1, username);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Đọc lại tài khoản đang đăng nhập từ CSDL (AuthFilter gọi mỗi request).
     * Trả về null nếu tài khoản đã bị xóa hoặc bị khóa, để đẩy người đó ra ngay.
     */
    public SessionUser current(String username) {
        String sql = "SELECT username, full_name, role, reader_id, avatar_hue, status FROM users WHERE username = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, username);
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next() || "LOCKED".equals(rs.getString("status"))) return null;
                long rid = rs.getLong("reader_id");
                Long readerId = rs.wasNull() ? null : rid;
                return new SessionUser(rs.getString("username"), rs.getString("full_name"),
                        rs.getString("role"), readerId, rs.getInt("avatar_hue"));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void updateFullName(long id, String fullName) {
        update("UPDATE users SET full_name = ? WHERE id = ?", fullName, id);
    }

    /** Xóa tài khoản (chỉ dùng cho thủ thư / quản trị viên; mã đặt lại mật khẩu xóa theo nhờ ON DELETE CASCADE). */
    public void delete(long id) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void updateRole(long id, String role) {
        update("UPDATE users SET role = ? WHERE id = ?", role, id);
    }

    public void updateStatus(long id, String status) {
        update("UPDATE users SET status = ? WHERE id = ?", status, id);
    }

    public void resetPassword(long id, String newPassword) {
        update("UPDATE users SET password_hash = ? WHERE id = ?", sha256(newPassword), id);
    }

    /** Đổi mật khẩu của chính mình: chỉ thành công khi mật khẩu cũ đúng. */
    public boolean changePassword(String username, String oldPassword, String newPassword) {
        String sql = "UPDATE users SET password_hash = ? WHERE username = ? AND password_hash = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, sha256(newPassword));
            st.setString(2, username);
            st.setString(3, sha256(oldPassword));
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void update(String sql, String value, long id) {
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, value);
            st.setLong(2, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private UserAccount map(ResultSet rs) throws SQLException {
        UserAccount u = new UserAccount();
        u.setId(rs.getLong("id"));
        u.setUsername(rs.getString("username"));
        u.setFullName(rs.getString("full_name"));
        u.setRole(rs.getString("role"));
        u.setStatus(rs.getString("status"));
        long rid = rs.getLong("reader_id");
        u.setReaderId(rs.wasNull() ? null : rid);
        u.setReaderCode(rs.getString("reader_code"));
        u.setHue(rs.getInt("avatar_hue"));
        return u;
    }

    /** Băm mật khẩu SHA-256 (thư viện chuẩn của Java, không cần thêm jar). */
    public static String sha256(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
