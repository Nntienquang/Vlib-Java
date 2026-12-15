package com.vlib.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.vlib.service.Fmt;

/** Phiếu mượn của một bản sao. Trạng thái và phí trễ được tính theo ngày hiện tại. */
public class Loan {
    public static final String BORROWING = "BORROWING";
    public static final String OVERDUE = "OVERDUE";
    public static final String RETURNED = "RETURNED";

    private long id;
    private Reader reader;
    private BookCopy copy;
    private LocalDate borrowOn;
    private LocalDate dueOn;
    private LocalDate returnOn;   // null nếu chưa trả
    private int renewed;
    private long finePerDay = 2000;
    private long lostFee;         // tiền đền nếu làm mất sách
    private String issuedBy;      // thủ thư cho mượn (Sprint 5), null với phiếu cũ
    private String returnedBy;    // thủ thư nhận trả
    private long paid;            // tổng tiền đã thu cho phiếu này (bảng fine_payments)

    public String getStatus() {
        if (returnOn != null) return RETURNED;
        return LocalDate.now().isAfter(dueOn) ? OVERDUE : BORROWING;
    }

    /** Số ngày trễ: tính đến ngày trả (nếu đã trả) hoặc đến hôm nay. */
    public int getOverdueDays() {
        LocalDate end = returnOn != null ? returnOn : LocalDate.now();
        long d = ChronoUnit.DAYS.between(dueOn, end);
        return d > 0 ? (int) d : 0;
    }

    public int getDaysLeft() {
        long d = ChronoUnit.DAYS.between(LocalDate.now(), dueOn);
        return d > 0 ? (int) d : 0;
    }

    /** Phần trăm thời gian mượn đã trôi qua, dùng cho thanh tiến độ. */
    public int getProgress() {
        long total = Math.max(1, ChronoUnit.DAYS.between(borrowOn, dueOn));
        long used = ChronoUnit.DAYS.between(borrowOn, LocalDate.now());
        return (int) Math.max(4, Math.min(100, used * 100 / total));
    }

    /** Tổng phí của phiếu = phí trễ hạn + tiền đền sách mất. */
    public long getFine() { return getOverdueDays() * finePerDay + lostFee; }
    public String getFineText() { return Fmt.money(getFine()); }
    /** Phí còn nợ: chỉ tính khi phiếu đã đóng (đã trả hoặc báo mất), trừ phần đã thu. */
    public long getFineOwed() { return returnOn == null ? 0 : Math.max(0, getFine() - paid); }
    public String getFineOwedText() { return Fmt.money(getFineOwed()); }
    public String getPaidText() { return Fmt.money(paid); }
    public boolean isLost() { return lostFee > 0; }
    /** Điều kiện chung để gia hạn (số lần tối đa và hàng chờ đặt trước do LibraryService kiểm tra). */
    public boolean isRenewable() { return returnOn == null && !OVERDUE.equals(getStatus()); }

    public String getBorrowDate() { return Fmt.date(borrowOn); }
    public String getDueDate() { return Fmt.date(dueOn); }
    public String getReturnDate() { return returnOn == null ? "" : Fmt.date(returnOn); }
    public Book getBook() { return copy.getBook(); }
    public String getCopyCode() { return copy.getCode(); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public Reader getReader() { return reader; }
    public void setReader(Reader reader) { this.reader = reader; }
    public BookCopy getCopy() { return copy; }
    public void setCopy(BookCopy copy) { this.copy = copy; }
    public LocalDate getBorrowOn() { return borrowOn; }
    public void setBorrowOn(LocalDate borrowOn) { this.borrowOn = borrowOn; }
    public LocalDate getDueOn() { return dueOn; }
    public void setDueOn(LocalDate dueOn) { this.dueOn = dueOn; }
    public LocalDate getReturnOn() { return returnOn; }
    public void setReturnOn(LocalDate returnOn) { this.returnOn = returnOn; }
    public int getRenewed() { return renewed; }
    public void setRenewed(int renewed) { this.renewed = renewed; }
    public long getFinePerDay() { return finePerDay; }
    public void setFinePerDay(long finePerDay) { this.finePerDay = finePerDay; }
    public long getLostFee() { return lostFee; }
    public void setLostFee(long lostFee) { this.lostFee = lostFee; }
    public long getPaid() { return paid; }
    public void setPaid(long paid) { this.paid = paid; }
    public String getIssuedBy() { return issuedBy; }
    public void setIssuedBy(String issuedBy) { this.issuedBy = issuedBy; }
    public String getReturnedBy() { return returnedBy; }
    public void setReturnedBy(String returnedBy) { this.returnedBy = returnedBy; }
}
