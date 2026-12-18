package com.vlib.controller.admin;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Paging;
import com.vlib.model.PageResult;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

/**
 * Quản lý đặt trước (US-30..32): hàng chờ, sách đang giữ chờ lấy, lịch sử đã nhận / đã hủy / hết hạn giữ.
 * Có phân trang, lọc theo trạng thái, tìm theo độc giả hoặc tên sách.
 */
@Controller
public class ReservationAdminController {

    private static final java.util.Set<String> STATUSES = java.util.Set.of("WAITING", "READY", "FULFILLED", "CANCELLED", "EXPIRED");

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/reservations")
    public String list(@RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size, Model model) {
        if (!STATUSES.contains(status)) status = "";
        model.addAttribute("pg", lib.pageReservations(status, q, null, PageResult.safePage(page), PageResult.safeSize(size, 20)));
        model.addAttribute("counts", lib.reservationCounts());
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        model.addAttribute("holdDays", lib.getSettings().getReserveHoldDays());
        model.addAttribute("pageBase", Paging.base("/admin/reservations", "status", status, "q", q));
        String back = Paging.base("/admin/reservations", "status", status, "q", q, "page", page, "size", size);
        model.addAttribute("back", back.substring(0, back.length() - 1));
        return "admin/reservations";
    }

    @PostMapping("/admin/reservations/{id}/cancel")
    public String cancel(@PathVariable long id, @RequestParam(defaultValue = "/admin/reservations") String back,
                         HttpSession session, RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("toast", lib.cancelReservation(id, null, ((SessionUser) session.getAttribute("user")).getUsername()));
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:" + (back.startsWith("/admin/reservations") || back.startsWith("/admin/readers/") ? LoanAdminController.safeBack(back) : "/admin/reservations");
    }
}
