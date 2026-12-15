package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.PageResult;
import com.vlib.model.Reader;
import com.vlib.service.Fmt;

/** CRUD bảng readers (thẻ độc giả). */
public class ReaderDAO extends DBContext {

    public List<Reader> getAll() {
        List<Reader> list = new ArrayList<>();
        String sql = "SELECT * FROM readers ORDER BY id";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    /**
     * Tìm độc giả theo tên / mã thẻ / email, lọc trạng thái, phân trang bằng SQL.
     * Kèm số sách đang mượn và số sách quá hạn của từng người (truy vấn con).
     */
    public PageResult<Reader> search(String q, String status, int page, int size) {
        String key = q == null ? "" : q.trim();
        String st = status == null ? "" : status.trim();
        String like = "%" + key + "%";
        String where = " FROM readers r WHERE (? = '' OR r.status = ?) AND (? = '' OR r.name LIKE ? OR r.code LIKE ? OR r.email LIKE ? OR r.student_code LIKE ? OR r.phone LIKE ?)";
        String cols = "SELECT r.*, "
                + "(SELECT COUNT(*) FROM loans l WHERE l.reader_id = r.id AND l.return_date IS NULL) AS active_loans, "
                + "(SELECT COUNT(*) FROM loans l WHERE l.reader_id = r.id AND l.return_date IS NULL AND l.due_date < CURDATE()) AS overdue_loans";
        try {
            long total;
            try (PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*)" + where)) {
                bind(ps, st, key, like);
                try (ResultSet rs = ps.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Reader> list = new ArrayList<>();
            try (PreparedStatement ps = connection.prepareStatement(cols + where + " ORDER BY r.id DESC LIMIT ? OFFSET ?")) {
                bind(ps, st, key, like);
                ps.setInt(9, size);
                ps.setInt(10, PageResult.offset(page, size));
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Reader r = map(rs);
                        r.setActiveLoans(rs.getInt("active_loans"));
                        r.setOverdueLoans(rs.getInt("overdue_loans"));
                        list.add(r);
                    }
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void bind(PreparedStatement ps, String status, String key, String like) throws SQLException {
        ps.setString(1, status);
        ps.setString(2, status);
        ps.setString(3, key);
        ps.setString(4, like);
        ps.setString(5, like);
        ps.setString(6, like);
        ps.setString(7, like);
        ps.setString(8, like);
    }

    /** Mã sinh viên / cán bộ đã được dùng cho thẻ khác chưa. */
    public boolean studentCodeExists(String studentCode, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM readers WHERE student_code = ? AND id <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, studentCode);
            ps.setLong(2, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Email đã được dùng cho thẻ khác chưa. */
    public boolean emailExists(String email, Long excludeId) {
        String sql = "SELECT COUNT(*) FROM readers WHERE email = ? AND id <> ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email == null ? "" : email.trim());
            ps.setLong(2, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = ps.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private Reader map(ResultSet rs) throws SQLException {
        Reader r = new Reader();
        r.setId(rs.getLong("id"));
        r.setCode(rs.getString("code"));
        r.setStudentCode(rs.getString("student_code"));
        r.setName(rs.getString("name"));
        r.setGender(rs.getString("gender"));
        java.sql.Date bd = rs.getDate("birth_date");
        r.setBirthDate(bd == null ? "" : bd.toLocalDate().toString());
        r.setAddress(rs.getString("address"));
        r.setEmail(rs.getString("email"));
        r.setPhone(rs.getString("phone"));
        r.setType(rs.getString("type"));
        r.setFaculty(rs.getString("faculty"));
        r.setClassName(rs.getString("class_name"));
        r.setJoinDate(Fmt.date(rs.getDate("join_date").toLocalDate()));
        r.setExpiryDate(Fmt.date(rs.getDate("expiry_date").toLocalDate()));
        r.setStatus(rs.getString("status"));
        r.setHue(rs.getInt("avatar_hue"));
        return r;
    }

    /**
     * Cấp thẻ mới: thêm độc giả rồi sinh mã thẻ DG2026xxx theo id.
     * Hạn thẻ 4 năm. Trả về id vừa tạo.
     */
    public long insert(Reader r) {
        String sql = "INSERT INTO readers (code, name, email, phone, type, faculty, class_name, student_code, gender, birth_date, address, "
                   + "join_date, expiry_date, status, avatar_hue) "
                   + "VALUES ('TMP', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CURDATE(), DATE_ADD(CURDATE(), INTERVAL 4 YEAR), 'ACTIVE', 220)";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            st.setString(1, r.getName());
            st.setString(2, r.getEmail());
            st.setString(3, r.getPhone());
            st.setString(4, r.getType());
            st.setString(5, r.getFaculty());
            st.setString(6, r.getClassName());
            bindProfile(st, 7, r);
            st.executeUpdate();
            long id;
            try (ResultSet keys = st.getGeneratedKeys()) {
                keys.next();
                id = keys.getLong(1);
            }
            try (PreparedStatement up = connection.prepareStatement("UPDATE readers SET code = ?, avatar_hue = ? WHERE id = ?")) {
                up.setString(1, String.format("DG2026%03d", id));
                up.setInt(2, (int) (id * 47 % 360));
                up.setLong(3, id);
                up.executeUpdate();
            }
            return id;
        } catch (SQLException e) {
            throw duplicate(e, r);
        }
    }

    /** Gán 4 cột Sprint 5 (mã SV, giới tính, ngày sinh, địa chỉ) bắt đầu từ vị trí i. Ô trống lưu NULL. */
    private static void bindProfile(PreparedStatement st, int i, Reader r) throws SQLException {
        st.setString(i, blank(r.getStudentCode()));
        st.setString(i + 1, blank(r.getGender()));
        if (blank(r.getBirthDate()) == null) st.setNull(i + 2, java.sql.Types.DATE);
        else st.setDate(i + 2, java.sql.Date.valueOf(r.getBirthDate()));
        st.setString(i + 3, blank(r.getAddress()));
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private static DataException duplicate(SQLException e, Reader r) {
        if (e.getErrorCode() != 1062) return new DataException(e);
        if (e.getMessage() != null && e.getMessage().contains("student_code"))
            return new DataException("Mã " + r.getStudentCode() + " đã được dùng cho một thẻ khác.");
        return new DataException("Email " + r.getEmail() + " đã được dùng cho một thẻ khác.");
    }

    public void updateStatus(long id, String status) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE readers SET status = ? WHERE id = ?")) {
            st.setString(1, status);
            st.setLong(2, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public Reader getById(long id) {
        try (PreparedStatement st = connection.prepareStatement("SELECT * FROM readers WHERE id = ?")) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Sửa thông tin độc giả. Mã thẻ, ngày cấp, hạn thẻ không sửa ở đây. */
    public void update(Reader r) {
        String sql = "UPDATE readers SET name = ?, email = ?, phone = ?, type = ?, faculty = ?, class_name = ?, "
                   + "student_code = ?, gender = ?, birth_date = ?, address = ? WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, r.getName());
            st.setString(2, r.getEmail());
            st.setString(3, r.getPhone());
            st.setString(4, r.getType());
            st.setString(5, r.getFaculty());
            st.setString(6, r.getClassName());
            bindProfile(st, 7, r);
            st.setLong(11, r.getId());
            st.executeUpdate();
        } catch (SQLException e) {
            throw duplicate(e, r);
        }
    }

    /**
     * Gia hạn thẻ thêm 1 năm: tính từ hôm nay nếu thẻ đã hết hạn, ngược lại từ ngày hết hạn cũ.
     * Thẻ đang EXPIRED trở lại ACTIVE; thẻ bị khóa vẫn giữ trạng thái khóa.
     */
    public void renewCard(long id) {
        String sql = "UPDATE readers SET expiry_date = DATE_ADD(GREATEST(expiry_date, CURDATE()), INTERVAL 1 YEAR), "
                   + "status = CASE WHEN status = 'EXPIRED' THEN 'ACTIVE' ELSE status END WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tổng số phiếu mượn (cả đã trả) của độc giả. */
    public int countLoans(long id) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM loans WHERE reader_id = ?")) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Xóa thẻ chưa từng mượn sách (tài khoản đăng nhập và đặt trước bị xóa theo nhờ ON DELETE CASCADE). */
    public int deleteIfNoLoans(long id) {
        String sql = "DELETE FROM readers WHERE id = ? AND NOT EXISTS (SELECT 1 FROM loans l WHERE l.reader_id = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            st.setLong(2, id);
            return st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Thẻ quá hạn sử dụng thì tự chuyển sang EXPIRED (gọi mỗi lần nạp dữ liệu). */
    public void expireOldCards() {
        String sql = "UPDATE readers SET status = 'EXPIRED' WHERE status = 'ACTIVE' AND expiry_date < CURDATE()";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
