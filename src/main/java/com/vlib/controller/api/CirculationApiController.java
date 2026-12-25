package com.vlib.controller.api;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.vlib.model.BookCopy;
import com.vlib.model.Loan;
import com.vlib.model.Reader;
import com.vlib.service.Fmt;
import com.vlib.service.LibraryService;

/**
 * API cho màn hình quét QR (circulation.js gọi bằng fetch, trả JSON).
 * Mã bắt đầu bằng DG là thẻ độc giả, BK là bản sao sách.
 */
@RestController
@RequestMapping("/api/circulation")
public class CirculationApiController {

    @Autowired
    private LibraryService lib;

    @Autowired
    private com.vlib.service.AuditService audit;

    /** Kiểm tra một mã vừa quét. Body: { code, mode: "borrow"|"return", readerCode } */
    @PostMapping("/scan")
    public Map<String, Object> scan(@RequestBody Map<String, String> body) {
        String code = body.getOrDefault("code", "").trim().toUpperCase();
        String mode = body.getOrDefault("mode", "borrow");

        if (code.startsWith("DG")) {
            if ("return".equals(mode)) return fail("Đang ở chế độ Nhận trả, chỉ cần quét mã trên sách.");
            Reader r = lib.readerByCode(code);
            String err = lib.canBorrow(r);
            if (err != null) return fail(err);
            Map<String, Object> res = ok("reader", null);
            Map<String, Object> rd = new LinkedHashMap<>();
            rd.put("code", r.getCode());
            rd.put("name", r.getName());
            rd.put("initials", r.getInitials());
            rd.put("hue", r.getHue());
            rd.put("type", r.getType());
            rd.put("remaining", lib.getSettings().getMaxBooks() - r.getActiveLoans());
            // Sách đang giữ cho độc giả này (đăng ký mượn / đặt trước đã sẵn sàng): thủ thư lấy đúng cuốn ở kệ
            List<Map<String, Object>> holds = new java.util.ArrayList<>();
            for (com.vlib.model.Reservation x : lib.reservationsOf(r.getId())) {
                if (!com.vlib.model.Reservation.READY.equals(x.getStatus())) continue;
                Map<String, Object> h = new LinkedHashMap<>();
                h.put("title", x.getBook().getTitle());
                h.put("shelf", x.getBook().getShelf());
                h.put("until", x.holdUntil(lib.getSettings().getReserveHoldDays()));
                lib.copiesOf(x.getBook().getId()).stream().filter(c -> java.util.Objects.equals(c.getHoldForReaderId(), r.getId()))
                        .findFirst().ifPresent(c -> h.put("copy", c.getCode()));
                holds.add(h);
            }
            rd.put("holds", holds);
            res.put("reader", rd);
            return res;
        }

        if (code.startsWith("BK")) {
            BookCopy c = lib.copy(code);
            if (c == null) return fail("Không tìm thấy bản sao " + code + ".");
            return scanCopy(c, mode, body, null);
        }

        // Mã vạch in sẵn trên bìa: ISBN (978...) hoặc mã hàng hóa (893...). Mã này chỉ cho biết đầu sách,
        // nên hệ thống tự chọn bản sao phù hợp; trùng mã giữa nhiều đầu sách thì yêu cầu quét nhãn BK.
        if (com.vlib.service.LibraryService.looksLikeBookBarcode(code)) {
            java.util.Set<String> picked = new java.util.HashSet<>();
            for (String p : body.getOrDefault("picked", "").split(",")) if (!p.isBlank()) picked.add(p.trim().toUpperCase());
            List<BookCopy> all = lib.copiesByIsbn(code);
            if (all.isEmpty()) return fail("Không có sách nào mang mã vạch " + code + " trong thư viện. Nhập mã này vào ô ISBN hoặc Mã vạch trên bìa của đầu sách.");
            java.util.Map<Long, String> titles = new java.util.LinkedHashMap<>();
            all.forEach(x -> titles.put(x.getBookId(), x.getBook().getTitle()));
            if (titles.size() > 1) return fail("Mã vạch " + code + " trùng cho " + titles.size() + " đầu sách (" + String.join(", ", titles.values())
                    + "). Hãy quét nhãn BK dán trên sách, và sửa lại mã vạch ở Đầu sách.");
            String title = all.get(0).getBook().getTitle();
            if ("return".equals(mode)) {
                List<BookCopy> out = all.stream().filter(x -> !picked.contains(x.getCode()) && lib.activeLoanOfCopy(x.getCode()) != null).toList();
                if (out.isEmpty()) return fail("Không có cuốn “" + title + "” nào đang được mượn.");
                if (out.size() > 1) return fail("Có " + out.size() + " cuốn “" + title + "” đang được mượn ("
                        + out.stream().map(x -> lib.activeLoanOfCopy(x.getCode()).getReader().getName()).collect(java.util.stream.Collectors.joining(", "))
                        + "). Hãy quét nhãn BK dán trên sách để biết đúng cuốn.");
                return scanCopy(out.get(0), mode, body, "Quét ISBN: nhận trả bản " + out.get(0).getCode() + ".");
            }
            Reader r = lib.readerByCode(body.get("readerCode"));
            if (r == null) return fail("Hãy quét thẻ độc giả trước khi quét sách.");
            String firstErr = null;
            BookCopy chosen = null;
            // Ưu tiên bản đang giữ cho chính độc giả này (đặt trước), sau đó bản có sẵn bất kỳ
            List<BookCopy> sorted = new java.util.ArrayList<>(all);
            sorted.sort(java.util.Comparator.comparing((BookCopy x) -> !java.util.Objects.equals(x.getHoldForReaderId(), r.getId())).thenComparing(BookCopy::getCode));
            for (BookCopy x : sorted) {
                if (picked.contains(x.getCode())) continue;
                String err = lib.canLend(x, r);
                if (err == null) { chosen = x; break; }
                if (firstErr == null) firstErr = err;
            }
            if (chosen == null) return fail("Không còn bản “" + title + "” nào cho mượn được" + (firstErr == null ? "." : ": " + firstErr));
            return scanCopy(chosen, mode, body, "Quét ISBN: chọn bản " + chosen.getCode() + " (kệ " + chosen.getShelf() + ").");
        }
        return fail("Mã " + code + " không đúng định dạng. Mã thẻ bắt đầu bằng DG, mã sách bắt đầu bằng BK hoặc là ISBN (mã vạch 978...).");
    }

    /** Kiểm tra một bản sao cụ thể (quét nhãn BK hoặc được chọn từ ISBN). note: thông báo thêm khi chọn từ ISBN. */
    private Map<String, Object> scanCopy(BookCopy c, String mode, Map<String, String> body, String note) {
        String code = c.getCode();
        if ("return".equals(mode)) {
            Loan l = lib.activeLoanOfCopy(code);
            if (l == null) return fail("Cuốn " + code + " không có phiếu mượn đang mở.");
            String late = l.getOverdueDays() > 0 ? "Trả trễ " + l.getOverdueDays() + " ngày, phí " + Fmt.money(l.getFine()) + "." : null;
            Map<String, Object> res = ok("copy", note == null ? late : (late == null ? note : note + " " + late));
            res.put("warning", l.getOverdueDays() > 0);
            res.put("copy", copyJson(c));
            Map<String, Object> loan = new LinkedHashMap<>();
            loan.put("readerName", l.getReader().getName());
            loan.put("dueDate", l.getDueDate());
            loan.put("overdueDays", l.getOverdueDays());
            loan.put("fine", l.getFine());
            res.put("loan", loan);
            return res;
        }
        Reader r = lib.readerByCode(body.get("readerCode"));
        if (r == null) return fail("Hãy quét thẻ độc giả trước khi quét sách.");
        String err = lib.canLend(c, r);
        if (err != null) return fail(err);
        Map<String, Object> res = ok("copy", note);
        res.put("copy", copyJson(c));
        return res;
    }

    /** Tạo phiếu mượn. Body: { readerCode, copyCodes: [...] } */
    @PostMapping("/checkout")
    public Map<String, Object> checkout(@RequestBody Map<String, Object> body, jakarta.servlet.http.HttpServletRequest request) {
        try {
            @SuppressWarnings("unchecked")
            List<String> codes = (List<String>) body.get("copyCodes");
            if (codes == null || codes.isEmpty()) return fail("Chưa quét cuốn sách nào.");
            String msg = lib.checkout(String.valueOf(body.get("readerCode")), codes, actor(request));
            audit.log(request, "Mượn / trả: cho mượn", msg + " Mã: " + String.join(", ", codes));
            return ok("checkout", msg);
        } catch (IllegalStateException e) {
            return fail(e.getMessage());
        }
    }

    /** Nhận trả. Body: { copyCodes: [...] } */
    @PostMapping("/return")
    public Map<String, Object> giveBack(@RequestBody Map<String, Object> body, jakarta.servlet.http.HttpServletRequest request) {
        @SuppressWarnings("unchecked")
        List<String> codes = (List<String>) body.get("copyCodes");
        if (codes == null || codes.isEmpty()) return fail("Chưa quét cuốn sách nào.");
        Map<String, Object> r = lib.returnCopies(codes, actor(request));
        long fine = (long) r.get("fine");
        // Phí trễ được ghi vào công nợ của độc giả; thủ thư bấm "Thu phí" ở Phiếu mượn khi nhận tiền
        String msg = "Đã nhận trả " + r.get("count") + " cuốn"
                + (fine > 0 ? ". Phí trễ " + Fmt.money(fine) + " đã ghi nợ, thu tiền ở Phiếu mượn > Nợ phí" : "") + ".";
        audit.log(request, "Mượn / trả: nhận trả", msg + " Mã: " + String.join(", ", codes));
        Map<String, Object> res = ok("return", msg);
        res.put("fine", fine);
        return res;
    }

    private Map<String, Object> copyJson(BookCopy c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", c.getCode());
        m.put("title", c.getBook().getTitle());
        m.put("author", c.getBook().getAuthor());
        m.put("hue", c.getBook().getHue());
        m.put("v", c.getBook().getV());
        m.put("coverUrl", c.getBook().getCoverUrl());
        m.put("shelf", c.getShelf());
        return m;
    }

    private Map<String, Object> ok(String kind, String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", true);
        m.put("kind", kind);
        if (message != null) m.put("message", message);
        return m;
    }

    private Map<String, Object> fail(String message) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ok", false);
        m.put("message", message);
        return m;
    }

    /** Tên đăng nhập thủ thư đang thao tác, lưu vào phiếu mượn (issued_by / returned_by). */
    private static String actor(jakarta.servlet.http.HttpServletRequest request) {
        jakarta.servlet.http.HttpSession s = request.getSession(false);
        Object u = s == null ? null : s.getAttribute("user");
        return u instanceof com.vlib.model.SessionUser su ? su.getUsername() : null;
    }
}
