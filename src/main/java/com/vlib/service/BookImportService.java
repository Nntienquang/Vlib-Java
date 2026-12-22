package com.vlib.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.vlib.model.Book;

/**
 * Nhập danh sách sách từ Excel (US-42).
 * Dòng 1 là tiêu đề (xem file mẫu). Mỗi dòng được kiểm tra như khi thêm bằng form;
 * dòng lỗi được bỏ qua và báo lý do, dòng ISBN đã có thì bỏ qua, các dòng còn lại được thêm.
 */
@Service
public class BookImportService {

    public static final List<String> HEADERS = List.of(
            "ISBN", "Tên sách", "Tác giả", "Chủ đề", "Nhà xuất bản", "Năm xuất bản", "Số trang", "Số bản sao", "Vị trí kệ", "Giá (đồng)", "Tóm tắt", "Mã vạch");
    public static final int MAX_ROWS = 2000;

    @Autowired
    private LibraryService lib;

    /** Kết quả từng dòng: status = OK | SKIP | ERROR. */
    public record RowResult(int row, String title, String status, String message) {
        public String getTitle() { return title; }
        public String getStatus() { return status; }
        public String getMessage() { return message; }
        public int getRow() { return row; }
    }

    public List<RowResult> importRows(List<List<String>> rows) {
        List<RowResult> out = new ArrayList<>();
        if (rows.isEmpty()) {
            out.add(new RowResult(1, "", "ERROR", "File trống."));
            return out;
        }
        Map<String, Integer> col = headerIndex(rows.get(0));
        for (String need : List.of("tensach", "tacgia", "chude")) {
            if (!col.containsKey(need)) {
                out.add(new RowResult(1, "", "ERROR", "Thiếu cột bắt buộc. Dòng 1 phải là tiêu đề như file mẫu: " + String.join(", ", HEADERS) + "."));
                return out;
            }
        }
        if (rows.size() - 1 > MAX_ROWS) {
            out.add(new RowResult(1, "", "ERROR", "Mỗi lần nhập tối đa " + MAX_ROWS + " dòng."));
            return out;
        }
        Map<String, String> categories = new HashMap<>();
        for (Map<String, String> c : lib.getCategories()) {
            categories.put(LibraryService.normalize(c.get("slug")), c.get("slug"));
            categories.put(LibraryService.normalize(c.get("name")), c.get("slug"));
        }
        Set<String> isbnInFile = new HashSet<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            int rowNo = i + 1;
            if (r.stream().allMatch(v -> v == null || v.isBlank())) continue;   // bỏ dòng trống
            String title = get(r, col, "tensach");
            Book b = new Book();
            FormErrors e = new FormErrors();
            b.setTitle(title);
            b.setAuthor(get(r, col, "tacgia"));
            b.setIsbn(get(r, col, "isbn"));
            b.setBarcode(get(r, col, "mavach"));   // cột tùy chọn: mã vạch trên bìa khi khác ISBN (893...)
            b.setPublisher(get(r, col, "nhaxuatban"));
            b.setShelf(get(r, col, "vitrike"));
            b.setDescription(get(r, col, "tomtat"));
            String cat = categories.get(LibraryService.normalize(get(r, col, "chude")));
            if (cat == null) e.add("category", "Chủ đề “" + get(r, col, "chude") + "” không có trong thư viện.");
            b.setCategory(cat);
            Integer year = number(e, "year", get(r, col, "namxuatban"), "Năm xuất bản");
            Integer pages = number(e, "pages", get(r, col, "sotrang"), "Số trang");
            Integer copies = number(e, "copies", get(r, col, "sobansao"), "Số bản sao");
            Integer price = number(e, "price", get(r, col, "giadong"), "Giá");
            b.setYear(year == null ? 0 : year);
            b.setPages(pages == null ? 0 : pages);
            b.setPrice(price == null ? 0 : price);
            int nCopies = copies == null ? 1 : copies;

            if (e.required("title", b.getTitle(), "Tên sách")) e.maxLength("title", b.getTitle(), 255, "Tên sách");
            e.authors("author", b.getAuthor());
            e.maxLength("publisher", b.getPublisher(), 150, "Nhà xuất bản");
            e.isbn("isbn", b.getIsbn());
            if (b.getBarcode() != null && !b.getBarcode().matches("\\d{8}|\\d{12,14}")) e.add("barcode", "Mã vạch phải gồm 8, 12, 13 hoặc 14 chữ số.");
            else if (b.getBarcode() != null && lib.barcodeExists(b.getBarcode(), null)) e.add("barcode", "Mã vạch " + b.getBarcode() + " đã gắn cho sách khác.");
            if (year != null) e.yearNotFuture("year", year);
            if (pages != null && pages < 0) e.add("pages", "Số trang không được âm.");
            if (price != null && price < 0) e.add("price", "Giá không được âm.");
            e.range("copies", nCopies, 1, 200, "Số bản sao");
            e.maxLength("shelf", b.getShelf(), 20, "Vị trí kệ");
            if (e.hasAny()) {
                out.add(new RowResult(rowNo, title, "ERROR", String.join(" ", e.getMap().values())));
                continue;
            }
            String isbn = b.getIsbn() == null ? "" : b.getIsbn().replace("-", "").trim();
            if (!isbn.isEmpty()) {
                if (!isbnInFile.add(isbn)) {
                    out.add(new RowResult(rowNo, title, "SKIP", "ISBN " + b.getIsbn() + " lặp lại trong file, bỏ qua."));
                    continue;
                }
                if (lib.isbnExists(b.getIsbn(), null)) {
                    out.add(new RowResult(rowNo, title, "SKIP", "ISBN " + b.getIsbn() + " đã có trong thư viện, bỏ qua."));
                    continue;
                }
            }
            b.setHue((int) (Math.abs((long) b.getTitle().hashCode()) % 360));
            b.setV(1 + (int) (Math.abs((long) b.getTitle().hashCode()) % 4));
            Book saved = lib.saveBook(b, null, nCopies);
            out.add(new RowResult(rowNo, title, "OK", "Đã thêm, mã sách #" + saved.getId() + ", " + nCopies + " bản sao."));
        }
        if (out.isEmpty()) out.add(new RowResult(2, "", "ERROR", "Không có dòng dữ liệu nào dưới dòng tiêu đề."));
        return out;
    }

    /** "Tên sách" -> "tensach": so khớp tiêu đề không phân biệt dấu, hoa thường, khoảng trắng. */
    private static Map<String, Integer> headerIndex(List<String> header) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String k = LibraryService.normalize(header.get(i)).replaceAll("[^a-z0-9]", "");
            if (k.equals("machude")) k = "chude";
            if (k.equals("nam")) k = "namxuatban";
            if (k.equals("gia")) k = "giadong";
            if (k.equals("ke")) k = "vitrike";
            m.putIfAbsent(k, i);
        }
        return m;
    }

    private static String get(List<String> r, Map<String, Integer> col, String key) {
        Integer i = col.get(key);
        if (i == null || i >= r.size() || r.get(i) == null) return "";
        return r.get(i).trim();
    }

    static Integer number(FormErrors e, String field, String v, String label) {
        if (v == null || v.isBlank()) return null;
        String t = v.trim().replace(" ", "");
        // "150.000" hoặc "150,000": dấu phân cách hàng nghìn kiểu Việt Nam / Anh -> bỏ dấu.
        // Còn lại đọc như số thường: "2020", "2020.0" (ô số của Excel) hợp lệ; "1.5" là số lẻ -> báo lỗi.
        if (t.matches("\\d{1,3}([.,]\\d{3})+")) t = t.replace(".", "").replace(",", "");
        try {
            return new java.math.BigDecimal(t).stripTrailingZeros().intValueExact();
        } catch (RuntimeException ex) {
            e.add(field, label + " phải là số nguyên.");
            return null;
        }
    }
}
