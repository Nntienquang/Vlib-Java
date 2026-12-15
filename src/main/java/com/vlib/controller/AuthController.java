package com.vlib.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.Reader;
import com.vlib.model.SessionUser;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

@Controller
public class AuthController {

    @Autowired
    private LibraryService lib;

    @Autowired
    private com.vlib.service.LoginGuard guard;

    @GetMapping("/login")
    public String loginForm(Model model) {
        model.addAttribute("popularBooks", lib.popularBooks(6));
        return "auth/login";
    }

    @PostMapping("/login")
    public String login(@RequestParam String username, @RequestParam String password,
                        @RequestParam(required = false) String next, jakarta.servlet.http.HttpServletRequest request, Model model) {
        long wait = guard.secondsLocked(username);
        if (wait > 0) return loginError(model, "Bạn đã nhập sai " + com.vlib.service.LoginGuard.MAX_FAILS
                + " lần. Hãy thử lại sau " + Math.max(1, (wait + 59) / 60) + " phút.");
        SessionUser user;
        try {
            user = lib.authenticate(username, password);
        } catch (IllegalStateException locked) {      // tài khoản bị khóa
            return loginError(model, locked.getMessage());
        }
        if (user == null) {
            int left = guard.fail(username);
            return loginError(model, "Tên đăng nhập hoặc mật khẩu không đúng."
                    + (left == 0 ? " Đăng nhập bị tạm khóa 5 phút." : left <= 2 ? " Còn " + left + " lần thử." : ""));
        }
        guard.success(username);
        // Chống chiếm phiên (session fixation): bỏ phiên cũ, cấp phiên mới sau khi đăng nhập
        HttpSession old = request.getSession(false);
        if (old != null) old.invalidate();
        HttpSession session = request.getSession(true);
        session.setAttribute("user", user);
        session.setAttribute(com.vlib.filter.AuthFilter.PASSWORD_STAMP, lib.passwordStamp(user.getUsername()));
        if (next != null && next.startsWith("/") && !next.startsWith("//")) return "redirect:" + stripContext(next, session);
        return user.isStaff() ? "redirect:/admin" : "redirect:/account";
    }

    private String loginError(Model model, String message) {
        model.addAttribute("error", message);
        model.addAttribute("popularBooks", lib.popularBooks(6));
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerForm(Model model) {
        model.addAttribute("popularBooks", lib.popularBooks(6));
        model.addAttribute("faculties", Reader.FACULTIES);
        return "auth/register";
    }

    /** Đăng ký thẻ online: lưu đúng mật khẩu người dùng nhập (US-03). */
    @PostMapping("/register")
    public String register(@RequestParam String fullName, @RequestParam String email, @RequestParam String type,
                           @RequestParam(required = false) String phone, @RequestParam(required = false) String faculty,
                           @RequestParam(required = false) String studentCode,
                           @RequestParam(required = false) String gender, @RequestParam(required = false) String birthDate,
                           @RequestParam String password, @RequestParam String confirm, Model model) {
        FormErrors e = new FormErrors();
        if (e.required("fullName", fullName, "Họ và tên")) e.maxLength("fullName", fullName, 100, "Họ và tên");
        if (e.required("email", email, "Email")) e.email("email", email);
        e.phone("phone", phone);
        if (e.required("password", password, "Mật khẩu")) e.minLength("password", password, 6, "Mật khẩu");
        e.maxLength("password", password, 100, "Mật khẩu");
        e.maxLength("email", email, 150, "Email");
        e.maxLength("faculty", faculty, 100, "Khoa");
        if (!java.util.List.of("Sinh viên", "Giảng viên", "Cán bộ").contains(type)) e.add("type", "Hãy chọn đối tượng.");
        if (!password.equals(confirm)) e.add("confirm", "Mật khẩu nhập lại không khớp.");
        if (!e.getMap().containsKey("email") && lib.emailExists(email.trim(), null))
            e.add("email", "Email này đã được dùng cho một thẻ khác. Hãy đăng nhập hoặc dùng email khác.");
        Reader r = new Reader();
        r.setType(type);
        r.setStudentCode(studentCode == null ? "" : studentCode.trim());
        r.setGender(gender);
        r.setBirthDate(birthDate);
        com.vlib.controller.admin.ReaderAdminController.profile(e, r);
        if (!e.getMap().containsKey("studentCode") && lib.studentCodeExists(r.getStudentCode(), null))
            e.add("studentCode", "Mã này đã có thẻ thư viện. Hãy đăng nhập hoặc liên hệ thủ thư.");
        if (e.hasAny()) {
            model.addAttribute("errors", e.getMap());
            model.addAttribute("popularBooks", lib.popularBooks(6));
            model.addAttribute("faculties", Reader.FACULTIES);
            return "auth/register";
        }
        r.setName(fullName.trim());
        r.setEmail(email.trim());
        r.setPhone(phone == null ? "" : phone.trim());
        r.setFaculty(faculty == null ? "" : faculty);
        r.setClassName("");
        lib.addReader(r, password);
        return "redirect:/login?registered=1&username=" + java.net.URLEncoder.encode(email.trim(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /* ============ Quên mật khẩu (US-05) ============ */

    @GetMapping("/forgot-password")
    public String forgotForm() { return "auth/forgot"; }

    @PostMapping("/forgot-password")
    public String forgot(@RequestParam(defaultValue = "") String email, jakarta.servlet.http.HttpServletRequest request,
                         Model model, RedirectAttributes ra) {
        FormErrors e = new FormErrors();
        if (e.required("email", email, "Email")) e.email("email", email);
        if (e.hasAny()) {
            model.addAttribute("errors", e.getMap());
            return "auth/forgot";
        }
        // Link trong email: VLIB_BASE_URL (ví dụ https://thuvien.example.com) nếu có, không thì lấy theo yêu cầu hiện tại
        String base = com.vlib.config.AppConfig.get("VLIB_BASE_URL", "vlib.baseUrl", request.getScheme() + "://" + request.getServerName()
                + ((request.getServerPort() == 80 || request.getServerPort() == 443) ? "" : ":" + request.getServerPort())
                + request.getContextPath());
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        lib.requestPasswordReset(email.trim(), base);
        // Luôn báo chung một câu, không cho biết email có tồn tại hay không
        ra.addFlashAttribute("sent", true);
        ra.addFlashAttribute("toast", "Nếu email có trong hệ thống, link đặt lại mật khẩu đã được gửi. Link hết hạn sau 30 phút.");
        ra.addFlashAttribute("toastType", "info");
        return "redirect:/forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetForm(@RequestParam(defaultValue = "") String token, Model model) {
        model.addAttribute("token", token);
        model.addAttribute("valid", lib.resetTokenValid(token));
        return "auth/reset";
    }

    @PostMapping("/reset-password")
    public String reset(@RequestParam(defaultValue = "") String token, @RequestParam(defaultValue = "") String password,
                        @RequestParam(defaultValue = "") String confirm, Model model, RedirectAttributes ra) {
        FormErrors e = new FormErrors();
        if (e.required("password", password, "Mật khẩu mới")) e.minLength("password", password, 6, "Mật khẩu mới");
        e.maxLength("password", password, 100, "Mật khẩu mới");
        if (!password.equals(confirm)) e.add("confirm", "Mật khẩu nhập lại không khớp.");
        if (e.hasAny()) {
            model.addAttribute("errors", e.getMap());
            model.addAttribute("token", token);
            model.addAttribute("valid", lib.resetTokenValid(token));
            return "auth/reset";
        }
        if (!lib.resetPassword(token, password)) {
            model.addAttribute("token", token);
            model.addAttribute("valid", false);
            return "auth/reset";
        }
        ra.addFlashAttribute("toast", "Đã đặt mật khẩu mới. Hãy đăng nhập.");
        return "redirect:/login";
    }

    /**
     * Đăng xuất bằng POST (có mã CSRF) để trang lạ không thể đăng xuất người dùng
     * chỉ bằng một thẻ <img src=".../logout">. Gõ /logout trên thanh địa chỉ thì quay về trang chủ.
     */
    @PostMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/";
    }

    @GetMapping("/logout")
    public String logoutGet() {
        return "redirect:/";
    }

    /** "next" chứa cả context path (vd /vlib/admin) nên bỏ phần đầu trước khi redirect. */
    private String stripContext(String next, HttpSession session) {
        String ctx = session.getServletContext().getContextPath();
        return !ctx.isEmpty() && next.startsWith(ctx) ? next.substring(ctx.length()) : next;
    }
}
