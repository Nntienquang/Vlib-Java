package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** CRUD bảng categories (giống CategoryDAO bài thực hành tuần 5–6). */
public class CategoryDAO extends DBContext {

    /** Mỗi chủ đề là một Map {slug, name} để JSP dùng ${c.slug}, ${c.name}. */
    public List<Map<String, String>> getAll() {
        List<Map<String, String>> list = new ArrayList<>();
        String sql = "SELECT slug, name, description FROM categories ORDER BY name";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Map<String, String> c = new LinkedHashMap<>();
                c.put("slug", rs.getString("slug"));
                c.put("name", rs.getString("name"));
                c.put("description", rs.getString("description") == null ? "" : rs.getString("description"));
                list.add(c);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    /** Danh sách chủ đề kèm số đầu sách của từng chủ đề (dùng LEFT JOIN + GROUP BY). */
    public List<Map<String, Object>> getAllWithCount() {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = "SELECT c.slug, c.name, c.description, COUNT(b.id) AS total FROM categories c "
                   + "LEFT JOIN books b ON b.category = c.slug GROUP BY c.slug, c.name, c.description ORDER BY c.name";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> c = new LinkedHashMap<>();
                c.put("slug", rs.getString("slug"));
                c.put("name", rs.getString("name"));
                c.put("description", rs.getString("description") == null ? "" : rs.getString("description"));
                c.put("count", rs.getInt("total"));
                list.add(c);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    public boolean exists(String slug) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM categories WHERE slug = ?")) {
            st.setString(1, slug);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public boolean nameExists(String name, String excludeSlug) {
        String sql = "SELECT COUNT(*) FROM categories WHERE name = ? AND slug <> ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, name);
            st.setString(2, excludeSlug == null ? "" : excludeSlug);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1) > 0; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Số đầu sách thuộc chủ đề (không xóa được chủ đề còn sách). */
    public int countBooks(String slug) {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM books WHERE category = ?")) {
            st.setString(1, slug);
            try (ResultSet rs = st.executeQuery()) { rs.next(); return rs.getInt(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void insert(String slug, String name, String description) {
        try (PreparedStatement st = connection.prepareStatement("INSERT INTO categories (slug, name, description) VALUES (?, ?, ?)")) {
            st.setString(1, slug);
            st.setString(2, name);
            st.setString(3, description == null || description.isBlank() ? null : description.trim());
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đổi tên và mô tả; mã (slug) giữ nguyên vì sách đang tham chiếu tới nó. */
    public void update(String slug, String name, String description) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE categories SET name = ?, description = ? WHERE slug = ?")) {
            st.setString(1, name);
            st.setString(2, description == null || description.isBlank() ? null : description.trim());
            st.setString(3, slug);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public void delete(String slug) {
        try (PreparedStatement st = connection.prepareStatement("DELETE FROM categories WHERE slug = ?")) {
            st.setString(1, slug);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }
}
