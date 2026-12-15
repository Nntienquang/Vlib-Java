package com.vlib.controller.admin;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.vlib.controller.Download;
import com.vlib.service.Fmt;
import com.vlib.service.LibraryService;
import com.vlib.service.excel.XlsxWriter;

/** Báo cáo theo khoảng ngày (US-47): lượt mượn, top sách, độc giả hay trễ hạn, phí đã thu. */
@Controller
public class ReportController {

    /** Khoảng ngày tối đa của một báo cáo, tránh truy vấn quá nặng. */
    static final int MAX_DAYS = 366;

    @Autowired
    private LibraryService lib;

    @GetMapping("/admin/reports")
    public String report(@RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to, Model model) {
        LocalDate[] r = range(from, to, model);
        Map<String, Object> data = lib.report(r[0], r[1]);
        model.addAllAttributes(data);
        @SuppressWarnings("unchecked")
        Map<LocalDate, Long> byDay = (Map<LocalDate, Long>) data.get("byDay");
        long max = byDay.values().stream().mapToLong(Long::longValue).max().orElse(0);
        model.addAttribute("dayLabels", byDay.keySet().stream().map(d -> d.getDayOfMonth() + "/" + d.getMonthValue()).toList());
        model.addAttribute("dayValues", List.copyOf(byDay.values()));
        model.addAttribute("dayMax", Math.max(1, max));
        model.addAttribute("from", r[0].toString());
        model.addAttribute("to", r[1].toString());
        model.addAttribute("fromText", Fmt.date(r[0]));
        model.addAttribute("toText", Fmt.date(r[1]));
        return "admin/reports";
    }

    @GetMapping("/admin/reports/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to) {
        LocalDate[] r = range(from, to, null);
        Map<String, Object> data = lib.report(r[0], r[1]);
        @SuppressWarnings("unchecked") Map<String, Long> sum = (Map<String, Long>) data.get("summary");
        XlsxWriter x = new XlsxWriter();
        x.sheet("Tổng hợp", List.of("Chỉ số", "Giá trị"))
         .row("Từ ngày", Fmt.date(r[0])).row("Đến ngày", Fmt.date(r[1]))
         .row("Lượt mượn", sum.get("loans")).row("Lượt trả", sum.get("returns")).row("Trả trễ", sum.get("lateReturns"))
         .row("Phí phát sinh (đồng)", sum.get("fineIncurred")).row("Phí đã thu (đồng)", sum.get("fineCollected"))
         .row("Độc giả mới", sum.get("newReaders")).row("Độc giả có mượn", sum.get("activeReaders"));
        XlsxWriter.Sheet top = x.sheet("Top sách", List.of("Hạng", "Tên sách", "Tác giả", "Chủ đề", "Lượt mượn"));
        int i = 1;
        for (Map<String, Object> m : rows(data, "topBooks")) top.row(i++, m.get("title"), m.get("author"), m.get("category"), num(m.get("total")));
        XlsxWriter.Sheet late = x.sheet("Độc giả trễ hạn", List.of("Mã thẻ", "Họ tên", "Số phiếu trễ", "Tổng ngày trễ"));
        for (Map<String, Object> m : rows(data, "lateReaders")) late.row(m.get("code"), m.get("name"), num(m.get("late_count")), num(m.get("late_days")));
        XlsxWriter.Sheet cat = x.sheet("Theo chủ đề", List.of("Chủ đề", "Lượt mượn"));
        for (Map<String, Object> m : rows(data, "byCategory")) cat.row(m.get("category"), num(m.get("total")));
        @SuppressWarnings("unchecked") Map<LocalDate, Long> byDay = (Map<LocalDate, Long>) data.get("byDay");
        XlsxWriter.Sheet day = x.sheet("Theo ngày", List.of("Ngày", "Lượt mượn"));
        byDay.forEach((d, n) -> day.row(Fmt.date(d), n));
        return Download.xlsx("bao-cao", x);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> rows(Map<String, Object> data, String key) {
        return (List<Map<String, Object>>) data.get(key);
    }

    private static Long num(Object o) { return o == null ? 0L : ((Number) o).longValue(); }

    /** Mặc định từ ngày 1 tháng này đến hôm nay; đảo lại nếu nhập ngược; giới hạn 366 ngày. */
    private static LocalDate[] range(String from, String to, Model model) {
        LocalDate today = LocalDate.now();
        LocalDate f = parse(from, today.withDayOfMonth(1));
        LocalDate t = parse(to, today);
        if (f.isAfter(t)) { LocalDate x = f; f = t; t = x; }
        if (java.time.temporal.ChronoUnit.DAYS.between(f, t) >= MAX_DAYS) {
            f = t.minusDays(MAX_DAYS - 1);
            if (model != null) {
                model.addAttribute("toast", "Báo cáo tối đa " + MAX_DAYS + " ngày, đã rút gọn từ " + Fmt.date(f) + ".");
                model.addAttribute("toastType", "info");
            }
        }
        return new LocalDate[] { f, t };
    }

    private static LocalDate parse(String s, LocalDate def) {
        try { return s == null || s.isBlank() ? def : LocalDate.parse(s); } catch (Exception e) { return def; }
    }
}
