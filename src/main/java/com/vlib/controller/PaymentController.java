package com.vlib.controller;

import java.io.ByteArrayOutputStream;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.vlib.model.PageResult;
import com.vlib.model.PaymentRequest;
import com.vlib.model.SessionUser;
import com.vlib.service.LibraryService;
import com.vlib.service.payment.PaymentService;

import jakarta.servlet.http.HttpSession;

/**
 * Nộp phí bằng chuyển khoản VietQR.
 *  - Độc giả: /account/payments/** (chỉ xem được yêu cầu của chính mình).
 *  - Thủ thư: /admin/payments/** (AuthFilter đã chặn người không phải nhân viên).
 */
@Controller
public class PaymentController {

    @Autowired private PaymentService payments;
    @Autowired private LibraryService lib;

    /* ================= Độc giả ================= */

    @PostMapping("/account/payments")
    public String readerCreate(HttpSession session, RedirectAttributes ra) {
        SessionUser u = user(session);
        if (u.getReaderId() == null) return "redirect:/admin/payments";
        try {
            PaymentRequest p = payments.createFor(u.getReaderId(), u.getUsername());
            return "redirect:/account/payments/" + p.getCode();
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
            return "redirect:/account";
        }
    }

    @GetMapping("/account/payments/{code}")
    public String readerView(@PathVariable String code, HttpSession session, Model model) {
        PaymentRequest p = mine(code, session);
        if (p == null) return "redirect:/account";
        fill(model, p);
        model.addAttribute("statusUrl", "/account/payments/" + p.getCode() + "/status");
        model.addAttribute("qrUrl", "/account/payments/" + p.getCode() + "/qr");
        return "account/payment";
    }

    @GetMapping("/account/payments/{code}/qr")
    public ResponseEntity<byte[]> readerQr(@PathVariable String code, HttpSession session) throws Exception {
        PaymentRequest p = mine(code, session);
        return p == null ? ResponseEntity.notFound().build() : qr(p);
    }

    @GetMapping("/account/payments/{code}/status")
    @ResponseBody
    public Map<String, Object> readerStatus(@PathVariable String code, HttpSession session) {
        return status(mine(code, session));
    }

    /* ================= Thủ thư ================= */

    @GetMapping("/admin/payments")
    public String list(@RequestParam(defaultValue = "PENDING") String status, @RequestParam(defaultValue = "") String q,
                       @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                       @RequestParam(required = false) Integer tpage, Model model) {
        PageResult<PaymentRequest> pg = payments.search(status, q, PageResult.safePage(page), PageResult.safeSize(size, 20));
        model.addAttribute("pg", pg);
        model.addAttribute("status", status);
        model.addAttribute("q", q);
        model.addAttribute("pageBase", com.vlib.controller.Paging.base("/admin/payments", "status", status, "q", q, "tpage", tpage));
        // Bảng thứ hai: giao dịch ngân hàng SePay báo về, phân trang riêng bằng tham số tpage
        model.addAttribute("txPg", payments.pageTransactions(PageResult.safePage(tpage), 10));
        model.addAttribute("txBase", com.vlib.controller.Paging.base("/admin/payments", "status", status, "q", q, "page", page, "size", size));
        model.addAttribute("autoConfirm", payments.isAutoConfirm());
        model.addAttribute("bankReady", lib.getSettings().isBankReady());
        model.addAttribute("nav", "payments");
        return "admin/payments";
    }

    @PostMapping("/admin/readers/{id}/payments")
    public String staffCreate(@PathVariable long id, HttpSession session, RedirectAttributes ra) {
        try {
            PaymentRequest p = payments.createFor(id, user(session).getUsername());
            return "redirect:/admin/payments/" + p.getCode();
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
            return "redirect:/admin/readers/" + id;
        }
    }

    @GetMapping("/admin/payments/{code}")
    public String staffView(@PathVariable String code, Model model, RedirectAttributes ra) {
        PaymentRequest p = payments.get(code);
        if (p == null) {
            ra.addFlashAttribute("toast", "Không tìm thấy yêu cầu " + code + ".");
            ra.addFlashAttribute("toastType", "error");
            return "redirect:/admin/payments";
        }
        fill(model, p);
        model.addAttribute("statusUrl", "/admin/payments/" + p.getCode() + "/status");
        model.addAttribute("qrUrl", "/admin/payments/" + p.getCode() + "/qr");
        model.addAttribute("nav", "payments");
        return "admin/payment";
    }

    @GetMapping("/admin/payments/{code}/qr")
    public ResponseEntity<byte[]> staffQr(@PathVariable String code) throws Exception {
        PaymentRequest p = payments.get(code);
        return p == null ? ResponseEntity.notFound().build() : qr(p);
    }

    @GetMapping("/admin/payments/{code}/status")
    @ResponseBody
    public Map<String, Object> staffStatus(@PathVariable String code) {
        return status(payments.get(code));
    }

    @PostMapping("/admin/payments/{code}/confirm")
    public String confirm(@PathVariable String code, HttpSession session, RedirectAttributes ra) {
        return act(ra, code, () -> payments.confirmManual(code, user(session).getUsername()));
    }

    @PostMapping("/admin/payments/{code}/cancel")
    public String cancel(@PathVariable String code, HttpSession session, RedirectAttributes ra) {
        return act(ra, code, () -> payments.cancel(code, user(session).getUsername()));
    }

    /* ================= dùng chung ================= */

    private String act(RedirectAttributes ra, String code, java.util.function.Supplier<String> action) {
        try {
            ra.addFlashAttribute("toast", action.get());
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("toast", e.getMessage());
            ra.addFlashAttribute("toastType", "error");
        }
        return "redirect:/admin/payments/" + code;
    }

    private void fill(Model model, PaymentRequest p) {
        model.addAttribute("pay", p);
        model.addAttribute("reader", lib.reader(p.getReaderId()));
        model.addAttribute("loans", p.getLoanIds().stream().map(lib::loan).filter(java.util.Objects::nonNull).toList());
        model.addAttribute("autoConfirm", payments.isAutoConfirm());
    }

    private PaymentRequest mine(String code, HttpSession session) {
        SessionUser u = user(session);
        PaymentRequest p = payments.get(code);
        if (p == null || u == null || u.getReaderId() == null || p.getReaderId() != u.getReaderId()) return null;
        return p;
    }

    private Map<String, Object> status(PaymentRequest p) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (p == null) { m.put("ok", false); return m; }
        m.put("ok", true);
        m.put("status", p.getDisplayStatus());
        m.put("label", p.getStatusLabel());
        m.put("paidAt", p.getPaidAtText());
        return m;
    }

    private ResponseEntity<byte[]> qr(PaymentRequest p) throws Exception {
        if (!lib.getSettings().isBankReady() || !p.isPending()) return ResponseEntity.notFound().build();
        BitMatrix matrix = new QRCodeWriter().encode(payments.qrPayload(p), BarcodeFormat.QR_CODE, 320, 320,
                Map.of(EncodeHintType.MARGIN, 1, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", out);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore()).body(out.toByteArray());
    }

    private static SessionUser user(HttpSession session) {
        return (SessionUser) session.getAttribute("user");
    }
}
