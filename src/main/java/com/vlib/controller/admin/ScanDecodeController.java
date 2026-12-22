package com.vlib.controller.admin;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.vlib.service.BarcodeDecoder;

/**
 * POST /admin/scan/decode (body: ảnh JPEG/PNG một khung hình camera) → {"codes":[{"text","format"}]}.
 * Chỉ nhân viên (AuthFilter chặn /admin/**), có CSRF như mọi POST. Ảnh không được lưu lại.
 */
@RestController
public class ScanDecodeController {

    private static final int MAX = 4 * 1024 * 1024;
    /** VPS 2 vCPU: tối đa 2 ảnh giải mã cùng lúc, còn lại trả 429 để trình duyệt gửi khung sau. */
    private static final java.util.concurrent.Semaphore SLOTS = new java.util.concurrent.Semaphore(2);

    @PostMapping("/admin/scan/decode")
    public ResponseEntity<Map<String, Object>> decode(@RequestBody(required = false) byte[] image) {
        if (image == null || image.length == 0) return ResponseEntity.badRequest().body(Map.of("codes", List.of(), "message", "Thiếu ảnh."));
        if (image.length > MAX) return ResponseEntity.badRequest().body(Map.of("codes", List.of(), "message", "Ảnh quá lớn (tối đa 4 MB)."));
        if (!SLOTS.tryAcquire()) return ResponseEntity.status(429).body(Map.of("codes", List.of()));
        try {
            return ResponseEntity.ok(Map.of("codes", BarcodeDecoder.decode(image)));
        } finally {
            SLOTS.release();
        }
    }
}
