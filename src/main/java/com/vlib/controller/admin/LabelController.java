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
    public String labels(@RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status, Model model) {
        model.addAttribute("copies", lib.filterCopies(bookId, status));
        model.addAttribute("books", lib.getBooks());
        model.addAttribute("bookId", bookId);
        model.addAttribute("status", status);
        return "admin/labels";
    }

    /** Đánh dấu Hỏng / Mất / Thanh lý hoặc Khôi phục (GOOD). */
    @PostMapping("/admin/labels/{code}/condition")
    public String condition(@PathVariable String code, @RequestParam String condition,
                            @RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status,
                            RedirectAttributes ra) {
        try {
            ra.addFlashAttribute("toast", lib.setCopyCondition(code, condition));
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return back(bookId, status);
    }

    @PostMapping("/admin/labels/{code}/delete")
    public String delete(@PathVariable String code, @RequestParam(required = false) Long bookId,
                         @RequestParam(defaultValue = "") String status, RedirectAttributes ra) {
        try {
            lib.deleteCopy(code);
            ra.addFlashAttribute("toast", "Đã xóa bản sao " + code + ".");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return back(bookId, status);
    }

    /**
     * Trang in tờ nhãn: lưới 4 cột khổ A4, mã QR 3,2 cm. Mở hộp thoại in ngay,
     * chọn "Lưu dưới dạng PDF" để có file PDF (không cần thư viện PDF phía server).
     * codes = các mã đã tích chọn (cách nhau dấu phẩy); không có thì in theo bộ lọc.
     */
    @GetMapping("/admin/labels/print")
    public String print(@RequestParam(required = false) Long bookId, @RequestParam(defaultValue = "") String status,
                        @RequestParam(defaultValue = "") String codes, Model model) {
        List<BookCopy> list = lib.filterCopies(bookId, status).stream()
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

    private static String back(Long bookId, String status) {
        if (!status.matches("[A-Z]{0,12}")) status = "";   // chỉ nhận mã trạng thái hợp lệ
        StringBuilder sb = new StringBuilder("redirect:/admin/labels");
        if (bookId != null) sb.append("?bookId=").append(bookId);
        if (!status.isBlank()) sb.append(bookId == null ? "?" : "&").append("status=").append(status);
        return sb.toString();
    }
}
