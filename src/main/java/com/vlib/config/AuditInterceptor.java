package com.vlib.config;

import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.support.RequestContextUtils;

import com.vlib.service.AuditService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Tự ghi nhật ký mọi thao tác POST thành công trong trang quản trị (US-56).
 * Nội dung lấy từ thông báo "toast" mà Controller đã đặt (ví dụ "Đã thêm “Clean Code” với 3 bản sao."),
 * nên không phải gọi ghi log ở từng Controller. Thao tác lỗi (toastType = error) không ghi.
 * Khai báo trong spring-config-mvc.xml, thẻ <mvc:interceptors>.
 */
public class AuditInterceptor implements HandlerInterceptor {

    @Autowired
    private AuditService audit;

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView mav) {
        if (!"POST".equals(request.getMethod())) return;
        String path = request.getRequestURI().substring(request.getContextPath().length());
        Object toast = null, type = null;
        FlashMap flash = RequestContextUtils.getOutputFlashMap(request);
        if (flash != null && flash.containsKey("toast")) { toast = flash.get("toast"); type = flash.get("toastType"); }
        if (toast == null && mav != null) {
            Map<String, Object> m = mav.getModel();
            toast = m.get("toast");
            type = m.get("toastType");
        }
        if ("/login".equals(path)) {
            if (mav != null && mav.getViewName() != null && mav.getViewName().startsWith("redirect:"))
                audit.log(request, "Đăng nhập", "Đăng nhập thành công từ " + request.getRemoteAddr());
            return;
        }
        if (toast == null || "error".equals(type)) return;
        if (path.startsWith("/admin") || path.startsWith("/account")) audit.log(request, action(path), toast.toString());
    }

    /** "/admin/books/3/delete" -> "Đầu sách: delete" */
    static String action(String path) {
        String[] p = path.split("/");
        String area = p.length > 2 ? switch (p[2]) {
            case "books" -> "Đầu sách";
            case "labels" -> "Bản sao";
            case "categories" -> "Chủ đề";
            case "readers" -> "Độc giả";
            case "loans" -> "Phiếu mượn";
            case "users" -> "Người dùng";
            case "settings" -> "Cài đặt";
            case "emails" -> "Email";
            default -> p[2];
        } : "Tài khoản";
        if (path.startsWith("/account")) area = "Tài khoản";
        String last = p[p.length - 1];
        String verb = switch (last) {
            case "delete" -> "xóa"; case "toggle-lock" -> "khóa/mở"; case "renew", "renew-card" -> "gia hạn";
            case "return" -> "nhận trả"; case "pay" -> "thu phí"; case "lost" -> "báo mất"; case "remind" -> "nhắc email";
            case "cancel" -> "hủy đặt trước"; case "condition" -> "đổi tình trạng"; case "import" -> "nhập Excel";
            case "reset-password" -> "đặt lại mật khẩu"; case "role" -> "đổi vai trò"; case "password" -> "đổi mật khẩu";
            case "run" -> "chạy tác vụ";
            default -> last.matches("\\d+") ? "sửa" : "thêm/lưu";
        };
        return area + ": " + verb;
    }
}
