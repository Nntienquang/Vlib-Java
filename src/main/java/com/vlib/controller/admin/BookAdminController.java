package com.vlib.controller.admin;

import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Download;
import com.vlib.controller.Paging;
import com.vlib.model.Book;
import com.vlib.model.PageResult;
import com.vlib.service.BookImportService;
import com.vlib.service.CoverStorage;
import com.vlib.service.FormErrors;
import com.vlib.service.LibraryService;
import com.vlib.service.excel.XlsxReader;
import com.vlib.service.excel.XlsxWriter;

/** Quản lý đầu sách: danh sách (phân trang SQL), thêm, sửa, xóa, nhập/xuất. */
@Controller
@RequestMapping("/admin/books")
public class BookAdminController {

    @Autowired
    private LibraryService lib;

    @Autowired
    private BookImportService importer;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String cat,
                       @RequestParam(defaultValue = "") String sort,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                       Model model) {
        PageResult<Book> pg = lib.pageBooks(q, cat, sort, false, PageResult.safePage(page), PageResult.safeSize(size, 10));
        model.addAttribute("pg", pg);
        model.addAttribute("pageBase", Paging.base("/admin/books", "q", q, "cat", cat, "sort", sort));
        model.addAttribute("sortBase", Paging.base("/admin/books", "q", q, "cat", cat, "size", size));
        model.addAttribute("q", q);
        model.addAttribute("cat", cat);
        model.addAttribute("sort", sort);
        model.addAttribute("categoryCounts", lib.categoryCounts());
        return "admin/books/list";
    }


    @GetMapping("/new")
    public String createForm(Model model) {
        Book b = new Book();          // hue = 220, v = 1, totalCopies = 1 (giá trị mặc định)
        b.setYear(java.time.Year.now().getValue());
        return form(model, b, "new", "/admin/books", null);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable long id, Model model) {
        Book b = lib.book(id);
        if (b == null) return "redirect:/admin/books";
        return form(model, b, "edit", "/admin/books/" + id, null);
    }

    @PostMapping
    public String create(@ModelAttribute("book") Book form, BindingResult binding, @RequestParam(defaultValue = "1") int copies,
                         @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
                         Model model, RedirectAttributes ra) {
        FormErrors errors = validate(form, binding, copies, null);
        String coverError = CoverStorage.check(coverFile);
        if (coverError != null) errors.add("coverFile", coverError);
        if (errors.hasAny()) {
            form.setTotalCopies(copies);
            return form(model, form, "new", "/admin/books", errors);
        }
        Book b = lib.saveBook(form, null, copies);
        if (!lib.saveCover(b.getId(), coverFile, false)) return coverSaveFailed(ra, b);
        ra.addFlashAttribute("toast", "Đã thêm “" + b.getTitle() + "” với " + copies + " bản sao.");
        return "redirect:/admin/books";
    }

    @PostMapping("/{id}")
    public String update(@PathVariable long id, @ModelAttribute("book") Book form, BindingResult binding,
                         @RequestParam(defaultValue = "1") int copies,
                         @RequestParam(value = "coverFile", required = false) MultipartFile coverFile,
                         @RequestParam(defaultValue = "false") boolean removeCover,
                         Model model, RedirectAttributes ra) {
        Book current = lib.book(id);
        if (current == null) return "redirect:/admin/books";
        FormErrors errors = validate(form, binding, copies, id);
        String coverError = CoverStorage.check(coverFile);
        if (coverError != null) errors.add("coverFile", coverError);
        if (copies < current.getTotalCopies())
            errors.add("copies", "Không giảm được số bản sao ở đây (đang có " + current.getTotalCopies() + "). Hãy thanh lý từng bản ở trang Bản sao.");
        if (errors.hasAny()) {
            form.setId(id);
            form.setTotalCopies(copies);
            form.setCoverUrl(current.getCoverUrl());
            return form(model, form, "edit", "/admin/books/" + id, errors);
        }
        Book b = lib.saveBook(form, id, copies);
        if (!lib.saveCover(id, coverFile, removeCover)) return coverSaveFailed(ra, b);
        ra.addFlashAttribute("toast", "Đã lưu thay đổi cho “" + b.getTitle() + "”.");
        return "redirect:/admin/books";
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable long id, RedirectAttributes ra) {
        try {
            String title = lib.book(id) == null ? "" : lib.book(id).getTitle();
            lib.deleteBook(id);
            ra.addFlashAttribute("toast", "Đã xóa đầu sách “" + title + "”.");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:/admin/books";
    }

    private static String coverSaveFailed(RedirectAttributes ra, Book b) {
        ra.addFlashAttribute("toast", "Đã lưu “" + b.getTitle() + "” nhưng không ghi được ảnh bìa. Kiểm tra thư mục VLIB_UPLOAD_DIR trên máy chủ.");
        ra.addFlashAttribute("toastType", "error");
        return "redirect:/admin/books/" + b.getId() + "/edit";
    }

    /** Kiểm tra dữ liệu sách phía server (quy tắc US-13). */
    private FormErrors validate(Book f, BindingResult binding, int copies, Long id) {
        FormErrors e = new FormErrors();
        // Ô số bị nhập chữ thì Spring không gán được -> báo lỗi đúng ô đó
        binding.getFieldErrors().forEach(fe -> {
            Object v = fe.getRejectedValue();
            if (v != null && !v.toString().isBlank()) e.add(fe.getField(), "Phải nhập số.");
        });
        e.required("title", f.getTitle(), "Tên sách");
        e.maxLength("title", f.getTitle(), 255, "Tên sách");
        e.authors("author", f.getAuthor());
        if (f.getCategory() == null || !lib.categoryExists(f.getCategory())) e.add("category", "Hãy chọn chủ đề.");
        e.isbn("isbn", f.getIsbn());
        if (f.getIsbn() != null && !f.getIsbn().isBlank() && !e.getMap().containsKey("isbn") && lib.isbnExists(f.getIsbn(), id))
            e.add("isbn", "ISBN này đã có trong thư viện.");
        if (f.getBarcode() != null) {
            if (!f.getBarcode().matches("\\d{8}|\\d{12,14}")) e.add("barcode", "Mã vạch gồm 8, 12, 13 hoặc 14 chữ số (đọc dưới vạch trên bìa).");
            else if (lib.barcodeExists(f.getBarcode(), id)) e.add("barcode", "Mã vạch này đã gắn cho sách khác. Hai đầu sách khác nhau không nên dùng chung mã.");
        }
        e.yearNotFuture("year", f.getYear());
        if (f.getPages() < 0) e.add("pages", "Số trang không được âm.");
        e.positive("copies", copies, "Số bản sao");
        e.range("copies", copies, 1, 200, "Số bản sao");
        e.maxLength("shelf", f.getShelf(), 20, "Vị trí kệ");
        e.maxLength("publisher", f.getPublisher(), 150, "Nhà xuất bản");
        e.maxLength("description", f.getDescription(), 5000, "Tóm tắt");
        if (f.getLanguage() != null && !f.getLanguage().isBlank() && !Book.LANGUAGES.contains(f.getLanguage()))
            e.add("language", "Ngôn ngữ không hợp lệ.");
        if (f.getPrice() < 0) e.add("price", "Giá không được âm.");
        if (f.getPrice() > 100_000_000) e.add("price", "Giá tối đa 100.000.000 đ.");
        return e;
    }

    private String form(Model model, Book b, String mode, String action, FormErrors errors) {
        model.addAttribute("book", b);
        model.addAttribute("mode", mode);
        model.addAttribute("aiEnabled", com.vlib.service.ai.GeminiClient.enabled()); // hiện nút ✨ khi đã có khóa Gemini
        model.addAttribute("authorNames", lib.authorNames());       // gợi ý khi gõ tác giả
        model.addAttribute("publisherNames", lib.publisherNames()); // gợi ý khi gõ nhà xuất bản
        model.addAttribute("formAction", action);
        model.addAttribute("languages", Book.LANGUAGES);
        if (errors != null) {
            model.addAttribute("errors", errors.getMap());
            model.addAttribute("toast", "Có " + errors.getMap().size() + " ô cần sửa trước khi lưu.");
            model.addAttribute("toastType", "error");
        }
        return "admin/books/form";
    }

    /** Xuất Excel đúng bộ lọc đang xem (US-43). */
    @Autowired
    private com.vlib.service.BookLookupService lookup;

    /** Tra thông tin sách theo mã quét được (code) hoặc theo tên (title, author) để điền sẵn form thêm sách. */
    @GetMapping("/lookup")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.Map<String, Object> lookup(@RequestParam(defaultValue = "") String code, @RequestParam(defaultValue = "") String title,
                                                @RequestParam(defaultValue = "") String author) {
        return code.isBlank() ? lookup.searchTitle(title, author) : lookup.lookup(code);
    }

    /**
     * Tờ in mã vạch bìa (ISBN / 893...) của các sách khớp bộ lọc: dùng để demo, test quét khi không có sách thật,
     * hoặc in dán lại cho sách bị mờ mã. Sách chưa có ISBN và mã vạch thì bỏ qua.
     */
    @GetMapping("/barcodes")
    public String barcodes(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String cat,
                           @RequestParam(defaultValue = "") String sort, Model model) {
        model.addAttribute("books", lib.search(q, cat, sort, false).stream().filter(b -> b.getScanCode() != null).toList());
        return "admin/books/barcodes";
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String cat,
                                         @RequestParam(defaultValue = "") String sort) {
        XlsxWriter x = new XlsxWriter();
        XlsxWriter.Sheet sh = x.sheet("Đầu sách", List.of("Mã", "ISBN", "Tên sách", "Tác giả", "Chủ đề", "Nhà xuất bản",
                "Năm", "Số trang", "Giá (đồng)", "Số bản", "Còn trên kệ", "Lượt mượn", "Kệ", "Ngôn ngữ"));
        for (Book b : lib.pageBooks(q, cat, sort, false, 1, 100_000).getItems()) {
            sh.row(b.getId(), b.getIsbn(), b.getTitle(), b.getAuthor(), b.getCategoryName(), b.getPublisher(),
                    b.getYear(), b.getPages(), b.getPrice(), b.getTotalCopies(), b.getAvailableCopies(), b.getBorrowCount(), b.getShelf(), b.getLanguage());
        }
        return Download.xlsx("dau-sach", x);
    }

    /** File mẫu để nhập sách: dòng tiêu đề + 1 dòng ví dụ + sheet mã chủ đề. */
    @GetMapping("/import-template")
    public ResponseEntity<byte[]> template() {
        XlsxWriter x = new XlsxWriter();
        x.sheet("Sách", BookImportService.HEADERS)
         .row("9786041234561", "Ví dụ: Nhập môn Java", "Nguyễn Văn A", "cntt", "NXB Giáo dục", 2024, 320, 3, "A1-02", 120000, "Xóa dòng ví dụ này trước khi nhập.");
        XlsxWriter.Sheet cats = x.sheet("Mã chủ đề", List.of("Mã (ghi vào cột Chủ đề)", "Tên chủ đề"));
        lib.getCategories().forEach(c -> cats.row(c.get("slug"), c.get("name")));
        return Download.xlsx("mau-nhap-sach", x);
    }

    /** Nhập sách từ Excel (US-42): báo kết quả từng dòng. */
    @PostMapping("/import")
    public String importExcel(@RequestParam("file") MultipartFile file, RedirectAttributes ra) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        if (file.isEmpty() || !name.toLowerCase().endsWith(".xlsx")) {
            ra.addFlashAttribute("toast", "Hãy chọn file Excel đuôi .xlsx (tải file mẫu nếu chưa có).");
            ra.addFlashAttribute("toastType", "error");
            return "redirect:/admin/books";
        }
        List<BookImportService.RowResult> results;
        try {
            results = importer.importRows(XlsxReader.readFirstSheet(file.getInputStream()));
        } catch (IOException e) {
            ra.addFlashAttribute("toast", "Không đọc được file: " + e.getMessage());
            ra.addFlashAttribute("toastType", "error");
            return "redirect:/admin/books";
        }
        long ok = results.stream().filter(r -> "OK".equals(r.status())).count();
        long skip = results.stream().filter(r -> "SKIP".equals(r.status())).count();
        long err = results.stream().filter(r -> "ERROR".equals(r.status())).count();
        // Post/Redirect/Get: kết quả đi qua flash attribute, F5 ở trang kết quả không nhập lại file
        ra.addFlashAttribute("results", results);
        ra.addFlashAttribute("fileName", name);
        ra.addFlashAttribute("okCount", ok);
        ra.addFlashAttribute("skipCount", skip);
        ra.addFlashAttribute("errorCount", err);
        ra.addFlashAttribute("toast", "Nhập file " + name + ": " + ok + " sách mới, " + skip + " bỏ qua, " + err + " lỗi.");
        ra.addFlashAttribute("toastType", err > 0 ? "info" : "success");
        return "redirect:/admin/books/import-result";
    }

    @GetMapping("/import-result")
    public String importResult(Model model) {
        if (!model.containsAttribute("results")) return "redirect:/admin/books";
        return "admin/books/import-result";
    }
}
