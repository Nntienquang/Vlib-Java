package com.vlib.controller;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import com.vlib.service.CoverStorage;

import jakarta.servlet.http.HttpServletResponse;

/** Trả ảnh bìa đã tải lên (US-15). Ảnh nằm ngoài thư mục web nên cần controller này để đọc. */
@Controller
public class CoverController {

    @GetMapping("/covers/{name:.+}")
    public void cover(@PathVariable String name, HttpServletResponse response) throws IOException {
        Path file = CoverStorage.find(name);
        if (file == null) {
            // Ảnh bìa mẫu đi kèm mã nguồn (src/main/resources/seed-covers), dùng cho dữ liệu mẫu trong vlib.sql
            byte[] seed = CoverStorage.seed(name);
            if (seed == null) {
                response.sendError(HttpServletResponse.SC_NOT_FOUND);
                return;
            }
            response.setContentType(name.endsWith(".png") ? "image/png" : "image/jpeg");
            response.setHeader("Cache-Control", "public, max-age=604800");
            response.setHeader("X-Content-Type-Options", "nosniff");
            response.setContentLength(seed.length);
            response.getOutputStream().write(seed);
            return;
        }
        response.setContentType(name.endsWith(".png") ? "image/png" : "image/jpeg");
        response.setHeader("Cache-Control", "public, max-age=604800");   // tên file đổi mỗi lần tải ảnh mới nên lưu đệm lâu được
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setContentLengthLong(Files.size(file));
        Files.copy(file, response.getOutputStream());
    }
}
