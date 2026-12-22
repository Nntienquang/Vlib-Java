package com.vlib.controller.api;

import java.util.Map;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.vlib.service.payment.PaymentService;

/**
 * Webhook SePay: SePay POST JSON mỗi khi tài khoản ngân hàng có giao dịch.
 * Xác thực bằng header "Authorization: Apikey {VLIB_SEPAY_API_KEY}". Không dùng CSRF (CsrfFilter bỏ qua đường dẫn này)
 * vì người gọi là máy chủ SePay, không phải trình duyệt.
 * Trả HTTP 200 + {"success": true} để SePay biết đã nhận (nếu không SePay sẽ gửi lại).
 */
@RestController
public class SepayWebhookController {

    private static final Logger LOG = Logger.getLogger(SepayWebhookController.class.getName());

    @Autowired
    private PaymentService payments;

    @PostMapping("/api/payments/sepay")
    public ResponseEntity<Map<String, Object>> receive(@RequestHeader(value = "Authorization", required = false) String auth,
                                                       @RequestBody(required = false) Map<String, Object> body) {
        if (!payments.isAutoConfirm()) {
            return ResponseEntity.status(503).body(Map.of("success", false, "message", "Chưa cấu hình VLIB_SEPAY_API_KEY."));
        }
        if (!payments.checkKey(auth)) {
            LOG.warning("Webhook SePay sai khóa API, bỏ qua.");
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Sai khóa API."));
        }
        if (body == null) return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Thiếu dữ liệu."));
        try {
            String result = payments.handleSepay(body);
            return ResponseEntity.ok(Map.of("success", true, "message", result));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
