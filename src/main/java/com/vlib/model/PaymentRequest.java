package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.vlib.service.Fmt;

/**
 * Yêu cầu nộp phí bằng chuyển khoản (bảng payment_requests).
 * Mỗi yêu cầu có một mã nội dung riêng (VLIB + 8 số). Khi SePay báo có tiền vào với nội dung chứa mã này,
 * hệ thống ghi phí cho các phiếu mượn trong yêu cầu.
 */
public class PaymentRequest {
    public static final String PENDING = "PENDING";
    public static final String PAID = "PAID";
    public static final String CANCELLED = "CANCELLED";
    /** Yêu cầu chờ quá số giờ này coi như hết hạn (vẫn nhận tiền nếu độc giả lỡ chuyển). */
    public static final int EXPIRE_HOURS = 24;

    private long id;
    private String code;
    private long readerId;
    private String readerName;
    private String readerCode;
    private long amount;
    private List<Long> loanIds = List.of();
    private String status;
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime paidAt;
    private String paidVia;        // SEPAY | MANUAL
    private String confirmedBy;
    private String bankRef;
    private long receivedAmount;

    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public boolean isPending() { return PENDING.equals(status); }
    public boolean isPaid() { return PAID.equals(status); }
    public boolean isExpired() { return isPending() && createdAt != null && createdAt.plusHours(EXPIRE_HOURS).isBefore(LocalDateTime.now()); }

    /** PENDING / EXPIRED / PAID / CANCELLED: trạng thái hiển thị. */
    public String getDisplayStatus() { return isExpired() ? "EXPIRED" : status; }
    public String getStatusLabel() {
        switch (getDisplayStatus()) {
            case PAID: return "Đã thanh toán";
            case CANCELLED: return "Đã hủy";
            case "EXPIRED": return "Hết hạn";
            default: return "Chờ chuyển khoản";
        }
    }
    public String getPaidViaLabel() { return "SEPAY".equals(paidVia) ? "Tự động (SePay)" : "MANUAL".equals(paidVia) ? "Thủ thư xác nhận" : ""; }
    public String getAmountText() { return Fmt.money(amount); }
    public String getReceivedAmountText() { return Fmt.money(receivedAmount); }
    public String getCreatedAtText() { return createdAt == null ? "" : createdAt.format(F); }
    public String getPaidAtText() { return paidAt == null ? "" : paidAt.format(F); }
    public String getLoanIdsText() { return loanIds.stream().map(id -> "#" + id).reduce((a, b) -> a + ", " + b).orElse(""); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public long getReaderId() { return readerId; }
    public void setReaderId(long readerId) { this.readerId = readerId; }
    public String getReaderName() { return readerName; }
    public void setReaderName(String readerName) { this.readerName = readerName; }
    public String getReaderCode() { return readerCode; }
    public void setReaderCode(String readerCode) { this.readerCode = readerCode; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public List<Long> getLoanIds() { return loanIds; }
    public void setLoanIds(List<Long> loanIds) { this.loanIds = loanIds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public String getPaidVia() { return paidVia; }
    public void setPaidVia(String paidVia) { this.paidVia = paidVia; }
    public String getConfirmedBy() { return confirmedBy; }
    public void setConfirmedBy(String confirmedBy) { this.confirmedBy = confirmedBy; }
    public String getBankRef() { return bankRef; }
    public void setBankRef(String bankRef) { this.bankRef = bankRef; }
    public long getReceivedAmount() { return receivedAmount; }
    public void setReceivedAmount(long receivedAmount) { this.receivedAmount = receivedAmount; }
}
