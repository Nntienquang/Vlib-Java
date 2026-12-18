package com.vlib.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.HexFormat;

import org.springframework.web.multipart.MultipartFile;

import com.vlib.config.AppConfig;

/**
 * Lưu ảnh bìa sách (US-15): chỉ nhận JPG/PNG tối đa 2 MB.
 * Kiểu ảnh được kiểm tra bằng các byte đầu file, không tin phần đuôi tên file người dùng gửi lên.
 * Tên file do máy chủ đặt (book-12-a1b2c3d4.jpg) nên không thể chèn đường dẫn lạ.
 */
public final class CoverStorage {

    public static final long MAX_BYTES = 2L * 1024 * 1024;
    /** Tên file hợp lệ; dùng cả khi lưu và khi đọc để chặn kiểu tấn công ../ */
    public static final String NAME_PATTERN = "book-\\d+-[0-9a-f]{8}\\.(jpg|png)";
    private static final SecureRandom RANDOM = new SecureRandom();

    private CoverStorage() { }

    public static Path dir() {
        return Paths.get(AppConfig.uploadDir(), "covers");
    }

    /** Trả về lỗi để hiện dưới ô chọn ảnh, hoặc null nếu file dùng được. */
    public static String check(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > MAX_BYTES) return "Ảnh bìa tối đa 2 MB.";
        try {
            if (extension(file) == null) return "Chỉ nhận ảnh JPG hoặc PNG.";
        } catch (IOException e) {
            return "Không đọc được file ảnh.";
        }
        return null;
    }

    /** Lưu ảnh cho sách, trả về tên file (gọi check trước). */
    public static String save(long bookId, MultipartFile file) throws IOException {
        String ext = extension(file);
        if (ext == null) throw new IOException("Không phải ảnh JPG/PNG");
        byte[] rnd = new byte[4];
        RANDOM.nextBytes(rnd);
        String name = "book-" + bookId + "-" + HexFormat.of().formatHex(rnd) + "." + ext;
        Files.createDirectories(dir());
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, dir().resolve(name), StandardCopyOption.REPLACE_EXISTING);
        }
        return name;
    }

    /** Đường dẫn file của một tên hợp lệ, null nếu tên lạ hoặc file không còn. */
    public static Path find(String name) {
        if (name == null || !name.matches(NAME_PATTERN)) return null;
        Path p = dir().resolve(name);
        return Files.isRegularFile(p) ? p : null;
    }

    /** Ảnh bìa mẫu đóng gói trong ứng dụng (classpath seed-covers/), null nếu không có. Không bao giờ bị xóa. */
    public static byte[] seed(String name) {
        if (name == null || !name.matches(NAME_PATTERN)) return null;
        try (InputStream in = CoverStorage.class.getResourceAsStream("/seed-covers/" + name)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            return null;
        }
    }

    public static void delete(String name) {
        Path p = find(name);
        if (p == null) return;
        try { Files.deleteIfExists(p); } catch (IOException ignored) { }
    }

    /** "jpg" hoặc "png" theo chữ ký đầu file (JPEG: FF D8 FF, PNG: 89 50 4E 47 0D 0A 1A 0A), null nếu không phải. */
    static String extension(MultipartFile file) throws IOException {
        byte[] head = new byte[8];
        int n;
        try (InputStream in = file.getInputStream()) { n = in.readNBytes(head, 0, 8); }
        return extension(head, n);
    }

    static String extension(byte[] data) {
        return extension(data, Math.min(8, data.length));
    }

    private static String extension(byte[] head, int n) {
        if (n >= 3 && (head[0] & 0xFF) == 0xFF && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF) return "jpg";
        if (n == 8 && (head[0] & 0xFF) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G'
                && head[4] == 0x0D && head[5] == 0x0A && head[6] == 0x1A && head[7] == 0x0A) return "png";
        return null;
    }
}
