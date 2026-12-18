package com.vlib.controller.admin;

import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.vlib.controller.Download;
import com.vlib.controller.Paging;
import com.vlib.model.Loan;
import com.vlib.model.PageResult;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;
import com.vlib.service.excel.XlsxWriter;

import jakarta.servlet.http.HttpSession;

/** Phiếu mượn: lọc, gia hạn hộ, nhận trả, báo mất, thu phí, nhắc email, xuất Excel, hủy đặt trước. */
@Controller
@RequestMapping("/admin/loans")
public class LoanAdminController {

    @Autowired
    private LibraryService lib;

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q,
                       @RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                       Model model) {
        LocalDate f = parse(from), t = parse(to);
        model.addAttribute("pg", lib.pageLoans(status, q, f, t, PageResult.safePage(page), PageResult.safeSize(size, 10)));
        model.addAttribute("pageBase", Paging.base("/admin/loans", "status", status, "q", q, "from", f, "to", t));
        model.addAttribute("filterBase", Paging.base("/admin/loans", "q", q, "from", f, "to", t));
        model.addAttribute("exportBase", Paging.base("/admin/loans/export", "status", status, "q", q, "from", f, "to", t));
        model.addAttribute("counts", lib.loanCounts());
        model.addAttribute("unpaidCount", lib.getLoans().stream().filter(l -> l.getFineOwed() > 0).count());
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        model.addAttribute("from", f == null ? "" : f.toString());
        model.addAttribute("to", t == null ? "" : t.toString());
        String back = Paging.base("/admin/loans", "status", status, "q", q, "from", f, "to", t, "page", page, "size", size);
        model.addAttribute("back", back.substring(0, back.length() - 1));   // bỏ dấu ? hoặc & ở cuối
        return "admin/loans";
    }

    /** Ô ngày của trình duyệt gửi dạng yyyy-MM-dd; sai định dạng thì bỏ qua bộ lọc. */
    private static LocalDate parse(String s) {
        try { return s == null || s.isBlank() ? null : LocalDate.parse(s); } catch (Exception e) { return null; }
    }

    /** Gửi email nhắc mọi phiếu quá hạn (mỗi phiếu tối đa 1 email mỗi ngày) - US-39. */
    @PostMapping("/remind")
    public String remindAll(RedirectAttributes ra) {
        int n = lib.sendOverdueReminders();
        ra.addFlashAttribute("toast", n == 0 ? "Không có email nào cần gửi: các phiếu quá hạn đã được nhắc hôm nay."
                : "Đã gửi " + n + " email nhắc trả sách quá hạn" + (lib.getMail().isEnabled() ? "." : " (chế độ thử: xem ở Nhật ký email)."));
        return "redirect:/admin/loans?status=OVERDUE";
    }

    @PostMapping("/{id}/remind")
    public String remindOne(@PathVariable long id, @RequestParam(defaultValue = "/admin/loans") String back, RedirectAttributes ra) {
        return act(ra, back, () -> lib.remindLoan(id));
    }

    @PostMapping("/{id}/return")
    public String returnLoan(@PathVariable long id, @RequestParam(defaultValue = "/admin/loans") String back,
                             jakarta.servlet.http.HttpSession session, RedirectAttributes ra) {
        return act(ra, back, () -> {
            Loan l = lib.loan(id);
            if (l == null || l.getReturnOn() != null) throw new IllegalStateException("Phiếu #" + id + " không còn mở.");
            lib.returnLoan(id, actor(session));
            Loan after = lib.loan(id);
            long owed = after == null ? 0 : after.getFineOwed();
            return "Đã nhận trả phiếu #" + id + (owed > 0 ? ", phí trễ " + after.getFineOwedText() + " (bấm Thu phí khi độc giả nộp)." : ".");
        });
    }

    /** Gia hạn hộ (US-29). */
    @PostMapping("/{id}/renew")
    public String renew(@PathVariable long id, @RequestParam(defaultValue = "/admin/loans") String back, RedirectAttributes ra) {
        return act(ra, back, () -> lib.renewByStaff(id));
    }

    /** Báo mất sách (US-34). */
    @PostMapping("/{id}/lost")
    public String lost(@PathVariable long id, @RequestParam(defaultValue = "/admin/loans") String back,
                       jakarta.servlet.http.HttpSession session, RedirectAttributes ra) {
        return act(ra, back, () -> lib.markLost(id, actor(session)));
    }

    /** Thu phí (US-33). amount trống = thu đủ. */
    @PostMapping("/{id}/pay")
    public String pay(@PathVariable long id, @RequestParam(defaultValue = "") String amount,
                      @RequestParam(defaultValue = "/admin/loans") String back, HttpSession session, RedirectAttributes ra) {
        SessionUser u = (SessionUser) session.getAttribute("user");
        return act(ra, back, () -> {
            Long amt = null;
            if (!amount.isBlank()) {
                try { amt = Long.parseLong(amount.replace(".", "").replace(",", "").trim()); }
                catch (NumberFormatException e) { throw new IllegalStateException("Số tiền phải là số."); }
            }
            return lib.collectFine(id, amt, u.getUsername());
        });
    }

    /** Thủ thư hủy yêu cầu đặt trước (US-31). */
    @PostMapping("/reservations/{id}/cancel")
    public String cancelReservation(@PathVariable long id, @RequestParam(defaultValue = "/admin/loans") String back,
                                    jakarta.servlet.http.HttpSession session, RedirectAttributes ra) {
        return act(ra, back, () -> lib.cancelReservation(id, null, actor(session)));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "") String status, @RequestParam(defaultValue = "") String q,
                                         @RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to) {
        XlsxWriter x = new XlsxWriter();
        XlsxWriter.Sheet sh = x.sheet("Phiếu mượn", List.of("Số phiếu", "Mã thẻ", "Độc giả", "Mã bản sao", "Sách",
                "Ngày mượn", "Hạn trả", "Ngày trả", "Trạng thái", "Số ngày trễ", "Phí (đồng)", "Đã thu (đồng)", "Còn nợ (đồng)",
                "Người cho mượn", "Người nhận trả"));
        for (Loan l : lib.pageLoans(status, q, parse(from), parse(to), 1, 100_000).getItems()) {
            String st = switch (l.getStatus()) { case Loan.OVERDUE -> "Quá hạn"; case Loan.RETURNED -> l.isLost() ? "Báo mất" : "Đã trả"; default -> "Đang mượn"; };
            sh.row(l.getId(), l.getReader().getCode(), l.getReader().getName(), l.getCopyCode(), l.getBook().getTitle(),
                    l.getBorrowDate(), l.getDueDate(), l.getReturnDate(), st, l.getOverdueDays(), l.getFine(), l.getPaid(), l.getFineOwed(),
                    l.getIssuedBy(), l.getReturnedBy());
        }
        return Download.xlsx("phieu-muon", x);
    }

    interface Action { String run(); }

    /** Chạy một thao tác, đặt thông báo thành công / lỗi rồi quay lại trang trước. */
    private static String act(RedirectAttributes ra, String back, Action a) {
        try {
            ra.addFlashAttribute("toast", a.run());
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:" + safeBack(back);
    }

    /** Chỉ cho quay về trang quản trị trong cùng ứng dụng (chống open redirect). */
    static String safeBack(String back) {
        if (back == null || !back.startsWith("/admin/") || back.contains("//") || back.contains("\r") || back.contains("\n")) return "/admin/loans";
        return back;
    }

    private static String actor(jakarta.servlet.http.HttpSession session) {
        Object u = session.getAttribute("user");
        return u instanceof com.vlib.model.SessionUser su ? su.getUsername() : null;
    }
}
