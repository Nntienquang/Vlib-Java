package com.vlib.dal;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

import com.vlib.config.AppConfig;

/**
 * Lớp kết nối CSDL - giống bài thực hành tuần 5 (package dal).
 * Các DAO kế thừa lớp này để dùng biến "connection".
 *
 * Khác bài tuần 5 một chút:
 *  - Thông tin kết nối đọc từ file resources/db.properties (mỗi máy tự sửa mật khẩu,
 *    không phải sửa code). Trên VPS đặt biến môi trường VLIB_DB_URL, VLIB_DB_USER, VLIB_DB_PASSWORD.
 *  - Cài đặt AutoCloseable để dùng try-with-resources, tự đóng kết nối sau khi dùng:
 *        try (BookDAO dao = new BookDAO()) { ... }
 */
public class DBContext implements AutoCloseable {

    private static final Properties CONFIG = new Properties();
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/vlib?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Ho_Chi_Minh";

    static {
        // db.properties không bắt buộc: trên VPS dùng biến môi trường, file này không đưa lên GitHub (.gitignore)
        try (InputStream in = DBContext.class.getResourceAsStream("/db.properties")) {
            if (in != null) CONFIG.load(in);
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (Exception e) {
            throw new IllegalStateException("Không đọc được db.properties hoặc thiếu MySQL driver", e);
        }
    }

    /** Biến môi trường (VLIB_DB_URL, VLIB_DB_USER, VLIB_DB_PASSWORD) được ưu tiên hơn db.properties. */
    private static String setting(String env, String key, String def) {
        return AppConfig.get(env, key, CONFIG.getProperty(key, def));
    }

    protected Connection connection;

    public DBContext() {
        try {
            connection = DriverManager.getConnection(
                    setting("VLIB_DB_URL", "db.url", DEFAULT_URL),
                    setting("VLIB_DB_USER", "db.user", "root"),
                    setting("VLIB_DB_PASSWORD", "db.password", ""));
        } catch (SQLException e) {
            throw new IllegalStateException("Không kết nối được MySQL: " + e.getMessage()
                    + ". Kiểm tra MySQL đã chạy và mật khẩu trong db.properties (hoặc biến môi trường VLIB_DB_PASSWORD).", e);
        }
    }

    @Override
    public void close() {
        try {
            if (connection != null) connection.close();
        } catch (SQLException e) {
            e.printStackTrace();
        }
    }

    /** Chạy thử để kiểm tra kết nối (giống bước 7 bài tuần 5). */
    public static void main(String[] args) {
        try (DBContext db = new DBContext()) {
            System.out.println(db.connection != null ? "Ket noi thanh cong" : "Ket noi that bai");
        }
    }
}
