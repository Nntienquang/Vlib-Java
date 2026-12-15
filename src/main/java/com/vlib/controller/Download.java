package com.vlib.controller;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.vlib.service.excel.XlsxWriter;

/** Trả file Excel về trình duyệt (tên file có dấu tiếng Việt vẫn hiển thị đúng). */
public final class Download {

    private Download() { }

    public static ResponseEntity<byte[]> xlsx(String baseName, XlsxWriter x) {
        String name = baseName + "-" + LocalDate.now() + ".xlsx";
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + ascii(name) + "\"; filename*=UTF-8''" + encoded)
                .contentType(MediaType.parseMediaType(XlsxWriter.CONTENT_TYPE))
                .body(x.toBytes());
    }

    private static String ascii(String s) {
        return com.vlib.service.LibraryService.normalize(s).replaceAll("[^a-z0-9.\\-]+", "-");
    }
}
