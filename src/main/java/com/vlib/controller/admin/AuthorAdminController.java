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
import com.vlib.model.Author;
import com.vlib.model.PageResult;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

/** Quản lý tác giả (Sprint 4): thêm, sửa, xóa tác giả không còn sách. */
@Controller
@RequestMapping("/admin/authors")
public class AuthorAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size, Model model) {
        PageResult<Author> pg = lib.pageAuthors(q, PageResult.safePage(page), PageResult.safeSize(size, 20));
        model.addAttribute("pg", pg);
        model.addAttribute("q", q);
        model.addAttribute("pageBase", Paging.base("/admin/authors", "q", q));
        return "admin/authors";
    }

    @PostMapping
    public String create(@RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String nationality,
                         @RequestParam(defaultValue = "") String bio, @RequestParam(defaultValue = "") String birthYear,
                         RedirectAttributes ra) {
        Author a = form(name, nationality, bio);
        String yearError = year(a, birthYear);
        if (yearError != null) return fail(ra, yearError);
        String error = validate(a, null);
        if (error != null) return fail(ra, error);
        lib.addAuthor(a);
        ra.addFlashAttribute("toast", "Đã thêm tác giả “" + a.getName() + "”.");
        return "redirect:/admin/authors";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @RequestParam(defaultValue = "") String name,
                         @RequestParam(defaultValue = "") String nationality, @RequestParam(defaultValue = "") String bio,
                         @RequestParam(defaultValue = "") String birthYear, RedirectAttributes ra) {
        if (lib.author(id) == null) return fail(ra, "Không tìm thấy tác giả.");
        Author a = form(name, nationality, bio);
        String yearError = year(a, birthYear);
        if (yearError != null) return fail(ra, yearError);
        a.setId(id);
        String error = validate(a, id);
        if (error != null) return fail(ra, error);
        lib.updateAuthor(a);
        ra.addFlashAttribute("toast", "Đã lưu tác giả “" + a.getName() + "”.");
        return "redirect:/admin/authors";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, RedirectAttributes ra) {
        try {
            lib.deleteAuthor(id);
            ra.addFlashAttribute("toast", "Đã xóa tác giả.");
        } catch (IllegalStateException e) {
            return fail(ra, e.getMessage());
        }
        return "redirect:/admin/authors";
    }

    private static Author form(String name, String nationality, String bio) {
        Author a = new Author();
        a.setName(name.trim().replaceAll("\\s+", " "));
        a.setNationality(nationality.isBlank() ? null : nationality.trim());
        a.setBio(bio.isBlank() ? null : bio.trim());
        return a;
    }

    /** Năm sinh: bỏ trống hoặc số từ 1000 đến năm nay. Trả về câu báo lỗi hoặc null. */
    private static String year(Author a, String text) {
        if (text == null || text.isBlank()) return null;
        try {
            int y = Integer.parseInt(text.trim());
            if (y < 1000 || y > java.time.Year.now().getValue()) return "Năm sinh phải từ 1000 đến năm nay.";
            a.setBirthYear(y);
            return null;
        } catch (NumberFormatException e) {
            return "Năm sinh phải là số.";
        }
    }

    /** Trả về câu báo lỗi đầu tiên, hoặc null nếu hợp lệ. */
    private String validate(Author a, Long id) {
        FormErrors e = new FormErrors();
        if (e.required("name", a.getName(), "Tên tác giả")) e.maxLength("name", a.getName(), 150, "Tên tác giả");
        if (a.getName().contains(",")) e.add("name", "Tên tác giả không được chứa dấu phẩy (dấu phẩy dùng để ngăn cách nhiều tác giả).");
        e.maxLength("nationality", a.getNationality(), 60, "Quốc tịch");
        e.maxLength("bio", a.getBio(), 5000, "Giới thiệu");
        if (!e.hasAny() && lib.authorNameExists(a.getName(), id)) e.add("name", "Đã có tác giả tên “" + a.getName() + "”.");
        return e.hasAny() ? String.join(" ", e.getMap().values()) : null;
    }

    private static String fail(RedirectAttributes ra, String message) {
        ra.addFlashAttribute("toast", message);
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/authors";
    }
}
