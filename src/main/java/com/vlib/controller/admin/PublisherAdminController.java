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
import com.vlib.model.Publisher;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;

/** Quản lý nhà xuất bản (Sprint 4): thêm, sửa thông tin liên hệ, xóa nhà xuất bản không còn sách. */
@Controller
@RequestMapping("/admin/publishers")
public class PublisherAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Integer page,
                       @RequestParam(required = false) Integer size, Model model) {
        PageResult<Publisher> pg = lib.pagePublishers(q, PageResult.safePage(page), PageResult.safeSize(size, 20));
        model.addAttribute("pg", pg);
        model.addAttribute("q", q);
        model.addAttribute("pageBase", Paging.base("/admin/publishers", "q", q));
        return "admin/publishers";
    }

    @PostMapping
    public String create(@RequestParam(defaultValue = "") String name, @RequestParam(defaultValue = "") String address,
                         @RequestParam(defaultValue = "") String phone, @RequestParam(defaultValue = "") String email,
                         @RequestParam(defaultValue = "") String website, RedirectAttributes ra) {
        Publisher p = form(name, address, phone, email, website);
        String error = validate(p, null);
        if (error != null) return fail(ra, error);
        lib.addPublisher(p);
        ra.addFlashAttribute("toast", "Đã thêm nhà xuất bản “" + p.getName() + "”.");
        return "redirect:/admin/publishers";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @RequestParam(defaultValue = "") String name,
                         @RequestParam(defaultValue = "") String address, @RequestParam(defaultValue = "") String phone,
                         @RequestParam(defaultValue = "") String email, @RequestParam(defaultValue = "") String website,
                         RedirectAttributes ra) {
        if (lib.publisher(id) == null) return fail(ra, "Không tìm thấy nhà xuất bản.");
        Publisher p = form(name, address, phone, email, website);
        p.setId(id);
        String error = validate(p, id);
        if (error != null) return fail(ra, error);
        lib.updatePublisher(p);
        ra.addFlashAttribute("toast", "Đã lưu nhà xuất bản “" + p.getName() + "”.");
        return "redirect:/admin/publishers";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, RedirectAttributes ra) {
        try {
            lib.deletePublisher(id);
            ra.addFlashAttribute("toast", "Đã xóa nhà xuất bản.");
        } catch (IllegalStateException e) {
            return fail(ra, e.getMessage());
        }
        return "redirect:/admin/publishers";
    }

    private static Publisher form(String name, String address, String phone, String email, String website) {
        Publisher p = new Publisher();
        p.setName(name.trim().replaceAll("\\s+", " "));
        p.setAddress(address.isBlank() ? null : address.trim());
        p.setPhone(phone.isBlank() ? null : phone.trim());
        p.setEmail(email.isBlank() ? null : email.trim());
        p.setWebsite(website.isBlank() ? null : website.trim());
        return p;
    }

    private String validate(Publisher p, Long id) {
        FormErrors e = new FormErrors();
        if (e.required("name", p.getName(), "Tên nhà xuất bản")) e.maxLength("name", p.getName(), 150, "Tên nhà xuất bản");
        e.maxLength("address", p.getAddress(), 255, "Địa chỉ");
        e.phone("phone", p.getPhone());
        e.email("email", p.getEmail());
        e.maxLength("email", p.getEmail(), 150, "Email");
        // Chỉ nhận http:// hoặc https:// để liên kết không thể chạy mã (ví dụ javascript:...)
        if (p.getWebsite() != null && !p.getWebsite().matches("(?i)https?://[^\\s\"'<>]{3,250}"))
            e.add("website", "Website phải bắt đầu bằng http:// hoặc https://.");
        if (!e.hasAny() && lib.publisherNameExists(p.getName(), id)) e.add("name", "Đã có nhà xuất bản tên “" + p.getName() + "”.");
        return e.hasAny() ? String.join(" ", e.getMap().values()) : null;
    }

    private static String fail(RedirectAttributes ra, String message) {
        ra.addFlashAttribute("toast", message);
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/publishers";
    }
}
