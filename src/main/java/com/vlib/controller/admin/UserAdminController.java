package com.vlib.controller.admin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Paging;
import com.vlib.model.PageResult;
import com.vlib.model.SessionUser;
import com.vlib.model.UserAccount;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

/** Quản lý tài khoản người dùng. Chỉ ADMIN vào được (AuthFilter kiểm tra). US-07, 08, 09: thêm, xem, sửa họ tên / vai trò, khóa, đặt lại mật khẩu, xóa. */
@Controller
@RequestMapping("/admin/users")
public class UserAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String role,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                       Model model) {
        model.addAttribute("pg", lib.pageUsers(q, role, PageResult.safePage(page), PageResult.safeSize(size, 10)));
        model.addAttribute("pageBase", Paging.base("/admin/users", "q", q, "role", role));
        model.addAttribute("counts", lib.userCounts());
        model.addAttribute("q", q);
        model.addAttribute("role", role);
        return "admin/users/list";
    }

    /** Tạo tài khoản thủ thư / quản trị viên với mật khẩu tạm. */
    @PostMapping
    public String create(@RequestParam String username, @RequestParam String fullName, @RequestParam String role,
                         RedirectAttributes ra) {
        FormErrors e = new FormErrors();
        if (e.required("username", username, "Tên đăng nhập") && !username.trim().matches("[A-Za-z0-9._-]{3,30}"))
            e.add("username", "Tên đăng nhập 3–30 ký tự, chỉ gồm chữ không dấu, số, dấu chấm, gạch dưới.");
        if (!e.getMap().containsKey("username") && lib.usernameExists(username.trim()))
            e.add("username", "Tên đăng nhập " + username.trim() + " đã tồn tại.");
        e.required("fullName", fullName, "Họ và tên");
        e.maxLength("fullName", fullName, 100, "Họ và tên");
        if (e.hasAny()) return fail(ra, String.join(" ", e.getMap().values()));
        try {
            String temp = lib.createStaff(username, fullName, role);
            ra.addFlashAttribute("toast", "Đã tạo tài khoản " + username.trim() + ". Mật khẩu tạm: " + temp + " (chỉ hiện một lần, hãy gửi cho người dùng).");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    /** Sửa họ tên tài khoản thủ thư / quản trị viên. */
    @PostMapping("/{id}")
    public String rename(@PathVariable long id, @RequestParam String fullName, HttpSession session, RedirectAttributes ra) {
        FormErrors e = new FormErrors();
        e.required("fullName", fullName, "Họ và tên");
        e.maxLength("fullName", fullName, 100, "Họ và tên");
        if (e.hasAny()) return fail(ra, String.join(" ", e.getMap().values()));
        try {
            UserAccount u = lib.renameStaff(id, fullName);
            ra.addFlashAttribute("toast", "Đã lưu họ tên của " + u.getUsername() + ".");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    /** Xóa tài khoản thủ thư / quản trị viên. */
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        try {
            UserAccount u = lib.deleteStaff(actor(session), id);
            ra.addFlashAttribute("toast", "Đã xóa tài khoản " + u.getUsername() + ".");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/role")
    public String changeRole(@PathVariable long id, @RequestParam String role, HttpSession session, RedirectAttributes ra) {
        try {
            UserAccount u = lib.changeRole(actor(session), id, role);
            ra.addFlashAttribute("toast", "Đã đổi " + u.getUsername() + " thành " + u.getRoleLabel() + ".");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/toggle-lock")
    public String toggleLock(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        try {
            UserAccount u = lib.toggleUserLock(actor(session), id);
            ra.addFlashAttribute("toast", (u.isLocked() ? "Đã khóa" : "Đã mở khóa") + " tài khoản " + u.getUsername() + ".");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{id}/reset-password")
    public String resetPassword(@PathVariable long id, RedirectAttributes ra) {
        try {
            UserAccount u = lib.user(id);
            String temp = lib.resetUserPassword(id);
            ra.addFlashAttribute("toast", "Mật khẩu mới của " + (u == null ? "" : u.getUsername()) + ": " + temp + " (chỉ hiện một lần).");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    private static String actor(HttpSession session) {
        return ((SessionUser) session.getAttribute("user")).getUsername();
    }

    private static String fail(RedirectAttributes ra, String message) {
        ra.addFlashAttribute("toast", message);
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/users";
    }
}
