package com.vlib.controller.admin;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.model.BookCopy;
import com.vlib.service.LibraryService;

/** Bản sao: tình trạng (US-14), xóa bản nhập nhầm, in tờ nhãn QR khổ A4 (US-44). */
@Controller
public class LabelController {

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/labels")
    public String labels(@RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status,
                         @RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size, Model model) {
        List<BookCopy> all = lib.filterCopies(bookId, status, q);
        model.addAttribute("pg", com.vlib.model.PageResult.slice(all, com.vlib.model.PageResult.safePage(page),
                com.vlib.model.PageResult.safeSize(size, 20)));
        model.addAttribute("books", lib.getBooks());
        model.addAttribute("bookId", bookId);
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        model.addAttribute("pageBase", com.vlib.controller.Paging.base("/admin/labels", "bookId", bookId, "status", status, "q", q));
        model.addAttribute("printAllUrl", com.vlib.controller.Paging.base("/admin/labels/print", "bookId", bookId, "status", status, "q", q));
        return "admin/labels";
    }

    /** Đánh dấu Hỏng / Mất / Thanh lý hoặc Khôi phục (GOOD). */
    @PostMapping("/admin/labels/{code}/condition")
    public String condition(@PathVariable String code, @RequestParam String condition,
                            @RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status,
                            @RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer page,
                            RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("toast", lib.setCopyCondition(code, condition));
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return back(bookId, status, q, page);
    }

    @PostMapping("/admin/labels/{code}/delete")
    public String delete(@PathVariable String code, @RequestParam(required = false) Long bookId,
                         @RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q,
                         @RequestParam(required = false) Integer page, RedirectAttributes ra) {
        try {
            lib.deleteCopy(code);
            ra.addFlashAttribute("toast", "Đã xóa bản sao " + code + ".");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return back(bookId, status, q, page);
    }

    /**
     * Trang in tờ nhãn: lưới 4 cột khổ A4, mã QR 3,2 cm. Mở hộp thoại in ngay,
     * chọn "Lưu dưới dạng PDF" để có file PDF (không cần thư viện PDF phía server).
     * codes = các mã đã tích chọn (cách nhau dấu phẩy); không có thì in theo bộ lọc.
     */
    @GetMapping("/admin/labels/print")
    public String print(@RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status,
                        @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String codes, Model model) {
        List<BookCopy> list = lib.filterCopies(bookId, status, q).stream()
                .filter(c -> !BookCopy.RETIRED.equals(c.getCondition()) && !BookCopy.LOST.equals(c.getCondition()))
                .toList();
        if (!codes.isBlank()) {
            Set<String> pick = Arrays.stream(codes.split(",")).map(String::trim).map(String::toUpperCase).collect(Collectors.toSet());
            list = list.stream().filter(c -> pick.contains(c.getCode().toUpperCase())).toList();
        }
        model.addAttribute("copies", list);
        return "admin/labels-print";
    }

    /** Giữ đường dẫn cũ /admin/labels/pdf: chuyển sang trang in. */
    @GetMapping("/admin/labels/pdf")
    public String pdf(@RequestParam(required = false) Long bookId) {
        return "redirect:/admin/labels/print" + (bookId == null ? "" : "?bookId=" + bookId);
    }

    private static String back(Long bookId, String status, String q, Integer page) {
        if (!status.matches("[A-Z]{0,12}")) status = "";   // chỉ nhận mã trạng thái hợp lệ
        String url = com.vlib.controller.Paging.base("/admin/labels", "bookId", bookId, "status", status, "q", q, "page", page);
        return "redirect:" + url.substring(0, url.length() - 1);
    }
}
