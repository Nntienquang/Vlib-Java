package com.vlib.controller.admin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Paging;
import com.vlib.dal.AuditDAO;
import com.vlib.model.EmailLog;
import com.vlib.model.PageResult;
import com.vlib.service.LibraryService;

/** Nhật ký email (US-41), chạy tay tác vụ tự động, nhật ký thao tác (US-56). */
@Controller
public class SystemController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/emails")
    public String emails(@RequestParam(defaultValue = "") String kind, @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size, jakarta.servlet.http.HttpSession session, Model model) {
        boolean admin = isAdmin(session);
        if (!admin && "RESET".equals(kind)) kind = "";
        model.addAttribute("pg", lib.pageEmails(kind, PageResult.safePage(page), PageResult.safeSize(size, 20), admin));
        model.addAttribute("pageBase", Paging.base("/admin/emails", "kind", kind));
        model.addAttribute("kind", kind);
        model.addAttribute("mailEnabled", lib.getMail().isEnabled());
        model.addAttribute("mailHost", lib.getMail().getHost());
        return "admin/emails";
    }

    /** Nội dung một email, hiển thị trong khung xem trước (iframe sandbox). */
    @GetMapping(value = "/admin/emails/{id}/body", produces = "text/html;charset=UTF-8")
    @ResponseBody
    public org.springframework.http.ResponseEntity<String> body(@PathVariable long id, jakarta.servlet.http.HttpSession session) {
        EmailLog e = lib.email(id);
        if (e == null) return org.springframework.http.ResponseEntity.notFound().build();
        // Email đặt lại mật khẩu chứa link đổi mật khẩu: chỉ quản trị viên được mở
        if ("RESET".equals(e.getKind()) && !isAdmin(session))
            return org.springframework.http.ResponseEntity.status(403).body("<p>Chỉ quản trị viên được xem email đặt lại mật khẩu.</p>");
        return org.springframework.http.ResponseEntity.ok(e.getBody());
    }

    private static boolean isAdmin(jakarta.servlet.http.HttpSession session) {
        Object u = session.getAttribute("user");
        return u instanceof com.vlib.model.SessionUser su && com.vlib.model.SessionUser.ADMIN.equals(su.getRole());
    }

    /** Chạy ngay tác vụ hằng ngày (bình thường tự chạy lúc 7:00): nhắc sắp hạn, nhắc quá hạn, hủy giữ sách quá hạn. */
    @PostMapping("/admin/emails/run")
    public String runNow(RedirectAttributes ra) {
        int due = lib.sendDueSoonReminders();
        int over = lib.sendOverdueReminders();
        int expired = lib.expireHolds();
        ra.addFlashAttribute("toast", "Đã chạy tác vụ: " + due + " email sắp hạn, " + over + " email quá hạn, "
                + expired + " yêu cầu giữ sách quá hạn bị hủy.");
        return "redirect:/admin/emails";
    }

    /** Gửi email thử tới địa chỉ liên hệ trong Cài đặt để kiểm tra cấu hình SMTP. */
    @PostMapping("/admin/emails/test")
    public String test(RedirectAttributes ra) {
        String to = lib.getSettings().getEmail();
        EmailLog log = lib.getMail().send(to, "[VLib] Email thử", "<p>Email thử từ hệ thống VLib. Nếu bạn đọc được dòng này, cấu hình gửi email đã đúng.</p>",
                "TEST", null, null);
        boolean failed = "FAILED".equals(log.getStatus());
        ra.addFlashAttribute("toast", switch (log.getStatus()) {
            case "SENT" -> "Đã gửi email thử tới " + to + ".";
            case "LOGGED" -> "Chưa bật gửi thật (mail.enabled=false): email thử đã ghi vào Nhật ký email.";
            default -> "Gửi thất bại: " + log.getError();
        });
        if (failed) ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/emails";
    }

    @GetMapping("/admin/audit")
    public String audit(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String user,
                        @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, Model model) {
        try (AuditDAO dao = new AuditDAO()) {
            model.addAttribute("pg", dao.search(q, user, PageResult.safePage(page), PageResult.safeSize(size, 20)));
            model.addAttribute("users", dao.users());
        }
        model.addAttribute("pageBase", Paging.base("/admin/audit", "q", q, "user", user));
        model.addAttribute("q", q);
        model.addAttribute("user_", user);
        return "admin/audit";
    }
}
