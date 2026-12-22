package com.vlib.filter;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Chống giả mạo yêu cầu (CSRF) - US-55.
 *
 * Mỗi phiên đăng nhập có một mã ngẫu nhiên "csrfToken" lưu trong session. Mọi form POST phải gửi kèm
 * mã đó (ô ẩn _csrf, do scripts.jspf tự chèn) và mọi lệnh fetch POST gửi kèm header X-CSRF-Token.
 * Trang web lạ không đọc được mã trong session của bạn nên không thể gửi form thay bạn.
 */
public class CsrfFilter implements Filter {

    public static final String SESSION_KEY = "csrfToken";
    public static final String PARAM = "_csrf";
    public static final String HEADER = "X-CSRF-Token";

    private static final SecureRandom RANDOM = new SecureRandom();

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String path = request.getRequestURI().substring(request.getContextPath().length());

        // file tĩnh, ảnh QR: bỏ qua. Webhook SePay do máy chủ SePay gọi, xác thực bằng khóa API (SepayWebhookController).
        if (path.startsWith("/resources/") || path.startsWith("/qr/") || path.equals("/api/payments/sepay")) {
            chain.doFilter(req, res);
            return;
        }
        String method = request.getMethod();
        boolean unsafe = !("GET".equals(method) || "HEAD".equals(method) || "OPTIONS".equals(method));

        if (unsafe) {
            HttpSession session = request.getSession(false);
            String expected = session == null ? null : (String) session.getAttribute(SESSION_KEY);
            String sent = request.getHeader(HEADER);
            if (sent == null) sent = request.getParameter(PARAM);
            if (expected == null || sent == null || !MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8))) {
                if (path.startsWith("/api/")) {
                    response.setStatus(403);
                    response.setContentType("application/json;charset=UTF-8");
                    response.getWriter().write("{\"ok\":false,\"message\":\"Phiên làm việc đã hết hạn, hãy tải lại trang (F5) rồi thử lại.\"}");
                } else {
                    request.setAttribute("csrfFailed", true);
                    response.sendError(403, "CSRF");
                }
                return;
            }
        } else {
            HttpSession session = request.getSession(true);
            if (session.getAttribute(SESSION_KEY) == null) {
                byte[] b = new byte[24];
                RANDOM.nextBytes(b);
                session.setAttribute(SESSION_KEY, HexFormat.of().formatHex(b));
            }
        }
        chain.doFilter(req, res);
    }
}
