package com.vlib.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.SessionUser;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

/** Trang "Sách của tôi" của độc giả (AuthFilter đã bắt buộc đăng nhập). */
@Controller
public class AccountController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/account")
    public String account(HttpSession session, @org.springframework.web.bind.annotation.RequestParam(required = false) Integer page,
                          @org.springframework.web.bind.annotation.RequestParam(required = false) Integer size,
                          @org.springframework.web.bind.annotation.RequestParam(required = false) Integer ppage, Model model) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u.getReaderId() == null) return "redirect:/admin"; // thủ thư/quản trị không có thẻ độc giả
        long id = u.getReaderId();
        model.addAttribute("reader", lib.reader(id));
        model.addAttribute("activeLoans", lib.activeLoansOf(id));
        model.addAttribute("pg", com.vlib.model.PageResult.slice(lib.historyOf(id), com.vlib.model.PageResult.safePage(page),
                com.vlib.model.PageResult.safeSize(size, 10)));
        model.addAttribute("pageBase", Paging.base("/account", "ppage", ppage));
        model.addAttribute("reservations", lib.reservationsOf(id));
        // 5 yêu cầu đặt trước đã kết thúc gần nhất (đã nhận / hủy / hết hạn giữ)
        model.addAttribute("closedReservations", lib.pageReservations("", "", id, 1, 20).getItems().stream()
                .filter(x -> !x.isActive()).limit(5).toList());
        // Lịch sử nộp phí: bảng phân trang thứ hai (tham số ppage), giữ nguyên trang lịch sử mượn
        model.addAttribute("payPg", com.vlib.model.PageResult.slice(lib.paymentsOf(id), com.vlib.model.PageResult.safePage(ppage), 10));
        model.addAttribute("payBase", Paging.base("/account", "page", page, "size", size));
        model.addAttribute("unpaid", lib.loansOf(id).stream().filter(l -> l.getFineOwed() > 0).toList());
        model.addAttribute("recommended", lib.recommend(id, 4));
        return "account/index";
    }

    /** Thông tin cá nhân: độc giả tự sửa số điện thoại, giới tính, ngày sinh, địa chỉ. */
    @GetMapping("/account/profile")
    public String profile(HttpSession session, Model model) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u.getReaderId() == null) return "redirect:/admin/profile";
        model.addAttribute("reader", lib.reader(u.getReaderId()));
        return "account/profile";
    }

    @PostMapping("/account/profile")
    public String saveProfile(@org.springframework.web.bind.annotation.RequestParam(defaultValue = "") String phone,
                              @org.springframework.web.bind.annotation.RequestParam(defaultValue = "") String gender,
                              @org.springframework.web.bind.annotation.RequestParam(defaultValue = "") String birthDate,
                              @org.springframework.web.bind.annotation.RequestParam(defaultValue = "") String address,
                              HttpSession session, Model model, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u.getReaderId() == null) return "redirect:/admin/profile";
        FormErrors e = new FormErrors();
        e.phone("phone", phone);
        e.gender("gender", gender);
        e.birthDate("birthDate", birthDate);
        e.maxLength("address", address, 255, "Địa chỉ");
        if (e.hasAny()) {
            com.vlib.model.Reader r = lib.reader(u.getReaderId());
            com.vlib.model.Reader shown = new com.vlib.model.Reader();
            shown.setCode(r.getCode()); shown.setStudentCode(r.getStudentCode()); shown.setType(r.getType()); shown.setName(r.getName());
            shown.setEmail(r.getEmail()); shown.setFaculty(r.getFaculty()); shown.setClassName(r.getClassName());
            shown.setExpiryDate(r.getExpiryDate());
            shown.setPhone(phone); shown.setGender(gender); shown.setBirthDate(birthDate); shown.setAddress(address);
            model.addAttribute("reader", shown);
            model.addAttribute("errors", e.getMap());
            return "account/profile";
        }
        lib.updateOwnProfile(u.getReaderId(), phone, gender, birthDate, address);
        ra.addFlashAttribute("toast", "Đã lưu thông tin cá nhân.");
        return "redirect:/account";
    }

    /** Độc giả tự hủy đặt trước (US-31). */
    @PostMapping("/account/reservations/{id}/cancel")
    public String cancelReservation(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        try {
            if (u.getReaderId() == null) throw new IllegalStateException("Tài khoản này không có thẻ độc giả.");
            lib.cancelReservation(id, u.getReaderId());
            ra.addFlashAttribute("toast", "Đã hủy yêu cầu đặt trước.");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:/account";
    }

    @PostMapping("/account/loans/{loanId}/renew")
    public String renew(@PathVariable long loanId, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        var loan = lib.loan(loanId);
        String err = loan == null || u.getReaderId() == null || loan.getReader().getId() != u.getReaderId()
                ? "Không tìm thấy phiếu mượn." : lib.renewError(loan);
        boolean ok = err == null && lib.renew(loanId, u.getReaderId());
        ra.addFlashAttribute("toast", ok ? "Đã gia hạn thêm " + lib.getSettings().getLoanDays() + " ngày."
                : "Không gia hạn được: " + (err == null ? "phiếu vừa thay đổi, hãy thử lại." : err));
        ra.addFlashAttribute("toastType", ok ? "success" : "error");
        return "redirect:/account";
    }

    /** Đổi mật khẩu: dùng cho cả độc giả, thủ thư và admin (US-04). */
    @GetMapping("/account/password")
    public String passwordForm() {
        return "account/password";
    }

    @PostMapping("/account/password")
    public String changePassword(@RequestParam String oldPassword, @RequestParam String newPassword,
                                 @RequestParam String confirm, HttpSession session, Model model, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        FormErrors e = new FormErrors();
        e.required("oldPassword", oldPassword, "Mật khẩu hiện tại");
        if (e.required("newPassword", newPassword, "Mật khẩu mới")) e.minLength("newPassword", newPassword, 6, "Mật khẩu mới");
        if (!e.getMap().containsKey("newPassword") && newPassword.equals(oldPassword))
            e.add("newPassword", "Mật khẩu mới phải khác mật khẩu hiện tại.");
        if (!newPassword.equals(confirm)) e.add("confirm", "Mật khẩu nhập lại không khớp.");
        if (!e.hasAny() && !lib.changePassword(u.getUsername(), oldPassword, newPassword))
            e.add("oldPassword", "Mật khẩu hiện tại không đúng.");
        if (e.hasAny()) {
            model.addAttribute("errors", e.getMap());
            return "account/password";
        }
        // Phiên đang dùng giữ đăng nhập; các phiên khác của tài khoản này (máy khác) bị đăng xuất ở lần bấm tiếp theo
        session.setAttribute(com.vlib.filter.AuthFilter.PASSWORD_STAMP, lib.passwordStamp(u.getUsername()));
        ra.addFlashAttribute("toast", "Đã đổi mật khẩu. Các thiết bị khác đang đăng nhập tài khoản này sẽ bị đăng xuất.");
        return u.isStaff() ? "redirect:/admin" : "redirect:/account";
    }
}
