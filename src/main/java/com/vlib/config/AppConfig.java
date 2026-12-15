package com.vlib.config;

/**
 * Đọc cấu hình theo thứ tự: biến môi trường → tham số JVM (-Dten=...) → giá trị mặc định.
 * Nhờ vậy trên VPS chỉ cần đặt biến môi trường (mật khẩu CSDL, khóa API...), không sửa file trong mã nguồn,
 * và không bao giờ đưa mật khẩu lên GitHub.
 */
public final class AppConfig {

    private AppConfig() { }

    /** Ví dụ get("VLIB_UPLOAD_DIR", "vlib.upload.dir", "/var/lib/vlib/uploads"). */
    public static String get(String envName, String propertyName, String defaultValue) {
        String v = System.getenv(envName);
        if (v == null || v.isBlank()) v = System.getProperty(propertyName);
        return v == null || v.isBlank() ? defaultValue : v.trim();
    }

    /** Thư mục lưu ảnh bìa: nằm ngoài thư mục web để deploy lại không bị mất ảnh. */
    public static String uploadDir() {
        return get("VLIB_UPLOAD_DIR", "vlib.upload.dir", System.getProperty("user.home") + "/vlib-uploads");
    }
}
