package com.vlib.service.ai;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vlib.config.AppConfig;

/**
 * Gọi Gemini API (Google AI Studio) bằng HttpClient có sẵn của Java, không cần thư viện thêm.
 *
 * Cấu hình bằng biến môi trường (không ghi khóa vào mã nguồn, không đưa lên GitHub):
 *   VLIB_GEMINI_API_KEY  khóa lấy ở https://aistudio.google.com (bắt buộc để bật AI)
 *   VLIB_GEMINI_MODEL    mặc định gemini-flash-latest (luôn trỏ tới bản Flash ổn định mới nhất)
 *   VLIB_GEMINI_BASE     mặc định https://generativelanguage.googleapis.com/v1beta
 */
public class GeminiClient {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public static String apiKey() { return AppConfig.get("VLIB_GEMINI_API_KEY", "vlib.gemini.key", ""); }
    public static String model() { return AppConfig.get("VLIB_GEMINI_MODEL", "vlib.gemini.model", "gemini-flash-latest"); }
    public static String base() { return AppConfig.get("VLIB_GEMINI_BASE", "vlib.gemini.base", "https://generativelanguage.googleapis.com/v1beta"); }

    /** Có khóa API thì mới bật AI; không có thì trợ lý trả lời theo từ khóa như cũ. */
    public static boolean enabled() { return !apiKey().isBlank(); }

    public ObjectMapper json() { return JSON; }

    /**
     * Gửi một yêu cầu generateContent. body gồm systemInstruction, contents, tools... theo đúng tài liệu Gemini.
     * Trả về JSON phản hồi, hoặc ném IOException kèm lý do (sai khóa, hết hạn mức, mạng lỗi...).
     */
    public JsonNode generate(ObjectNode body) throws IOException {
        String url = base() + "/models/" + model() + ":generateContent";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json; charset=UTF-8")
                .header("x-goog-api-key", apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .build();
        HttpResponse<String> res;
        try {
            res = http.send(req, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Bị ngắt khi gọi Gemini", e);
        }
        if (res.statusCode() / 100 != 2) {
            String msg = res.body();
            try { msg = JSON.readTree(res.body()).path("error").path("message").asText(msg); } catch (IOException ignored) { }
            throw new IOException("Gemini trả lỗi HTTP " + res.statusCode() + ": " + msg);
        }
        return JSON.readTree(res.body());
    }

    /** Nội dung (role + parts) của câu trả lời đầu tiên. */
    public static JsonNode firstContent(JsonNode response) {
        return response.path("candidates").path(0).path("content");
    }

    /** Ghép mọi phần chữ trong câu trả lời. */
    public static String text(JsonNode content) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode p : content.path("parts")) if (p.has("text") && !p.path("thought").asBoolean(false)) sb.append(p.get("text").asText());
        return sb.toString().trim();
    }
}
