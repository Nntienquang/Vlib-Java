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

import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

/** Thêm / sửa / xóa chủ đề sách (US-10, quy tắc BR-18). */
@Controller
@RequestMapping("/admin/categories")
public class CategoryAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size, Model model) {
        String k = LibraryService.normalize(q);
        java.util.List<java.util.Map<String, Object>> all = lib.categoriesWithCount().stream()
                .filter(c -> k.isEmpty() || LibraryService.normalize(String.valueOf(c.get("name"))).contains(k)
                        || String.valueOf(c.get("slug")).contains(k))
                .toList();
        model.addAttribute("pg", com.vlib.model.PageResult.slice(all, com.vlib.model.PageResult.safePage(page),
                com.vlib.model.PageResult.safeSize(size, 20)));
        model.addAttribute("totalCategories", lib.getCategories().size());
        model.addAttribute("q", q);
        model.addAttribute("pageBase", com.vlib.controller.Paging.base("/admin/categories", "q", q));
        return "admin/categories";
    }

    @PostMapping
    public String create(@RequestParam String name, @RequestParam(defaultValue = "") String slug,
                         @RequestParam(defaultValue = "") String description, RedirectAttributes ra) {
        String n = name == null ? "" : name.trim();
        String s = slug.isBlank() ? LibraryService.slugify(n) : slug.trim().toLowerCase();
        FormErrors e = new FormErrors();
        if (e.required("name", n, "Tên chủ đề")) e.maxLength("name", n, 100, "Tên chủ đề");
        if (!s.matches("[a-z0-9-]{2,30}")) e.add("slug", "Mã chủ đề 2–30 ký tự, chỉ gồm chữ thường không dấu, số và dấu gạch ngang.");
        else if (lib.categoryExists(s)) e.add("slug", "Mã " + s + " đã tồn tại.");
        if (!n.isEmpty() && lib.categoryNameExists(n, null)) e.add("name", "Đã có chủ đề tên “" + n + "”.");
        e.maxLength("description", description, 255, "Mô tả");
        if (e.hasAny()) return fail(ra, String.join(" ", e.getMap().values()));
        lib.addCategory(s, n, description);
        ra.addFlashAttribute("toast", "Đã thêm chủ đề “" + n + "”.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/{slug}")
    public String rename(@PathVariable String slug, @RequestParam String name,
                         @RequestParam(defaultValue = "") String description, RedirectAttributes ra) {
        String n = name == null ? "" : name.trim();
        FormErrors e = new FormErrors();
        if (e.required("name", n, "Tên chủ đề")) e.maxLength("name", n, 100, "Tên chủ đề");
        if (!lib.categoryExists(slug)) e.add("slug", "Không tìm thấy chủ đề.");
        else if (!n.isEmpty() && lib.categoryNameExists(n, slug)) e.add("name", "Đã có chủ đề tên “" + n + "”.");
        e.maxLength("description", description, 255, "Mô tả");
        if (e.hasAny()) return fail(ra, String.join(" ", e.getMap().values()));
        lib.renameCategory(slug, n, description);
        ra.addFlashAttribute("toast", "Đã lưu chủ đề “" + n + "”.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/{slug}/delete")
    public String delete(@PathVariable String slug, RedirectAttributes ra) {
        try {
            lib.deleteCategory(slug);
            ra.addFlashAttribute("toast", "Đã xóa chủ đề.");
        } catch (IllegalStateException ex) {
            return fail(ra, ex.getMessage());
        }
        return "redirect:/admin/categories";
    }

    private static String fail(RedirectAttributes ra, String message) {
        ra.addFlashAttribute("toast", message);
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/categories";
    }
}
