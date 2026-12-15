package com.vlib.service;

import java.time.Year;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Gom lỗi kiểm tra dữ liệu của một form, theo tên ô nhập.
 * Controller: errors.required("title", form.getTitle(), "Tên sách");
 *             if (errors.hasAny()) { model.addAttribute("errors", errors.getMap()); return form; }
 * JSP:        ${errors.title}  hiện lỗi dưới ô "title".
 */
public class FormErrors {
    private static final Pattern EMAIL = Pattern.compile("^[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+$");
    private static final Pattern PHONE = Pattern.compile("^[0-9 +().-]{8,20}$");

    private final Map<String, String> map = new LinkedHashMap<>();

    public boolean hasAny() { return !map.isEmpty(); }
    public Map<String, String> getMap() { return map; }

    /** Thêm lỗi (giữ lỗi đầu tiên của mỗi ô). */
    public FormErrors add(String field, String message) {
        map.putIfAbsent(field, message);
        return this;
    }

    public boolean required(String field, String value, String label) {
        if (value == null || value.isBlank()) { add(field, label + " không được để trống."); return false; }
        return true;
    }

    /**
     * Ô "Tác giả": bắt buộc, nhiều tên cách nhau dấu phẩy, tối đa 10 tác giả, mỗi tên tối đa 150 ký tự
     * (độ dài cột authors.name).
     */
    public void authors(String field, String value) {
        if (!required(field, value, "Tác giả")) return;
        java.util.List<String> names = com.vlib.dal.AuthorDAO.splitNames(value);
        if (names.isEmpty()) add(field, "Tác giả không được để trống.");
        else if (names.size() > 10) add(field, "Tối đa 10 tác giả, cách nhau bằng dấu phẩy.");
        else if (names.stream().anyMatch(n -> n.length() > 150)) add(field, "Mỗi tên tác giả tối đa 150 ký tự.");
    }

    public void maxLength(String field, String value, int max, String label) {
        if (value != null && value.trim().length() > max) add(field, label + " tối đa " + max + " ký tự.");
    }

    public void minLength(String field, String value, int min, String label) {
        if (value != null && value.length() < min) add(field, label + " phải có ít nhất " + min + " ký tự.");
    }

    public void email(String field, String value) {
        if (value != null && !value.isBlank() && !EMAIL.matcher(value.trim()).matches()) add(field, "Email không đúng định dạng.");
    }

    public void phone(String field, String value) {
        if (value != null && !value.isBlank() && !PHONE.matcher(value.trim()).matches()) add(field, "Số điện thoại không hợp lệ.");
    }

    /** Ngày sinh (yyyy-MM-dd, có thể bỏ trống): không ở tương lai, tuổi từ 10 đến 100. */
    public void birthDate(String field, String value) {
        if (value == null || value.isBlank()) return;
        java.time.LocalDate d;
        try { d = java.time.LocalDate.parse(value.trim()); } catch (java.time.format.DateTimeParseException e) {
            add(field, "Ngày sinh không đúng định dạng."); return;
        }
        java.time.LocalDate today = java.time.LocalDate.now();
        if (d.isAfter(today.minusYears(10)) || d.isBefore(today.minusYears(100)))
            add(field, "Ngày sinh không hợp lệ (tuổi phải từ 10 đến 100).");
    }

    /** Giới tính: bỏ trống hoặc Nam / Nữ / Khác. */
    public void gender(String field, String value) {
        if (value != null && !value.isBlank() && !java.util.List.of("Nam", "Nữ", "Khác").contains(value.trim()))
            add(field, "Giới tính không hợp lệ.");
    }

    /** Mã sinh viên / mã cán bộ / mã nhân viên: 4–20 ký tự chữ không dấu và số. */
    public void code(String field, String value, String label) {
        if (value != null && !value.isBlank() && !value.trim().matches("[A-Za-z0-9]{4,20}"))
            add(field, label + " gồm 4–20 chữ cái không dấu hoặc chữ số.");
    }

    public void range(String field, Integer value, int min, int max, String label) {
        if (value == null) return;
        if (value < min || value > max) add(field, label + " phải từ " + min + " đến " + max + ".");
    }

    public void positive(String field, Integer value, String label) {
        if (value == null || value <= 0) add(field, label + " phải lớn hơn 0.");
    }

    /** ISBN 10 hoặc 13 chữ số (cho phép dấu gạch). Để trống thì bỏ qua. */
    public void isbn(String field, String value) {
        if (value == null || value.isBlank()) return;
        String digits = value.replace("-", "").trim();
        if (!digits.matches("\\d{10}|\\d{9}X|\\d{13}")) add(field, "ISBN phải gồm 10 hoặc 13 chữ số.");
    }

    public void yearNotFuture(String field, Integer year) {
        if (year != null && year != 0) range(field, year, 1800, Year.now().getValue(), "Năm xuất bản");
    }
}
