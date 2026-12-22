package com.vlib.service.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VietQrTest {

    @Test
    void crc16DungChuanCcittFalse() {
        // Giá trị kiểm tra chuẩn của CRC-16/CCITT-FALSE
        assertEquals(0x29B1, VietQr.crc16("123456789"));
    }

    @Test
    void chuoiVietQrDungCauTruc() {
        String p = VietQr.payload("970422", "0123456789", 6000, "VLIB12345678");
        assertTrue(p.startsWith("000201010212"), "Phải là QR động (01 = 12)");
        assertTrue(p.contains("38540010A00000072701240006970422011001234567890208QRIBFTTA"), p);
        assertTrue(p.contains("5303704"), "Đơn vị VND");
        assertTrue(p.contains("54046000"), "Số tiền 6000");
        assertTrue(p.contains("5802VN"));
        assertTrue(p.contains("62160812VLIB12345678"), "Nội dung chuyển khoản");
        String body = p.substring(0, p.length() - 4);
        assertTrue(body.endsWith("6304"));
        assertEquals(String.format("%04X", VietQr.crc16(body)), p.substring(p.length() - 4), "CRC cuối chuỗi");
    }

    @Test
    void boDauVaCatNoiDung() {
        assertEquals("Nop phi thu vien DG01", VietQr.ascii("Nộp phí thư viện – DG01!"));
        String p = VietQr.payload("970436", "1234", 1, "Nội dung rất dài vượt quá hai mươi lăm ký tự");
        assertTrue(p.contains("0825Noi dung rat dai vuot qu"), p);
    }

    @Test
    void tuChoiThamSoSai() {
        assertThrows(IllegalArgumentException.class, () -> VietQr.payload("97042", "0123", 1000, "x"));
        assertThrows(IllegalArgumentException.class, () -> VietQr.payload("970422", "01-23", 1000, "x"));
        assertThrows(IllegalArgumentException.class, () -> VietQr.payload("970422", "0123", 0, "x"));
    }

    @Test
    void timMaTrongNoiDungChuyenKhoan() {
        assertEquals("VLIB00012345", PaymentService.findCode("NGUYEN VAN A chuyen tien vlib00012345 ft"));
        assertEquals("VLIB98765432", PaymentService.findCode("MBVCB.123.VLIB98765432.CT tu 0123"));
        assertNull(PaymentService.findCode("chuyen tien VLIB1234"));
        assertNull(PaymentService.findCode(null));
    }
}
