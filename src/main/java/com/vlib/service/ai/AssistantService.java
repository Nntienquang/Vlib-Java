package com.vlib.service.ai;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.vlib.model.Book;
import com.vlib.model.Loan;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;

/**
 * Trợ lý AI của thư viện (US-48) và gợi ý khi nhập sách (US-50), dùng Gemini.
 *
 * Cách "function calling" chạy:
 *  1. Gửi câu hỏi + danh sách hàm Java mà AI được phép gọi (search_books, my_loans, library_rules, recommend_books).
 *  2. Gemini không tự bịa dữ liệu mà trả về yêu cầu gọi hàm, ví dụ search_books(query="java").
 *  3. Java chạy hàm thật trên CSDL, gửi kết quả lại cho Gemini.
 *  4. Gemini viết câu trả lời tiếng Việt dựa trên dữ liệu đó. Lặp tối đa 4 vòng.
 */
@Service
public class AssistantService {

    private static final Logger LOG = Logger.getLogger(AssistantService.class.getName());
    private static final int MAX_ROUNDS = 4;

    private static final String SYSTEM = String.join("\n",
            "Bạn là trợ lý của thư viện VLib, Trường Kỹ thuật và Công nghệ, Đại học Vinh.",
            "Chỉ trả lời về thư viện: tìm sách, tình trạng sách, sách độc giả đang mượn, hạn trả, phí trễ, quy định, gợi ý sách nên đọc.",
            "Câu hỏi ngoài chủ đề thư viện thì lịch sự từ chối trong một câu và gợi ý hỏi về sách.",
            "Luôn dùng các hàm được cung cấp để lấy dữ liệu thật; không bịa tên sách, số lượng, ngày tháng hay quy định.",
            "Nếu hàm không trả về sách nào thì nói là thư viện chưa có, đừng gợi ý sách ngoài kết quả.",
            "Trả lời bằng tiếng Việt, ngắn gọn (tối đa khoảng 120 chữ), thân thiện, không dùng Markdown phức tạp.");

    @Autowired
    private LibraryService lib;

    private final GeminiClient gemini = new GeminiClient();

    public boolean enabled() { return GeminiClient.enabled(); }

    /** Kết quả cho chat.js: câu trả lời và (nếu có) các sách để hiện thẻ. */
    public record Answer(String reply, List<Book> books) { }

    /**
     * Hỏi đáp có nhớ vài lượt trước (history: các cặp [vai trò, nội dung], vai trò "user" hoặc "model").
     * Ném IOException nếu Gemini lỗi, để controller chuyển sang trả lời theo từ khóa.
     */
    public Answer chat(String message, List<String[]> history, SessionUser user) throws IOException {
        ObjectNode body = gemini.json().createObjectNode();
        body.putObject("systemInstruction").putArray("parts").addObject().put("text", SYSTEM);
        ArrayNode contents = body.putArray("contents");
        for (String[] h : history) addText(contents, h[0], h[1]);
        addText(contents, "user", message);
        body.putArray("tools").addObject().set("functionDeclarations", declarations());

        List<Book> shown = new ArrayList<>();
        for (int round = 0; round < MAX_ROUNDS; round++) {
            JsonNode content = GeminiClient.firstContent(gemini.generate(body));
            List<JsonNode> calls = new ArrayList<>();
            for (JsonNode p : content.path("parts")) if (p.has("functionCall")) calls.add(p.get("functionCall"));
            if (calls.isEmpty()) {
                String text = GeminiClient.text(content);
                if (text.isEmpty()) throw new IOException("Gemini không trả lời");
                return new Answer(text, shown);
            }
            contents.add(content);   // giữ nguyên lượt của model (kể cả chữ ký suy luận) như tài liệu Gemini yêu cầu
            ArrayNode parts = contents.addObject().put("role", "user").putArray("parts");
            for (JsonNode call : calls) {
                ObjectNode fr = parts.addObject().putObject("functionResponse");
                fr.put("name", call.path("name").asText());
                fr.putObject("response").set("result", gemini.json().valueToTree(run(call, user, shown)));
            }
        }
        throw new IOException("Gemini gọi hàm quá nhiều vòng");
    }

    /** Chạy hàm Java mà Gemini yêu cầu. Chỉ đọc dữ liệu, không hàm nào thay đổi CSDL. */
    private Object run(JsonNode call, SessionUser user, List<Book> shown) {
        String name = call.path("name").asText();
        JsonNode args = call.path("args");
        switch (name) {
            case "search_books": {
                String q = args.path("query").asText("").trim();
                String cat = args.path("category").asText("").trim();
                List<Book> found = lib.search(q.isEmpty() ? null : q, cat.isEmpty() ? null : cat, "popular", false)
                        .stream().limit(6).toList();
                if (found.isEmpty() && q.contains(" ")) {   // "sách lập trình java" -> thử từng từ dài
                    for (String w : q.split("\\s+")) {
                        if (w.length() < 4) continue;
                        found = lib.search(w, cat.isEmpty() ? null : cat, "popular", false).stream().limit(6).toList();
                        if (!found.isEmpty()) break;
                    }
                }
                shown.clear();
                shown.addAll(found.stream().limit(4).toList());
                return found.stream().map(AssistantService::bookInfo).toList();
            }
            case "my_loans": {
                if (user == null || user.getReaderId() == null) return Map.of("error", "Người hỏi chưa đăng nhập bằng tài khoản độc giả.");
                List<Map<String, Object>> list = new ArrayList<>();
                for (Loan l : lib.activeLoansOf(user.getReaderId())) {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("title", l.getBook().getTitle());
                    m.put("dueDate", l.getDueDate());
                    m.put("overdueDays", l.getOverdueDays());
                    m.put("fineSoFar", l.getFine());
                    list.add(m);
                }
                return list;
            }
            case "library_rules": {
                var s = lib.getSettings();
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("maxBooks", s.getMaxBooks());
                m.put("loanDays", s.getLoanDays());
                m.put("finePerDay", s.getFineText());
                m.put("renewTimes", s.getRenewTimes());
                m.put("note", "Chỉ gia hạn khi sách chưa quá hạn và không có ai đặt trước. Còn nợ phí thì không mượn tiếp được.");
                return m;
            }
            case "recommend_books": {
                if (user == null || user.getReaderId() == null) return Map.of("error", "Cần đăng nhập bằng tài khoản độc giả để gợi ý theo lịch sử mượn.");
                List<Book> rec = lib.recommend(user.getReaderId(), 4);
                shown.clear();
                shown.addAll(rec);
                return rec.stream().map(AssistantService::bookInfo).toList();
            }
            default:
                return Map.of("error", "Không có hàm " + name);
        }
    }

    private static Map<String, Object> bookInfo(Book b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("title", b.getTitle());
        m.put("authors", b.getAuthor());
        m.put("category", b.getCategoryName());
        m.put("availableCopies", b.getAvailableCopies());
        m.put("shelf", b.getShelf());
        if (b.getRatingCount() > 0) m.put("rating", b.getRatingText());
        return m;
    }

    private ArrayNode declarations() {
        ArrayNode d = gemini.json().createArrayNode();
        ObjectNode search = fn(d, "search_books", "Tìm sách trong thư viện theo tên, tác giả, ISBN hoặc nhà xuất bản. Trả về số cuốn còn trên kệ và vị trí kệ.");
        ObjectNode props = search.putObject("parameters").put("type", "object").putObject("properties");
        props.putObject("query").put("type", "string").put("description", "Từ khóa tìm kiếm, ví dụ: java, Nguyễn Nhật Ánh. Để trống nếu chỉ lọc theo chủ đề.");
        props.putObject("category").put("type", "string").put("description",
                "Mã chủ đề nếu người hỏi nói tới chủ đề: cntt, van-hoc, kinh-te, ky-nang, khoa-hoc, lich-su, ngoai-ngu.");
        fn(d, "my_loans", "Sách người hỏi đang mượn, hạn trả, số ngày quá hạn và phí trễ tạm tính.");
        fn(d, "library_rules", "Quy định mượn trả: số cuốn tối đa, số ngày mượn, phí trễ mỗi ngày, số lần gia hạn.");
        fn(d, "recommend_books", "Gợi ý sách cho người hỏi dựa trên lịch sử mượn (cùng chủ đề, người khác hay mượn kèm).");
        return d;
    }

    private static ObjectNode fn(ArrayNode list, String name, String description) {
        return list.addObject().put("name", name).put("description", description);
    }

    private static void addText(ArrayNode contents, String role, String text) {
        contents.addObject().put("role", role).putArray("parts").addObject().put("text", text);
    }

    /* ======================= US-50: gợi ý khi nhập sách ======================= */

    /** Kết quả gợi ý cho form sách: tóm tắt và mã chủ đề (thủ thư xem và sửa trước khi lưu). */
    public record BookSuggestion(String description, String category) { }

    public BookSuggestion suggestBook(String title, String author) throws IOException {
        StringBuilder cats = new StringBuilder();
        for (Map<String, String> c : lib.getCategories()) cats.append(c.get("slug")).append(" (").append(c.get("name")).append("), ");
        String prompt = "Sách: \"" + title + "\"" + (author == null || author.isBlank() ? "" : " của " + author) + ".\n"
                + "Viết tóm tắt tiếng Việt 2–3 câu (tối đa 400 ký tự) giới thiệu nội dung sách cho độc giả thư viện, "
                + "và chọn đúng một mã chủ đề trong danh sách: " + cats + ".\n"
                + "Nếu không biết cuốn sách này thì để tóm tắt rỗng, đừng bịa.\n"
                + "Chỉ trả về JSON dạng {\"description\": \"...\", \"category\": \"...\"}.";
        ObjectNode body = gemini.json().createObjectNode();
        addText(body.putArray("contents"), "user", prompt);
        body.putObject("generationConfig").put("responseMimeType", "application/json");
        String text = GeminiClient.text(GeminiClient.firstContent(gemini.generate(body)));
        JsonNode j;
        try {
            j = gemini.json().readTree(text.replaceAll("^```(json)?|```$", "").trim());
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Gemini trả JSON hỏng: {0}", text);
            throw new IOException("AI trả kết quả không đọc được");
        }
        String desc = j.path("description").asText("").trim();
        if (desc.length() > 1000) desc = desc.substring(0, 1000);
        String cat = j.path("category").asText("").trim();
        if (!lib.categoryExists(cat)) cat = "";
        return new BookSuggestion(desc, cat);
    }
}
