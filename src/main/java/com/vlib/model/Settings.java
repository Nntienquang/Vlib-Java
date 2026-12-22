package com.vlib.model;

import com.vlib.service.Fmt;

/** Quy định mượn trả, chỉnh ở trang Cài đặt. */
public class Settings {
    private int loanDays = 14;
    private int maxBooks = 5;
    private long finePerDay = 2000;
    private int renewTimes = 1;
    private int reserveHoldDays = 3;
    private int remindBeforeDays = 2;
    private String libraryName = "Thư viện VLib";
    private String email = "thuvien@vlib.edu.vn";
    /** Tài khoản nhận phí chuyển khoản (VietQR). Trống = chưa bật thanh toán chuyển khoản. */
    private String bankBin;
    private String bankAccount;
    private String bankHolder;

    public boolean isBankReady() { return bankBin != null && !bankBin.isBlank() && bankAccount != null && !bankAccount.isBlank(); }
    public String getBankName() { return com.vlib.service.payment.VietQr.bankName(bankBin); }
    public String getBankBin() { return bankBin; }
    public void setBankBin(String bankBin) { this.bankBin = bankBin; }
    public String getBankAccount() { return bankAccount; }
    public void setBankAccount(String bankAccount) { this.bankAccount = bankAccount; }
    public String getBankHolder() { return bankHolder; }
    public void setBankHolder(String bankHolder) { this.bankHolder = bankHolder; }

    public String getFineText() { return Fmt.money(finePerDay); }

    public int getLoanDays() { return loanDays; }
    public void setLoanDays(int loanDays) { this.loanDays = loanDays; }
    public int getMaxBooks() { return maxBooks; }
    public void setMaxBooks(int maxBooks) { this.maxBooks = maxBooks; }
    public long getFinePerDay() { return finePerDay; }
    public void setFinePerDay(long finePerDay) { this.finePerDay = finePerDay; }
    public int getRenewTimes() { return renewTimes; }
    public void setRenewTimes(int renewTimes) { this.renewTimes = renewTimes; }
    public int getReserveHoldDays() { return reserveHoldDays; }
    public void setReserveHoldDays(int reserveHoldDays) { this.reserveHoldDays = reserveHoldDays; }
    public int getRemindBeforeDays() { return remindBeforeDays; }
    public void setRemindBeforeDays(int remindBeforeDays) { this.remindBeforeDays = remindBeforeDays; }
    public String getLibraryName() { return libraryName; }
    public void setLibraryName(String libraryName) { this.libraryName = libraryName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
