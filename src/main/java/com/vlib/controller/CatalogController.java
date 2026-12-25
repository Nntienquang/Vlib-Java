package com.vlib.controller;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.Book;
import com.vlib.model.PageResult;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;

import jakarta.servlet.http.HttpSession;

@Controller
public class CatalogController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/books")
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String cat,
                       @RequestParam(defaultValue = "relevant") String sort, @RequestParam(required = false) String avail,
                       @RequestParam(required = false) Integer page, Model model) {
        PageResult<Book> pg = lib.pageBooks(q, cat, sort, avail != null, PageResult.safePage(page), 12);
        model.addAttribute("pg", pg);
        model.addAttribute("books", pg.getItems());
        model.addAttribute("total", pg.getTotal());
        model.addAttribute("pageBase", Paging.base("/books", "q", q, "cat", cat, "sort", sort, "avail", avail == null ? null : "1"));
        model.addAttribute("totalAll", lib.getBooks().size());
        model.addAttribute("q", q);
        model.addAttribute("cat", cat);
        model.addAttribute("sort", sort);
        model.addAttribute("avail", avail != null);
        model.addAttribute("categoryCounts", lib.categoryCounts());
        return "catalog/list";
    }

    @GetMapping("/books/{id}")
    public String detail(@PathVariable long id, @RequestParam(required = false) Integer page, HttpSession session, Model model) {
        Book book = lib.book(id);
        if (book == null) return "error/404";
        model.addAttribute("book", book);
        model.addAttribute("copies", lib.copiesOf(id));
        model.addAttribute("related", lib.related(book, 6));
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u != null && u.getReaderId() != null) {
            model.addAttribute("myReservation", lib.reservationFor(u.getReaderId(), id));
            model.addAttribute("myReview", lib.myReview(id, u.getReaderId()));
            model.addAttribute("canReview", lib.canReview(u.getReaderId(), id));
        }
        // Đánh giá: 5 mỗi trang, mới nhất trước
        model.addAttribute("pg", com.vlib.model.PageResult.slice(lib.reviewsOf(id), com.vlib.model.PageResult.safePage(page), 5));
        model.addAttribute("pageBase", "/books/" + id + "?");
        return "catalog/detail";
    }

    @PostMapping("/books/{id}/reserve")
    public String reserve(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u == null) return "redirect:/login?next=/books/" + id;
        if (u.getReaderId() == null) {
            ra.addFlashAttribute("toast", "Tài khoản thủ thư không đặt trước được, hãy dùng tài khoản độc giả.");
            ra.addFlashAttribute("toastType", "info");
            return "redirect:/books/" + id;
        }
        try {
            var r = lib.reserve(id, u.getReaderId());
            if (com.vlib.model.Reservation.READY.equals(r.getStatus())) {
                ra.addFlashAttribute("toast", "Đã giữ sách cho bạn. Mang thẻ đến quầy nhận trước hết ngày "
                        + r.holdUntil(lib.getSettings().getReserveHoldDays()) + ". Xem ở Sách của tôi.");
                ra.addFlashAttribute("toastType", "success");
            } else {
                ra.addFlashAttribute("toast", "Đã đặt trước. Bạn đứng thứ " + r.getPosition() + " trong hàng chờ, sẽ có email khi sách về.");
            }
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:/books/" + id;
    }

    /** Độc giả đã từng mượn sách thì được chấm 1–5 sao và viết nhận xét; gửi lại thì sửa đánh giá cũ. */
    @PostMapping("/books/{id}/review")
    public String review(@PathVariable long id, @RequestParam(required = false) Integer stars,
                         @RequestParam(defaultValue = "") String comment, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u == null) return "redirect:/login?next=/books/" + id;
        if (u.getReaderId() == null) return toast(ra, id, "Chỉ độc giả mới đánh giá được sách.", "info");
        String error = lib.saveReview(id, u.getReaderId(), stars, comment);
        if (error != null) return toast(ra, id, error, "error");
        return toast(ra, id, "Cảm ơn bạn đã đánh giá sách.", "success");
    }

    @PostMapping("/books/{id}/review/delete")
    public String deleteReview(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        if (u == null) return "redirect:/login?next=/books/" + id;
        if (u.getReaderId() == null || !lib.deleteMyReview(id, u.getReaderId()))
            return toast(ra, id, "Bạn chưa có đánh giá nào cho sách này.", "info");
        return toast(ra, id, "Đã xóa đánh giá của bạn.", "success");
    }

    private static String toast(RedirectAttributes ra, long bookId, String message, String type) {
        ra.addFlashAttribute("toast", message);
        ra.addFlashAttribute("toastType", type);
        return "redirect:/books/" + bookId + "#reviews";
    }
}
