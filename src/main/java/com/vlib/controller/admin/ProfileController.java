package com.vlib.controller.admin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.SessionUser;
import com.vlib.model.UserAccount;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

/** Hồ sơ của tôi (thủ thư, quản trị viên): xem mã nhân viên, sửa email, điện thoại, ngày sinh. Chức vụ do quản trị viên đặt. */
@Controller
public class ProfileController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/profile")
    public String view(HttpSession session, Model model) {
        model.addAttribute("me", lib.userByUsername(me(session).getUsername()));
        return "admin/profile";
    }

    @PostMapping("/admin/profile")
    public String save(@ModelAttribute UserAccount form, HttpSession session, Model model, RedirectAttributes ra) {
        UserAccount cur = lib.userByUsername(me(session).getUsername());
        FormErrors e = new FormErrors();
        UserAdminController.staffErrors(e, form);
        if (!e.hasAny()) {
            try {
                lib.updateStaff(cur.getId(), form, true);
                ra.addFlashAttribute("toast", "Đã lưu hồ sơ của bạn.");
                return "redirect:/admin/profile";
            } catch (IllegalStateException ex) {
                e.add("email", ex.getMessage());
            }
        }
        form.setUsername(cur.getUsername());
        form.setStaffCode(cur.getStaffCode());
        form.setRole(cur.getRole());
        form.setPosition(cur.getPosition());
        form.setCreatedAt(cur.getCreatedAt());
        form.setLastLoginAt(cur.getLastLoginAt());
        form.setHue(cur.getHue());
        model.addAttribute("me", form);
        model.addAttribute("errors", e.getMap());
        return "admin/profile";
    }

    private static SessionUser me(HttpSession session) {
        return (SessionUser) session.getAttribute("user");
    }
}
