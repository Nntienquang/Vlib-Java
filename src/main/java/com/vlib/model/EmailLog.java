package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Một email hệ thống đã gửi (hoặc đã ghi lại khi chưa cấu hình SMTP) - bảng email_logs. */
public class EmailLog {
    private long id;
    private String to;
    private String subject;
    private String body;
    private String kind;
    private Long readerId;
    private String loanIds;
    private String status;
    private String error;
    private LocalDateTime createdAt;

    public String getKindLabel() {
        return switch (kind == null ? "" : kind) {
            case "DUE_SOON" -> "Sắp đến hạn";
            case "OVERDUE" -> "Quá hạn";
            case "READY" -> "Sách đặt trước đã sẵn sàng";
            case "RESET" -> "Đặt lại mật khẩu";
            case "TEST" -> "Email thử";
            case "PAYMENT" -> "Đã nhận phí chuyển khoản";
            default -> kind;
        };
    }
    public String getCreatedText() { return createdAt == null ? "" : createdAt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getTo() { return to; }
    public void setTo(String to) { this.to = to; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public Long getReaderId() { return readerId; }
    public void setReaderId(Long readerId) { this.readerId = readerId; }
    public String getLoanIds() { return loanIds; }
    public void setLoanIds(String loanIds) { this.loanIds = loanIds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
