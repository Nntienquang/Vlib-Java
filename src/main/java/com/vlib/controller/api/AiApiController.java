package com.vlib.controller.api;

import java.io.IOException;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.vlib.service.ai.AssistantService;

/** US-50: nút ✨ ở form sách gọi API này để AI gợi ý tóm tắt và chủ đề. Chỉ thủ thư / admin (AuthFilter). */
@RestController
public class AiApiController {

    private static final Logger LOG = Logger.getLogger(AiApiController.class.getName());

    @Autowired
    private AssistantService assistant;

    @PostMapping("/api/ai/book-suggest")
    public ResponseEntity<Map<String, Object>> suggest(@RequestBody Map<String, String> body) {
        String title = body.getOrDefault("title", "");
        String author = body.getOrDefault("author", "");
        title = title == null ? "" : title.trim();
        author = author == null ? "" : author.trim();
        if (title.isEmpty() || title.length() > 255 || author.length() > 500)
            return error(HttpStatus.BAD_REQUEST, "Hãy nhập tên sách (và tác giả) trước khi nhờ AI gợi ý.");
        if (!assistant.enabled())
            return error(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình khóa Gemini (biến môi trường VLIB_GEMINI_API_KEY).");
        try {
            AssistantService.BookSuggestion s = assistant.suggestBook(title, author);
            if (s.description().isEmpty() && s.category().isEmpty())
                return error(HttpStatus.UNPROCESSABLE_ENTITY, "AI không nhận ra cuốn sách này, bạn tự nhập giúp nhé.");
            return ResponseEntity.ok(Map.of("ok", true, "description", s.description(), "category", s.category()));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Gợi ý sách bằng Gemini lỗi: {0}", e.getMessage());
            return error(HttpStatus.BAD_GATEWAY, "Không gọi được AI lúc này, thử lại sau.");
        }
    }

    private static ResponseEntity<Map<String, Object>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("ok", false, "message", message));
    }
}
