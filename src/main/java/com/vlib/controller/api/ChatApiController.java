package com.vlib.controller.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import java.io.IOException;
import java.util.ArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.vlib.model.Book;
import com.vlib.model.Loan;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;
import com.vlib.service.ai.AssistantService;

import jakarta.servlet.http.HttpSession;

/**
 * Chatbot trợ lý (US-48).
 * Có khóa Gemini (biến môi trường VLIB_GEMINI_API_KEY) thì hỏi Gemini, để Gemini gọi các hàm Java
 * tra sách / xem phiếu / quy định (xem AssistantService). Không có khóa hoặc Gemini lỗi thì trả lời theo từ khóa.
 * JSON trả về: { reply, books?, ai } để chat.js hiện câu trả lời và thẻ sách.
 */
@RestController
public class ChatApiController {

    private static final Logger LOG = Logger.getLogger(ChatApiController.class.getName());
    private static final int HISTORY = 6;   // nhớ 3 lượt hỏi đáp gần nhất trong phiên

    @Autowired
    private LibraryService lib;

    @Autowired
    private AssistantService assistant;

    @PostMapping("/api/chat")
    @SuppressWarnings("unchecked")
    public Map<String, Object> chat(@RequestBody Map<String, String> body, HttpSession session) {
        String raw = body.getOrDefault("message", "");
        raw = raw == null ? "" : raw.trim();
        if (raw.length() > 500) raw = raw.substring(0, 500);
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (assistant.enabled() && !raw.isEmpty()) {
            List<String[]> history = (List<String[]>) session.getAttribute("chatHistory");
            if (history == null) history = new ArrayList<>();
            try {
                AssistantService.Answer a = assistant.chat(raw, history, u);
                history.add(new String[] {"user", raw});
                history.add(new String[] {"model", a.reply()});
                while (history.size() > HISTORY) history.remove(0);
                session.setAttribute("chatHistory", history);
                Map<String, Object> res = new LinkedHashMap<>();
                res.put("reply", a.reply());
                if (!a.books().isEmpty()) res.put("books", a.books());
                res.put("ai", true);
                return res;
            } catch (IOException | RuntimeException e) {
                LOG.log(Level.WARNING, "Gemini lỗi, chuyển sang trả lời theo từ khóa: {0}", e.getMessage());
            }
        }
        Map<String, Object> res = keyword(raw, u);
        res.put("ai", false);
        return res;
    }

    /** Trả lời theo từ khóa (khi chưa cấu hình Gemini hoặc Gemini lỗi). */
    private Map<String, Object> keyword(String raw, SessionUser u) {
        String msg = LibraryService.normalize(raw);
        Map<String, Object> res = new LinkedHashMap<>();

        if (msg.contains("dang muon") || msg.contains("han tra") || msg.contains("cua toi")) {
            if (u == null || u.getReaderId() == null) {
                res.put("reply", "Bạn hãy đăng nhập bằng tài khoản độc giả để mình xem được sách bạn đang mượn nhé.");
                return res;
            }
            List<Loan> loans = lib.activeLoansOf(u.getReaderId());
            if (loans.isEmpty()) { res.put("reply", "Hiện bạn không mượn cuốn nào."); return res; }
            StringBuilder sb = new StringBuilder("Bạn đang mượn " + loans.size() + " cuốn:");
            for (Loan l : loans) {
                sb.append("\n• ").append(l.getBook().getTitle()).append(": ")
                  .append(Loan.OVERDUE.equals(l.getStatus()) ? "đã quá hạn " + l.getOverdueDays() + " ngày" : "hạn " + l.getDueDate());
            }
            res.put("reply", sb.toString());
            return res;
        }

        if (msg.contains("phi") || msg.contains("tre") || msg.contains("quy dinh") || msg.contains("gia han")) {
            var s = lib.getSettings();
            res.put("reply", "Mỗi lần mượn tối đa " + s.getMaxBooks() + " cuốn trong " + s.getLoanDays() + " ngày. "
                    + "Trả trễ tính " + s.getFineText() + " mỗi ngày cho mỗi cuốn. "
                    + "Bạn được gia hạn " + s.getRenewTimes() + " lần nếu sách chưa quá hạn và không có ai đặt trước.");
            return res;
        }

        // Mặc định: tìm sách theo từ khóa trong câu hỏi
        String key = msg.replaceAll("[?!.,]", " ").replaceAll("\\b(con|sach|nao|khong|tim|cho|toi|minh|ve|co|cuon|quyen|gi|ve|hay|muon|doc)\\b", " ").trim().replaceAll("\\s+", " ");
        List<Book> found = key.isEmpty() ? List.of() : lib.search(key, null, "popular", false).stream().limit(4).toList();
        if (found.isEmpty() && !key.isEmpty()) {
            for (String w : key.split(" ")) {
                if (w.length() < 3) continue;
                found = lib.search(w, null, "popular", false).stream().limit(4).toList();
                if (!found.isEmpty()) break;
            }
        }
        if (found.isEmpty()) {
            res.put("reply", "Mình chưa tìm thấy sách phù hợp. Bạn thử hỏi theo tên sách, tác giả hoặc chủ đề, ví dụ: \"sách về Java\".");
        } else {
            res.put("reply", "Mình tìm được " + found.size() + " cuốn phù hợp:");
            res.put("books", found);
        }
        return res;
    }
}
