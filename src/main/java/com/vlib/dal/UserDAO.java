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
     * Kiểm tra đăng nhập. Độc giả dùng tên tài khoản, mã thẻ, mã sinh viên hoặc email; nhân viên dùng tên đăng nhập hoặc email.
     * Trả về null nếu sai; ném DataException nếu đúng mật khẩu nhưng tài khoản bị khóa.
     */
    public SessionUser login(String login, String password) {
        String sql = "SELECT u.username, u.full_name, u.role, u.reader_id, u.avatar_hue, u.status "
                   + "FROM users u LEFT JOIN readers r ON r.id = u.reader_id "
                   + "WHERE (u.username = ? OR r.code = ? OR r.email = ? OR r.student_code = ? OR u.email = ?) "
                   + "AND u.password_hash = ? LIMIT 1";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            for (int i = 1; i <= 5; i++) st.setString(i, login);
            st.setString(6, sha256(password));
            try (ResultSet rs = st.executeQuery()) {
                if (!rs.next()) return null;
                if ("LOCKED".equals(rs.getString("status")))
                    throw new DataException("Tài khoản đã bị khóa. Hãy liên hệ quản trị viên thư viện.");
                long rid = rs.getLong("reader_id");
                Long readerId = rs.wasNull() ? null : rid;
                String username = rs.getString("username");
                try (PreparedStatement up = connection.prepareStatement("UPDATE users SET last_login_at = NOW() WHERE username = ?")) {
                    up.setString(1, username);
                    up.executeUpdate();
                }
                return new SessionUser(username, rs.getString("full_name"),
                        rs.getString("role"), readerId, rs.getInt("avatar_hue"));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tạo tài khoản đăng nhập cho độc giả mới. */
    public void insertReaderAccount(String username, String password, String fullName, long readerId) {
        String sql = "INSERT INTO users (username, password_hash, full_name, role, reader_id, avatar_hue, created_at) "
                   + "SELECT ?, ?, ?, 'READER', id, avatar_hue, NOW() FROM readers WHERE id = ?";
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
                   + "WHERE (r.email = ? OR u.email = ? OR u.username = ?) AND u.status = 'ACTIVE' LIMIT 1";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, email);
            st.setString(2, email);
            st.setString(3, email);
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
                    + "WHERE (? = '' OR u.role = ?) AND (? = '' OR u.username LIKE ? OR u.full_name LIKE ? OR rd.code LIKE ? "
                    + "OR u.staff_code LIKE ? OR u.email LIKE ? OR rd.email LIKE ? OR rd.student_code LIKE ?)";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*)" + from)) {
                bind(st, r, key, like);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<UserAccount> list = new ArrayList<>();
            String sql = "SELECT u.*, rd.code AS reader_code, rd.email AS reader_email, rd.phone AS reader_phone" + from
                       + " ORDER BY FIELD(u.role, 'ADMIN', 'LIBRARIAN', 'READER'), u.id LIMIT ? OFFSET ?";
            try (PreparedStatement st = connection.prepareStatement(sql)) {
                bind(st, r, key, like);
                st.setInt(11, size);
                st.setInt(12, PageResult.offset(page, size));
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
        for (int i = 6; i <= 10; i++) st.setString(i, like);
    }

    public UserAccount getByUsername(String username) {
        String sql = "SELECT u.*, rd.code AS reader_code, rd.email AS reader_email, rd.phone AS reader_phone "
                   + "FROM users u LEFT JOIN readers rd ON rd.id = u.reader_id WHERE u.username = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, username);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public UserAccount getById(long id) {
        String sql = "SELECT u.*, rd.code AS reader_code, rd.email AS reader_email, rd.phone AS reader_phone "
                   + "FROM users u LEFT JOIN readers rd ON rd.id = u.reader_id WHERE u.id = ?";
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

    /** Tạo tài khoản thủ thư hoặc quản trị viên, mã nhân viên NV0001 sinh theo id. Trả về id. */
    public long insertStaff(UserAccount a, String password) {
        String sql = "INSERT INTO users (username, password_hash, full_name, role, avatar_hue, status, email, phone, gender, birth_date, position, created_at) "
                   + "VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?, ?, ?, NOW())";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            st.setString(1, a.getUsername());
            st.setString(2, sha256(password));
            st.setString(3, a.getFullName());
            st.setString(4, a.getRole());
            st.setInt(5, Math.floorMod(a.getUsername().hashCode(), 360));
            bindProfile(st, 6, a);
            st.executeUpdate();
            long id;
            try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); id = keys.getLong(1); }
            update("UPDATE users SET staff_code = ? WHERE id = ?", String.format("NV%04d", id), id);
            return id;
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062 && e.getMessage() != null && e.getMessage().contains("email"))
                throw new DataException("Email " + a.getEmail() + " đã được dùng cho tài khoản khác.");
            if (e.getErrorCode() == 1062) throw new DataException("Tên đăng nhập " + a.getUsername() + " đã tồn tại.");
            throw new DataException(e);
        }
    }

    /** Sửa thông tin nhân viên: họ tên, email, điện thoại, giới tính, ngày sinh, chức vụ. */
    public void updateStaff(UserAccount a) {
        String sql = "UPDATE users SET full_name = ?, email = ?, phone = ?, gender = ?, birth_date = ?, position = ? WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, a.getFullName());
            bindProfile(st, 2, a);
            st.setLong(7, a.getId());
            st.executeUpdate();
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) throw new DataException("Email " + a.getEmail() + " đã được dùng cho tài khoản khác.");
            throw new DataException(e);
        }
    }

    /** email, phone, gender, birth_date, position từ vị trí i; ô trống lưu NULL. */
    private static void bindProfile(PreparedStatement st, int i, UserAccount a) throws SQLException {
        st.setString(i, blank(a.getEmail()));
        st.setString(i + 1, blank(a.getPhone()));
        st.setString(i + 2, blank(a.getGender()));
        if (blank(a.getBirthDate()) == null) st.setNull(i + 3, java.sql.Types.DATE);
        else st.setDate(i + 3, java.sql.Date.valueOf(a.getBirthDate().trim()));
        st.setString(i + 4, blank(a.getPosition()));
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    /** Email đã thuộc về nhân viên khác hoặc thẻ độc giả nào chưa (email dùng để lấy lại mật khẩu nên phải duy nhất). */
    public boolean emailUsed(String email, Long excludeUserId) {
        String sql = "SELECT (SELECT COUNT(*) FROM users WHERE email = ? AND id <> ?) + (SELECT COUNT(*) FROM readers WHERE email = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, email);
            st.setLong(2, excludeUserId == null ? -1 : excludeUserId);
            st.setString(3, email);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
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

    /** Xóa tài khoản (chỉ dùng cho thủ thư / quản trị viên; mã đặt lại mật khẩu xóa theo nhờ ON DELETE CASCADE). */
    public void delete(long id) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * "Dấu" mật khẩu hiện tại (16 ký tự đầu của mã băm). Lưu vào phiên lúc đăng nhập; mật khẩu đổi thì dấu đổi,
     * AuthFilter so sánh và đăng xuất các phiên cũ. Không phải mật khẩu, không dùng để đăng nhập được.
     */
    public String passwordStamp(String username) {
        try (PreparedStatement st = connection.prepareStatement("SELECT LEFT(password_hash, 16) FROM users WHERE username = ?")) {
            st.setString(1, username);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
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
        u.setStaffCode(rs.getString("staff_code"));
        boolean reader = "READER".equals(u.getRole());
        u.setEmail(reader ? rs.getString("reader_email") : rs.getString("email"));
        u.setPhone(reader ? rs.getString("reader_phone") : rs.getString("phone"));
        u.setGender(rs.getString("gender"));
        java.sql.Date bd = rs.getDate("birth_date");
        u.setBirthDate(bd == null ? "" : bd.toLocalDate().toString());
        u.setPosition(rs.getString("position"));
        java.sql.Timestamp c = rs.getTimestamp("created_at");
        u.setCreatedAt(c == null ? "" : com.vlib.service.Fmt.date(c.toLocalDateTime().toLocalDate()));
        java.sql.Timestamp l = rs.getTimestamp("last_login_at");
        u.setLastLoginAt(l == null ? "" : l.toLocalDateTime().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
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
