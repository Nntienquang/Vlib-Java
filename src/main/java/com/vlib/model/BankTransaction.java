package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.vlib.service.Fmt;

/** Một giao dịch tiền vào do SePay báo (bảng bank_transactions), lưu cả giao dịch không khớp để thủ thư đối soát. */
public class BankTransaction {
    private long id;
    private long sepayId;
    private String gateway;
    private String accountNumber;
    private long amount;
    private String content;
    private String referenceCode;
    private LocalDateTime receivedAt;
    private String matchedCode;
    private String result;

    public String getAmountText() { return Fmt.money(amount); }
    public String getReceivedAtText() { return receivedAt == null ? "" : receivedAt.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getSepayId() { return sepayId; }
    public void setSepayId(long sepayId) { this.sepayId = sepayId; }
    public String getGateway() { return gateway; }
    public void setGateway(String gateway) { this.gateway = gateway; }
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }
    public long getAmount() { return amount; }
    public void setAmount(long amount) { this.amount = amount; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getReferenceCode() { return referenceCode; }
    public void setReferenceCode(String referenceCode) { this.referenceCode = referenceCode; }
    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
    public String getMatchedCode() { return matchedCode; }
    public void setMatchedCode(String matchedCode) { this.matchedCode = matchedCode; }
    public String getResult() { return result; }
    public void setResult(String result) { this.result = result; }
}
