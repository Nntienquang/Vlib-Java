package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import com.vlib.model.Author;
import com.vlib.model.PageResult;

/** CRUD bảng authors (giống bài CRUD Ô tô) và tìm-hoặc-tạo tác giả theo tên khi lưu sách. */
public class AuthorDAO extends DBContext {

    /** Danh sách tác giả có lọc theo tên và phân trang; kèm số đầu sách (LEFT JOIN + GROUP BY). */
    public PageResult<Author> search(String q, int page, int size) {
        String key = q == null ? "" : q.trim();
        String where = " WHERE (? = '' OR a.name LIKE ? OR a.nationality LIKE ?)";
        String sql = "SELECT a.*, COUNT(ba.book_id) AS book_count FROM authors a "
                   + "LEFT JOIN book_authors ba ON ba.author_id = a.id" + where
                   + " GROUP BY a.id, a.name, a.nationality, a.birth_year, a.bio ORDER BY a.name, a.id LIMIT ? OFFSET ?";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM authors a" + where)) {
                bind(st, key);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Author> list = new ArrayList<>();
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

    /** Tên mọi tác giả, dùng làm gợi ý khi gõ ở form sách. */
    public List<String> allNames() {
        List<String> names = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement("SELECT name FROM authors ORDER BY name");
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) names.add(rs.getString(1));
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return names;
    }

    public Author getById(long id) {
        String sql = "SELECT a.*, (SELECT COUNT(*) FROM book_authors ba WHERE ba.author_id = a.id) AS book_count "
                   + "FROM authors a WHERE a.id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? map(rs) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Tên đã dùng cho tác giả khác chưa (excludeId = tác giả đang sửa, null khi thêm mới). */
    public boolean nameExists(String name, Long excludeId) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM authors WHERE name = ? AND id <> ?")) {
            st.setString(1, name);
            st.setLong(2, excludeId == null ? -1 : excludeId);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Id của tác giả có tên này; chưa có thì thêm mới. Dùng khi lưu sách và nhập Excel. */
    public long findOrCreate(String name) {
        try (PreparedStatement st = connection.prepareStatement("SELECT id FROM authors WHERE name = ?")) {
            st.setString(1, name);
            try (ResultSet rs = st.executeQuery()) { if (rs.next()) return rs.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        Author a = new Author();
        a.setName(name);
        return insert(a);
    }

    public long insert(Author a) {
        String sql = "INSERT INTO authors (name, nationality, bio, birth_year) VALUES (?, ?, ?, ?)";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            st.setString(1, a.getName());
            st.setString(2, a.getNationality());
            st.setString(3, a.getBio());
            if (a.getBirthYear() == null) st.setNull(4, java.sql.Types.INTEGER); else st.setInt(4, a.getBirthYear());
            st.executeUpdate();
            try (ResultSet keys = st.getGeneratedKeys()) { keys.next(); return keys.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void update(Author a) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE authors SET name = ?, nationality = ?, bio = ?, birth_year = ? WHERE id = ?")) {
            st.setString(1, a.getName());
            st.setString(2, a.getNationality());
            st.setString(3, a.getBio());
            if (a.getBirthYear() == null) st.setNull(4, java.sql.Types.INTEGER); else st.setInt(4, a.getBirthYear());
            st.setLong(5, a.getId());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Chỉ xóa tác giả không còn đầu sách nào (điều kiện nằm ngay trong câu SQL). Trả về số dòng đã xóa. */
    public int deleteIfNoBooks(long id) {
        String sql = "DELETE FROM authors WHERE id = ? AND NOT EXISTS (SELECT 1 FROM book_authors ba WHERE ba.author_id = ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, id);
            st.setLong(2, id);
            return st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Tách ô "Tác giả" thành từng tên: "Kathy Sierra, Bert Bates" -> [Kathy Sierra, Bert Bates].
     * Bỏ khoảng trắng thừa, tên rỗng và tên lặp lại.
     */
    public static List<String> splitNames(String text) {
        List<String> names = new ArrayList<>();
        if (text == null) return names;
        for (String part : text.split(",")) {
            String n = part.trim().replaceAll("\\s+", " ");
            if (!n.isEmpty() && names.stream().noneMatch(x -> x.equalsIgnoreCase(n))) names.add(n);
        }
        return names;
    }

    private int bind(PreparedStatement st, String key) throws SQLException {
        String like = "%" + key + "%";
        st.setString(1, key);
        st.setString(2, like);
        st.setString(3, like);
        return 4;
    }

    private Author map(ResultSet rs) throws SQLException {
        Author a = new Author();
        a.setId(rs.getLong("id"));
        a.setName(rs.getString("name"));
        a.setNationality(rs.getString("nationality"));
        int by = rs.getInt("birth_year");
        a.setBirthYear(rs.wasNull() ? null : by);
        a.setBio(rs.getString("bio"));
        a.setBookCount(rs.getInt("book_count"));
        return a;
    }
}
