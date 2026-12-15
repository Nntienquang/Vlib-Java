package com.vlib.controller.admin;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.Settings;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

/** Cài đặt quy định mượn trả (chỉ Quản trị viên). */
@Controller
public class SettingsController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/settings")
    public String form(Model model) {
        model.addAttribute("mailEnabled", lib.getMail().isEnabled());
        return "admin/settings";
    }

    /** Nhận dạng chuỗi rồi tự kiểm tra, để ô bỏ trống hay gõ chữ báo lỗi rõ ràng thay vì trang lỗi 400. */
    @PostMapping("/admin/settings")
    public String save(@RequestParam Map<String, String> p, Model model, RedirectAttributes ra) {
        FormErrors e = new FormErrors();
        Map<String, Integer> v = new LinkedHashMap<>();
        num(e, v, p, "loanDays", "Số ngày mượn", 1, 180);
        num(e, v, p, "maxBooks", "Số cuốn tối đa", 1, 50);
        num(e, v, p, "finePerDay", "Phí trễ mỗi ngày", 0, 1_000_000);
        num(e, v, p, "renewTimes", "Số lần gia hạn", 0, 10);
        num(e, v, p, "reserveHoldDays", "Số ngày giữ sách đặt trước", 1, 30);
        num(e, v, p, "remindBeforeDays", "Nhắc trước hạn", 0, 30);
        String email = p.getOrDefault("email", "").trim();
        if (e.required("email", email, "Email liên hệ")) { e.email("email", email); e.maxLength("email", email, 150, "Email liên hệ"); }
        if (e.hasAny()) {
            model.addAttribute("errors", e.getMap());
            model.addAttribute("form", p);
            model.addAttribute("mailEnabled", lib.getMail().isEnabled());
            model.addAttribute("toast", "Có " + e.getMap().size() + " ô cần sửa trước khi lưu.");
            model.addAttribute("toastType", "error");
            return "admin/settings";
        }
        Settings s = lib.getSettings();
        s.setLoanDays(v.get("loanDays"));
        s.setMaxBooks(v.get("maxBooks"));
        s.setFinePerDay(v.get("finePerDay"));
        s.setRenewTimes(v.get("renewTimes"));
        s.setReserveHoldDays(v.get("reserveHoldDays"));
        s.setRemindBeforeDays(v.get("remindBeforeDays"));
        s.setEmail(email);
        lib.saveSettings();   // lưu vào bảng settings trong MySQL
        ra.addFlashAttribute("toast", "Đã lưu cài đặt: mượn " + s.getLoanDays() + " ngày, tối đa " + s.getMaxBooks()
                + " cuốn, phí trễ " + com.vlib.service.Fmt.money(s.getFinePerDay()) + "/ngày.");
        return "redirect:/admin/settings";
    }

    private static void num(FormErrors e, Map<String, Integer> out, Map<String, String> p, String key, String label, int min, int max) {
        String raw = p.getOrDefault(key, "").trim().replace(".", "");
        if (!e.required(key, raw, label)) return;
        try {
            int n = Integer.parseInt(raw);
            e.range(key, n, min, max, label);
            out.put(key, n);
        } catch (NumberFormatException ex) {
            e.add(key, label + " phải là số nguyên.");
        }
    }
}
