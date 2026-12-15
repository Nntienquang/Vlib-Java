package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.PageResult;
import com.vlib.model.Publisher;

/** CRUD bảng publishers và tìm-hoặc-tạo nhà xuất bản theo tên khi lưu sách. */
public class PublisherDAO extends DBContext {

    /** Danh sách nhà xuất bản có lọc và phân trang, kèm số đầu sách của từng nhà. */
    public PageResult<Publisher> search(String q, int page, int size) {
        String key = q == null ? "" : q.trim();
        String where = " WHERE (? = '' OR p.name LIKE ? OR p.address LIKE ?)";
        String sql = "SELECT p.*, COUNT(b.id) AS book_count FROM publishers p "
                   + "LEFT JOIN books b ON b.publisher_id = p.id" + where
                   + " GROUP BY p.id, p.name, p.address, p.phone, p.email, p.website ORDER BY p.name, p.id LIMIT ? OFFSET ?";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM publishers p" + where)) {
                bind(st, key);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Publisher> list = new ArrayList<>();
            try (PreparedStatement st = connection.prepareStatement(sql)) {
                int i = bind(st, key);
                st.setInt(i++, size);
                st.setInt(i, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) list.add(map(rs));
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public List<String> allNames() {
        List<String> names = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement("SELECT name FROM publishers ORDER BY name");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) names.add(rs.getString(1));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return names;
    }

    public Publisher getById(long id) {
        String sql = "SELECT p.*, (SELECT COUNT(*) FROM books b WHERE b.publisher_id = p.id) AS book_count "
                   + "FROM publishers p WHERE p.id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public boolean nameExists(String name, Long excludeId) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM publishers WHERE name = ? AND id <> ?")) {
            st.setString(1, name);
            st.setLong(2, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Id của nhà xuất bản có tên này; chưa có thì thêm mới. */
    public long findOrCreate(String name) {
        try (PreparedStatement st = connection.prepareStatement("SELECT id FROM publishers WHERE name = ?")) {
            st.setString(1, name);
            try (ResultSet rs = st.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        Publisher p = new Publisher();
        p.setName(name);
        return insert(p);
    }

    public long insert(Publisher p) {
        String sql = "INSERT INTO publishers (name, address, phone, email, website) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(st, p);
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void update(Publisher p) {
        String sql = "UPDATE publishers SET name = ?, address = ?, phone = ?, email = ?, website = ? WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            fill(st, p);
            st.setLong(6, p.getId());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Chỉ xóa nhà xuất bản không còn đầu sách nào. Trả về số dòng đã xóa. */
    public int deleteIfNoBooks(long id) {
        String sql = "DELETE FROM publishers WHERE id = ? AND NOT EXISTS (SELECT 1 FROM books b WHERE b.publisher_id = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            st.setLong(2, id);
            return st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private void fill(PreparedStatement st, Publisher p) throws SQLException {
        st.setString(1, p.getName());
        st.setString(2, p.getAddress());
        st.setString(3, p.getPhone());
        st.setString(4, p.getEmail());
        st.setString(5, p.getWebsite());
    }

    private int bind(PreparedStatement st, String key) throws SQLException {
        String like = "%" + key + "%";
        st.setString(1, key);
        st.setString(2, like);
        st.setString(3, like);
        return 4;
    }

    private Publisher map(ResultSet rs) throws SQLException {
        Publisher p = new Publisher();
        p.setId(rs.getLong("id"));
        p.setName(rs.getString("name"));
        p.setAddress(rs.getString("address"));
        p.setPhone(rs.getString("phone"));
        p.setEmail(rs.getString("email"));
        p.setWebsite(rs.getString("website"));
        p.setBookCount(rs.getInt("book_count"));
        return p;
    }
}
