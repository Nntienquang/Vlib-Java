package com.vlib.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Hàm định dạng dùng chung cho tiền, ngày và tên. */
public final class Fmt {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Fmt() { }

    /** 12000 -> "12.000 đ" */
    public static String money(long amount) {
        return String.format("%,d", amount).replace(',', '.') + " đ";
    }

    public static String date(LocalDate d) {
        return d == null ? "" : d.format(DATE);
    }

    /** Thoát ký tự HTML (chống XSS) khi ghép chuỗi HTML trong Java: "<b>" -> "&lt;b&gt;". */
    public static String html(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (char c : s.toCharArray()) {
            switch (c) {
                case '<' -> sb.append("&lt;");
                case '>' -> sb.append("&gt;");
                case '&' -> sb.append("&amp;");
                case '"' -> sb.append("&quot;");
                case '\'' -> sb.append("&#39;");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }

    /** "Nguyễn Minh Anh" -> "MA" */
    public static String initials(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] p = name.trim().split("\\s+");
        String a = p.length > 1 ? p[p.length - 2].substring(0, 1) : "";
        return (a + p[p.length - 1].substring(0, 1)).toUpperCase();
    }

    /** "Nguyễn Minh Anh" -> "Minh Anh" */
    public static String shortName(String name) {
        if (name == null || name.isBlank()) return "";
        String[] p = name.trim().split("\\s+");
        return p.length > 1 ? p[p.length - 2] + " " + p[p.length - 1] : p[0];
    }
}
