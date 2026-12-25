package com.vlib.service.payment;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.vlib.config.AppConfig;
import com.vlib.dal.FineDAO;
import com.vlib.dal.PaymentDAO;
import com.vlib.model.BankTransaction;
import com.vlib.model.Loan;
import com.vlib.model.PageResult;
import com.vlib.model.PaymentRequest;
import com.vlib.model.Reader;
import com.vlib.model.Settings;
import com.vlib.service.AuditService;
import com.vlib.service.Fmt;
import com.vlib.service.LibraryService;

/**
 * Nộp phí bằng chuyển khoản:
 *  1. Độc giả (hoặc thủ thư) tạo yêu cầu: gom các phiếu đã trả còn nợ phí, sinh mã nội dung VLIBxxxxxxxx.
 *  2. Trang hiện mã VietQR (đúng số tiền, đúng nội dung). Độc giả quét bằng app ngân hàng.
 *  3. SePay thấy tiền vào → gọi webhook /api/payments/sepay → khớp mã → ghi phiếu thu cho từng phiếu mượn.
 *     Chưa cấu hình SePay thì thủ thư xem app ngân hàng rồi bấm "Xác nhận đã nhận tiền".
 */
@Service
public class PaymentService {

    /** Mã nội dung: VLIB + 8 chữ số. Trên SePay cấu hình tiền tố "VLIB", hậu tố 8 ký tự số. */
    public static final Pattern CODE = Pattern.compile("VLIB\\d{8}", Pattern.CASE_INSENSITIVE);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired private LibraryService lib;
    @Autowired private AuditService audit;

    /** Khóa API do SePay gửi kèm ở header "Authorization: Apikey ...". Trống = webhook chưa bật. */
    public String sepayKey() {
        return AppConfig.get("VLIB_SEPAY_API_KEY", "vlib.sepay.apikey", "");
    }

    public boolean isAutoConfirm() { return !sepayKey().isBlank(); }

    public boolean checkKey(String authorization) {
        String key = sepayKey();
        if (key.isBlank() || authorization == null) return false;
        String sent = authorization.trim();
        if (sent.regionMatches(true, 0, "Apikey ", 0, 7)) sent = sent.substring(7).trim();
        else if (sent.regionMatches(true, 0, "Bearer ", 0, 7)) sent = sent.substring(7).trim();
        return MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8));
    }

    /* ---------------- tạo yêu cầu ---------------- */

    /** Các phiếu đã trả còn nợ phí của độc giả (chỉ những phiếu này mới thu được). */
    public List<Loan> payableLoans(long readerId) {
        lib.reloadIfStale();
        return lib.loansOf(readerId).stream().filter(l -> l.getFineOwed() > 0).toList();
    }

    /**
     * Tạo (hoặc dùng lại) yêu cầu chuyển khoản cho toàn bộ phí đang nợ của độc giả.
     * Nếu đã có yêu cầu đang chờ, chưa hết hạn, cùng số tiền và cùng danh sách phiếu thì trả lại yêu cầu đó
     * (để độc giả bấm lại nhiều lần không sinh nhiều mã).
     */
    public PaymentRequest createFor(long readerId, String actor) {
        Settings s = lib.getSettings();
        if (!s.isBankReady()) throw new IllegalStateException("Thư viện chưa cài đặt tài khoản nhận chuyển khoản. Vui lòng nộp tại quầy.");
        synchronized (lib) {
            lib.reload();
            Reader r = lib.reader(readerId);
            if (r == null) throw new IllegalStateException("Không tìm thấy độc giả.");
            List<Loan> loans = lib.loansOf(readerId).stream().filter(l -> l.getFineOwed() > 0).toList();
            long amount = loans.stream().mapToLong(Loan::getFineOwed).sum();
            if (amount <= 0) throw new IllegalStateException("Không có khoản phí nào cần nộp. Phí của sách đang mượn chỉ thu được sau khi trả sách.");
            List<Long> ids = loans.stream().map(Loan::getId).sorted().toList();
            try (PaymentDAO dao = new PaymentDAO()) {
                for (PaymentRequest p : dao.pendingOf(readerId)) {
                    if (!p.isExpired() && p.getAmount() == amount && p.getLoanIds().equals(ids)) return p;
                }
                dao.cancelPendingOf(readerId, actor);
                PaymentRequest p = new PaymentRequest();
                p.setCode(newCode(dao));
                p.setReaderId(readerId);
                p.setAmount(amount);
                p.setLoanIds(ids);
                p.setCreatedBy(actor);
                dao.insert(p);
                audit.log(actor, "PAYMENT_CREATE", p.getCode() + " " + r.getCode() + " " + Fmt.money(amount));
                return dao.byCode(p.getCode());
            }
        }
    }

    private static String newCode(PaymentDAO dao) {
        for (int i = 0; i < 20; i++) {
            String c = "VLIB" + String.format("%08d", RANDOM.nextInt(100_000_000));
            if (!dao.codeExists(c)) return c;
        }
        throw new IllegalStateException("Không tạo được mã thanh toán, hãy thử lại.");
    }

    public PaymentRequest get(String code) {
        if (code == null || !CODE.matcher(code).matches()) return null;
        try (PaymentDAO dao = new PaymentDAO()) { return dao.byCode(code.toUpperCase()); }
    }

    /** Chuỗi VietQR để vẽ ảnh QR. */
    public String qrPayload(PaymentRequest p) {
        Settings s = lib.getSettings();
        if (!s.isBankReady()) throw new IllegalStateException("Chưa cài đặt tài khoản nhận.");
        return VietQr.payload(s.getBankBin(), s.getBankAccount(), p.getAmount(), p.getCode());
    }

    public PageResult<PaymentRequest> search(String status, String q, int page, int size) {
        try (PaymentDAO dao = new PaymentDAO()) { return dao.search(status, q, page, size); }
    }

    public com.vlib.model.PageResult<BankTransaction> pageTransactions(int page, int size) {
        try (PaymentDAO dao = new PaymentDAO()) { return dao.pageTransactions(page, size); }
    }

    public List<BankTransaction> recentTransactions(int limit) {
        try (PaymentDAO dao = new PaymentDAO()) { return dao.recentTransactions(limit); }
    }

    public long countPending() {
        try (PaymentDAO dao = new PaymentDAO()) { return dao.countPending(); }
    }

    public String cancel(String code, String actor) {
        try (PaymentDAO dao = new PaymentDAO()) {
            if (!dao.cancel(code, actor)) throw new IllegalStateException("Chỉ hủy được yêu cầu đang chờ chuyển khoản.");
        }
        audit.log(actor, "PAYMENT_CANCEL", code);
        return "Đã hủy yêu cầu " + code + ".";
    }

    /* ---------------- ghi nhận tiền ---------------- */

    /** Thủ thư xác nhận đã thấy tiền về trong app ngân hàng. */
    public String confirmManual(String code, String staff) {
        PaymentRequest p = get(code);
        if (p == null) throw new IllegalStateException("Không tìm thấy yêu cầu " + code + ".");
        if (p.isPaid()) throw new IllegalStateException("Yêu cầu " + code + " đã được ghi nhận trước đó.");
        if (PaymentRequest.CANCELLED.equals(p.getStatus())) throw new IllegalStateException("Yêu cầu " + code + " đã hủy.");
        String msg = apply(p, "MANUAL", staff, null, p.getAmount());
        audit.log(staff, "PAYMENT_CONFIRM", code + " " + Fmt.money(p.getAmount()));
        return msg;
    }

    /**
     * Xử lý một giao dịch SePay gửi về. Luôn trả lời thành công cho SePay (trừ khi sai khóa) để SePay không gửi lại;
     * kết quả được lưu trong bank_transactions để thủ thư đối soát.
     * @return mô tả kết quả
     */
    public String handleSepay(Map<String, Object> data) {
        long sepayId = num(data.get("id"));
        if (sepayId <= 0) throw new IllegalArgumentException("Thiếu id giao dịch.");
        String type = str(data.get("transferType"));
        long amount = num(data.get("transferAmount"));
        String content = str(data.get("content"));
        String sepayCode = str(data.get("code"));

        BankTransaction t = new BankTransaction();
        t.setSepayId(sepayId);
        t.setGateway(str(data.get("gateway")));
        t.setAccountNumber(str(data.get("accountNumber")));
        t.setAmount(amount);
        t.setContent(content);
        t.setReferenceCode(str(data.get("referenceCode")));
        t.setResult("Đang xử lý");

        synchronized (lib) {
            try (PaymentDAO dao = new PaymentDAO()) {
                if (!dao.insertTransaction(t)) return "Giao dịch " + sepayId + " đã xử lý trước đó.";
                String result;
                String code = findCode(sepayCode + " " + content);
                if (!"in".equalsIgnoreCase(type)) result = "Bỏ qua: tiền ra.";
                else if (code == null) result = "Không có mã VLIB trong nội dung, cần thủ thư đối soát.";
                else {
                    PaymentRequest p = dao.byCode(code);
                    if (p == null) result = "Mã " + code + " không tồn tại.";
                    else if (p.isPaid()) result = "Yêu cầu " + code + " đã thanh toán trước đó (có thể chuyển trùng), cần hoàn tiền thủ công.";
                    else if (amount < p.getAmount()) result = "Chuyển thiếu: nhận " + Fmt.money(amount) + ", cần " + Fmt.money(p.getAmount()) + ". Yêu cầu vẫn chờ, thủ thư xử lý.";
                    else {
                        result = apply(p, "SEPAY", "Chuyển khoản tự động (" + (t.getGateway().isBlank() ? "SePay" : t.getGateway()) + ")", t.getReferenceCode(), amount);
                        audit.log("sepay", "PAYMENT_AUTO", code + " " + Fmt.money(amount));
                    }
                }
                dao.updateTransactionResult(sepayId, code, result);
                return result;
            }
        }
    }

    /** Ghi phiếu thu cho các phiếu mượn trong yêu cầu, theo số còn nợ lúc này (phần đã nộp tiền mặt sẽ không bị thu lại). */
    private String apply(PaymentRequest p, String via, String by, String bankRef, long received) {
        synchronized (lib) {
            try (PaymentDAO dao = new PaymentDAO()) {
                if (!dao.markPaid(p.getCode(), via, by, bankRef, received)) return "Yêu cầu " + p.getCode() + " đã được ghi nhận trước đó.";
            }
            lib.reload();
            long remaining = received;
            long applied = 0;
            List<String> parts = new ArrayList<>();
            try (FineDAO fines = new FineDAO()) {
                for (Long id : p.getLoanIds()) {
                    Loan l = lib.loan(id);
                    if (l == null || remaining <= 0) continue;
                    long pay = Math.min(l.getFineOwed(), remaining);
                    if (pay <= 0) continue;
                    fines.insert(p.getReaderId(), id, pay, by, (l.isLost() ? "Đền sách mất" : "Phí trễ hạn") + ", chuyển khoản " + p.getCode(), "TRANSFER");
                    remaining -= pay;
                    applied += pay;
                    parts.add("#" + id);
                }
            }
            lib.reload();
            notifyReader(p, applied);
            String msg = "Đã ghi nhận " + Fmt.money(applied) + " cho " + p.getReaderName() + " (" + p.getCode()
                    + (parts.isEmpty() ? "" : ", phiếu " + String.join(", ", parts)) + ").";
            if (remaining > 0) msg += " Dư " + Fmt.money(remaining) + " (khoản đã nộp trước hoặc chuyển thừa), cần hoàn lại thủ công.";
            return msg;
        }
    }

    private void notifyReader(PaymentRequest p, long applied) {
        if (applied <= 0 || !lib.getMail().isEnabled()) return;
        Reader r = lib.reader(p.getReaderId());
        if (r == null || r.getEmail() == null || r.getEmail().isBlank()) return;
        String html = "<p>Chào " + Fmt.html(r.getName()) + ",</p><p>Thư viện đã nhận <b>" + Fmt.money(applied)
                + "</b> chuyển khoản (mã " + p.getCode() + "). Cảm ơn bạn đã nộp phí.</p><p>" + Fmt.html(lib.getSettings().getLibraryName()) + "</p>";
        lib.getMail().send(r.getEmail(), "Đã nhận phí thư viện " + Fmt.money(applied), html, "PAYMENT", r.getId(), p.getLoanIds().toString());
    }

    /** Tìm mã VLIBxxxxxxxx trong nội dung (ngân hàng có thể đổi chữ hoa/thường hoặc bỏ khoảng trắng). */
    public static String findCode(String text) {
        if (text == null) return null;
        Matcher m = CODE.matcher(text.replaceAll("\\s+", " "));
        return m.find() ? m.group().toUpperCase() : null;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }

    private static long num(Object o) {
        if (o instanceof Number n) return n.longValue();
        try { return o == null ? 0 : Math.round(Double.parseDouble(String.valueOf(o).trim())); } catch (NumberFormatException e) { return 0; }
    }
}
