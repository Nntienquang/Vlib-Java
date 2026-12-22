package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.vlib.service.Fmt;

/** Một lần thu phí (trễ hạn hoặc đền sách) - bảng fine_payments. */
public class FinePayment {
    private long id;
    private long readerId;
    private String readerName;
    private String readerCode;
    private Long loanId;
    private String bookTitle;
    private long amount;
    private LocalDateTime paidAt;
    private String collectedBy;
    private String note;
    private String method = "CASH";

    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method == null ? "CASH" : method; }
    public boolean isTransfer() { return "TRANSFER".equals(method); }
    public String getMethodLabel() { return isTransfer() ? "Chuyển khoản" : "Tiền mặt"; }

    public String getAmountText() { return Fmt.money(amount); }
    public String getPaidAtText() { return paidAt == null ? "" : paidAt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getReaderId() { return readerId; }
    public void setReaderId(long readerId) { this.readerId = readerId; }
    public String getReaderName() { return readerName; }
    public void setReaderName(String readerName) { this.readerName = readerName; }
    public String getReaderCode() { return readerCode; }
    public void setReaderCode(String readerCode) { this.readerCode = readerCode; }
    public Long getLoanId() { return loanId; }
    public void setLoanId(Long loanId) { this.loanId = loanId; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public void setPaidAt(LocalDateTime paidAt) { this.paidAt = paidAt; }
    public String getCollectedBy() { return collectedBy; }
    public void setCollectedBy(String collectedBy) { this.collectedBy = collectedBy; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
}
