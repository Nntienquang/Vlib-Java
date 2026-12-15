package com.vlib.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Tạo đường dẫn gốc cho các nút phân trang, giữ nguyên bộ lọc đang chọn.
 *   Paging.base("/admin/books", "q", "java", "cat", "")  ->  "/admin/books?q=java&"
 * JSP nối thêm "page=3&size=20".
 */
public final class Paging {
    private Paging() { }

    public static String base(String path, Object... keyValues) {
        StringBuilder sb = new StringBuilder(path).append('?');
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object v = keyValues[i + 1];
            if (v == null || v.toString().isBlank()) continue;
            sb.append(keyValues[i]).append('=')
              .append(URLEncoder.encode(v.toString(), StandardCharsets.UTF_8)).append('&');
        }
        return sb.toString();
    }
}
