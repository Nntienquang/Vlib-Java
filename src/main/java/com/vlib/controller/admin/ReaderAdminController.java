package com.vlib.controller.admin;

import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Download;
import com.vlib.controller.Paging;
import com.vlib.model.Loan;
import com.vlib.model.PageResult;
import com.vlib.model.Reader;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;
import com.vlib.service.excel.XlsxWriter;

/** Quản lý độc giả: danh sách, cấp thẻ, hồ sơ, sửa, gia hạn thẻ, khóa, xóa, in thẻ, biên nhận. */
@Controller
@RequestMapping("/admin/readers")
public class ReaderAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String status,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                       Model model) {
        model.addAttribute("pg", lib.pageReaders(q, status, PageResult.safePage(page), PageResult.safeSize(size, 10)));
        model.addAttribute("pageBase", Paging.base("/admin/readers", "q", q, "status", status));
        model.addAttribute("exportBase", Paging.base("/admin/readers/export", "q", q, "status", status));
        model.addAttribute("counts", lib.readerCounts());
        model.addAttribute("q", q);
        model.addAttribute("status", status);
        model.addAttribute("faculties", Reader.FACULTIES);
        return "admin/readers/list";
    }

    @PostMapping
    public String create(@ModelAttribute Reader form, RedirectAttributes ra) {
        FormErrors e = validate(form);
        if (e.hasAny()) return error(ra, String.join(" ", e.getMap().values()), "redirect:/admin/readers");
        try {
            Reader r = lib.addReader(form);
            ra.addFlashAttribute("toast", "Đã cấp thẻ " + r.getCode() + " cho " + r.getName() + ". Mật khẩu đăng nhập mặc định: 123456.");
        } catch (IllegalStateException ex) {
            return error(ra, ex.getMessage(), "redirect:/admin/readers");
        }
        return "redirect:/admin/readers";
    }

    /** Hồ sơ độc giả (US-21): đang mượn, lịch sử, phí, đặt trước. */
    @GetMapping("/{id}")
    public String detail(@PathVariable long id, @RequestParam(required = false) Integer page,
                         @RequestParam(required = false) Integer size, @RequestParam(required = false) Integer ppage, Model model) {
        Reader r = lib.reader(id);
        if (r == null) return "redirect:/admin/readers";
        List<Loan> all = lib.loansOf(id);
        List<Loan> history = all.stream().filter(l -> l.getReturnOn() != null)
                .sorted(java.util.Comparator.comparing(Loan::getReturnOn).reversed().thenComparing(Loan::getId, java.util.Comparator.reverseOrder()))
                .toList();
        model.addAttribute("reader", r);
        model.addAttribute("activeLoans", lib.activeLoansOf(id));
        model.addAttribute("pg", com.vlib.model.PageResult.slice(history, com.vlib.model.PageResult.safePage(page),
                com.vlib.model.PageResult.safeSize(size, 10)));
        model.addAttribute("pageBase", com.vlib.controller.Paging.base("/admin/readers/" + id, "ppage", ppage));
        model.addAttribute("reservations", lib.reservationsOf(id));
        model.addAttribute("payPg", com.vlib.model.PageResult.slice(lib.paymentsOf(id), com.vlib.model.PageResult.safePage(ppage), 10));
        model.addAttribute("payBase", com.vlib.controller.Paging.base("/admin/readers/" + id, "page", page, "size", size));
        model.addAttribute("canBorrow", lib.canBorrow(r));
        model.addAttribute("faculties", Reader.FACULTIES);
        return "admin/readers/detail";
    }

    /** Sửa thông tin (US-18). Mã thẻ không sửa được. */
    @PostMapping("/{id}")
    public String update(@PathVariable long id, @ModelAttribute Reader form, RedirectAttributes ra) {
        String back = "redirect:/admin/readers/" + id;
        FormErrors e = validate(form);
        if (e.hasAny()) return error(ra, String.join(" ", e.getMap().values()), back);
        try {
            Reader r = lib.updateReader(id, form);
            ra.addFlashAttribute("toast", "Đã lưu thông tin thẻ " + r.getCode() + ".");
        } catch (IllegalStateException ex) {
            return error(ra, ex.getMessage(), back);
        }
        return back;
    }

    /** Gia hạn thẻ thêm 1 năm (US-19). */
    @PostMapping("/{id}/renew-card")
    public String renewCard(@PathVariable long id, RedirectAttributes ra) {
        try {
            Reader r = lib.renewCard(id);
            ra.addFlashAttribute("toast", "Đã gia hạn thẻ " + r.getCode() + " đến " + r.getExpiryDate() + ".");
        } catch (IllegalStateException ex) {
            return error(ra, ex.getMessage(), "redirect:/admin/readers");
        }
        return "redirect:/admin/readers/" + id;
    }

    @PostMapping("/{id}/toggle-lock")
    public String toggleLock(@PathVariable long id, @RequestParam(defaultValue = "list") String from, RedirectAttributes ra) {
        Reader r = lib.toggleLock(id);
        if (r != null) ra.addFlashAttribute("toast", ("LOCKED".equals(r.getStatus()) ? "Đã khóa" : "Đã mở khóa") + " thẻ của " + r.getName() + ".");
        return "detail".equals(from) ? "redirect:/admin/readers/" + id : "redirect:/admin/readers";
    }

    /** Xóa thẻ chưa từng mượn (US-20). */
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, RedirectAttributes ra) {
        try {
            String name = lib.deleteReader(id);
            ra.addFlashAttribute("toast", "Đã xóa thẻ của " + name + ".");
            return "redirect:/admin/readers";
        } catch (IllegalStateException ex) {
            return error(ra, ex.getMessage(), "redirect:/admin/readers/" + id);
        }
    }

    /** Thẻ thư viện có QR để in (khổ thẻ ATM). */
    @GetMapping("/{id}/card")
    public String card(@PathVariable long id, Model model) {
        Reader r = lib.reader(id);
        if (r == null) return "redirect:/admin/readers";
        model.addAttribute("reader", r);
        return "admin/readers/card";
    }

    /** Biên nhận mượn/trả trong ngày (US-26). */
    @GetMapping("/{id}/receipt")
    public String receipt(@PathVariable long id, @RequestParam(required = false) String date, Model model) {
        Reader r = lib.reader(id);
        if (r == null) return "redirect:/admin/readers";
        LocalDate day;
        try { day = date == null || date.isBlank() ? LocalDate.now() : LocalDate.parse(date); } catch (Exception e) { day = LocalDate.now(); }
        final LocalDate d = day;
        List<Loan> all = lib.loansOf(id);
        model.addAttribute("reader", r);
        model.addAttribute("day", com.vlib.service.Fmt.date(d));
        model.addAttribute("borrowed", all.stream().filter(l -> l.getBorrowOn().equals(d)).toList());
        model.addAttribute("returned", all.stream().filter(l -> d.equals(l.getReturnOn())).toList());
        model.addAttribute("fineTotalText", com.vlib.service.Fmt.money(all.stream().filter(l -> d.equals(l.getReturnOn())).mapToLong(Loan::getFine).sum()));
        return "admin/readers/receipt";
    }

    /** Xuất Excel theo bộ lọc đang xem (US-43). */
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String status) {
        XlsxWriter x = new XlsxWriter();
        XlsxWriter.Sheet sh = x.sheet("Độc giả", List.of("Mã thẻ", "Mã SV / CB", "Họ tên", "Giới tính", "Ngày sinh",
                "Đối tượng", "Khoa", "Lớp", "Email", "Điện thoại", "Địa chỉ", "Ngày cấp", "Hạn thẻ", "Trạng thái", "Đang mượn", "Quá hạn"));
        for (Reader r : lib.pageReaders(q, status, 1, 100_000).getItems()) {
            sh.row(r.getCode(), r.getStudentCode(), r.getName(), r.getGender(), r.getBirthDateText(),
                    r.getType(), r.getFaculty(), r.getClassName(), r.getEmail(), r.getPhone(), r.getAddress(), r.getJoinDate(), r.getExpiryDate(), statusLabel(r.getStatus()), r.getActiveLoans(), r.getOverdueLoans());
        }
        return Download.xlsx("doc-gia", x);
    }

    private static String statusLabel(String s) {
        return "ACTIVE".equals(s) ? "Hoạt động" : "EXPIRED".equals(s) ? "Hết hạn" : "Bị khóa";
    }

    private static FormErrors validate(Reader form) {
        FormErrors e = new FormErrors();
        if (e.required("name", form.getName(), "Họ và tên")) e.maxLength("name", form.getName(), 100, "Họ và tên");
        if (e.required("email", form.getEmail(), "Email")) {
            e.email("email", form.getEmail());
            e.maxLength("email", form.getEmail(), 150, "Email");
        }
        e.phone("phone", form.getPhone());
        e.maxLength("faculty", form.getFaculty(), 100, "Khoa");
        e.maxLength("className", form.getClassName(), 30, "Lớp");
        if (form.getType() != null && !List.of("Sinh viên", "Giảng viên", "Cán bộ").contains(form.getType()))
            e.add("type", "Đối tượng không hợp lệ.");
        profile(e, form);
        return e;
    }

    /** Kiểm tra các ô Sprint 5; dùng chung cho cấp thẻ, sửa thẻ và tự đăng ký. */
    public static void profile(FormErrors e, Reader form) {
        String label = "Sinh viên".equals(form.getType()) ? "Mã sinh viên" : "Mã cán bộ";
        if ("Sinh viên".equals(form.getType())) e.required("studentCode", form.getStudentCode(), label);
        e.code("studentCode", form.getStudentCode(), label);
        e.gender("gender", form.getGender());
        e.birthDate("birthDate", form.getBirthDate());
        e.maxLength("address", form.getAddress(), 255, "Địa chỉ");
    }

    private static String error(RedirectAttributes ra, String msg, String to) {
        ra.addFlashAttribute("toast", msg);
        ra.addFlashAttribute("toastType", "error");
        return to;
    }
}
