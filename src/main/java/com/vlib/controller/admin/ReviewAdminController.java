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
import com.vlib.model.Review;
import com.vlib.service.LibraryService;

/** Kiểm duyệt đánh giá (Sprint 4): xem, ẩn/hiện nhận xét không phù hợp, xóa. */
@Controller
@RequestMapping("/admin/reviews")
public class ReviewAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer stars,
                       @RequestParam(defaultValue = "") String status, @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size, Model model) {
        if (stars != null && (stars < 1 || stars > 5)) stars = null;
        if (!status.equals("VISIBLE") && !status.equals("HIDDEN")) status = "";
        PageResult<Review> pg = lib.pageReviews(q, stars, status, PageResult.safePage(page), PageResult.safeSize(size, 20));
        model.addAttribute("pg", pg);
        model.addAttribute("q", q);
        model.addAttribute("stars", stars);
        model.addAttribute("status", status);
        model.addAttribute("pageBase", Paging.base("/admin/reviews", "q", q, "stars", stars == null ? null : stars.toString(), "status", status));
        return "admin/reviews";
    }

    @PostMapping("/{id}/hide")
    public String hide(@PathVariable long id, @RequestParam(defaultValue = "") String back, RedirectAttributes ra) {
        return setHidden(id, true, back, ra);
    }

    @PostMapping("/{id}/show")
    public String show(@PathVariable long id, @RequestParam(defaultValue = "") String back, RedirectAttributes ra) {
        return setHidden(id, false, back, ra);
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, @RequestParam(defaultValue = "") String back, RedirectAttributes ra) {
        Review r = lib.review(id);
        if (r == null) return fail(ra, back);
        lib.deleteReview(id);
        ra.addFlashAttribute("toast", "Đã xóa đánh giá của " + r.getReaderName() + " cho “" + r.getBookTitle() + "”.");
        return "redirect:" + back(back);
    }

    private String setHidden(long id, boolean hidden, String back, RedirectAttributes ra) {
        Review r = lib.review(id);
        if (r == null) return fail(ra, back);
        lib.setReviewHidden(id, hidden);
        ra.addFlashAttribute("toast", (hidden ? "Đã ẩn" : "Đã hiện lại") + " đánh giá của " + r.getReaderName() + " cho “" + r.getBookTitle() + "”.");
        return "redirect:" + back(back);
    }

    private static String fail(RedirectAttributes ra, String back) {
        ra.addFlashAttribute("toast", "Không tìm thấy đánh giá.");
        ra.addFlashAttribute("toastType", "error");
        return "redirect:" + back(back);
    }

    /** Quay lại đúng trang danh sách đang xem (giữ bộ lọc); chỉ nhận đường dẫn /admin/reviews để tránh chuyển hướng ra ngoài. */
    static String back(String back) {
        if (back == null || !back.startsWith("/admin/reviews") || back.contains("//") || back.contains("\r") || back.contains("\n"))
            return "/admin/reviews";
        return back;
    }
}
