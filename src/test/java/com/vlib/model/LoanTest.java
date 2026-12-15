package com.vlib.model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

/** Quy tắc tính trạng thái, ngày trễ và phí của phiếu mượn (BR phí trễ hạn, đền sách). */
class LoanTest {

    private static Loan loan(int borrowedDaysAgo, int dueInDays, Integer returnedDaysAgo) {
        LocalDate today = LocalDate.now();
        Loan l = new Loan();
        l.setBorrowOn(today.minusDays(borrowedDaysAgo));
        l.setDueOn(today.plusDays(dueInDays));
        l.setReturnOn(returnedDaysAgo == null ? null : today.minusDays(returnedDaysAgo));
        l.setFinePerDay(2000);
        return l;
    }

    @Test
    void dangMuonChuaDenHan() {
        Loan l = loan(3, 11, null);
        assertEquals(Loan.BORROWING, l.getStatus());
        assertEquals(0, l.getOverdueDays());
        assertEquals(0, l.getFine());
        assertEquals(11, l.getDaysLeft());
    }

    @Test
    void denDungHanHomNayChuaTinhQuaHan() {
        Loan l = loan(14, 0, null);
        assertEquals(Loan.BORROWING, l.getStatus(), "Đúng ngày hạn trả vẫn chưa quá hạn");
        assertEquals(0, l.getFine());
    }

    @Test
    void quaHanBaNgayTinhPhi6000() {
        Loan l = loan(17, -3, null);
        assertEquals(Loan.OVERDUE, l.getStatus());
        assertEquals(3, l.getOverdueDays());
        assertEquals(6000, l.getFine());
        assertEquals(0, l.getFineOwed(), "Phiếu chưa đóng thì chưa tính là nợ");
        assertFalse(l.isRenewable(), "Sách quá hạn không được gia hạn");
    }

    @Test
    void traTreTinhDenNgayTraKhongPhaiHomNay() {
        // hạn 10 ngày trước, trả 6 ngày trước -> trễ 4 ngày
        Loan l = loan(24, -10, 6);
        assertEquals(Loan.RETURNED, l.getStatus());
        assertEquals(4, l.getOverdueDays());
        assertEquals(8000, l.getFine());
        assertEquals(8000, l.getFineOwed());
    }

    @Test
    void thuMotPhanThiConNoPhanCon() {
        Loan l = loan(24, -10, 6);
        l.setPaid(5000);
        assertEquals(3000, l.getFineOwed());
        l.setPaid(8000);
        assertEquals(0, l.getFineOwed());
        l.setPaid(9000);
        assertEquals(0, l.getFineOwed(), "Nợ không bao giờ âm");
    }

    @Test
    void baoMatCongTienDenVaoPhi() {
        Loan l = loan(20, -2, 0);
        l.setLostFee(150000);
        assertTrue(l.isLost());
        assertEquals(2 * 2000 + 150000, l.getFine());
    }

    @Test
    void traDungHanKhongCoPhi() {
        Loan l = loan(10, -1, 2);   // hạn hôm qua, trả 2 ngày trước -> đúng hạn
        assertEquals(0, l.getOverdueDays());
        assertEquals(0, l.getFine());
    }
}
