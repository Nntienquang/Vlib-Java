package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Year;

import org.junit.jupiter.api.Test;

/** Kiểm tra dữ liệu nhập phía server (US-13, US-53). */
class FormErrorsTest {

    @Test
    void batBuocNhap() {
        FormErrors e = new FormErrors();
        assertFalse(e.required("title", "   ", "Tên sách"));
        assertEquals("Tên sách không được để trống.", e.getMap().get("title"));
    }

    @Test
    void isbnHopLe() {
        FormErrors e = new FormErrors();
        e.isbn("a", "978-0-13-235088-4");
        e.isbn("b", "013235088X");
        e.isbn("c", "");
        assertFalse(e.hasAny());
    }

    @Test
    void isbnSai() {
        FormErrors e = new FormErrors();
        e.isbn("a", "123");
        e.isbn("b", "97801323508AB");
        assertEquals(2, e.getMap().size());
    }

    @Test
    void emailVaSoDienThoai() {
        FormErrors e = new FormErrors();
        e.email("ok", "minhanh@st.vlib.edu.vn");
        e.phone("ok2", "0912345678");
        assertFalse(e.hasAny());
        e.email("bad", "abc@");
        e.phone("bad2", "12ab");
        assertTrue(e.getMap().containsKey("bad"));
        assertTrue(e.getMap().containsKey("bad2"));
    }

    @Test
    void namXuatBanKhongOTuongLai() {
        FormErrors e = new FormErrors();
        e.yearNotFuture("y1", Year.now().getValue());
        assertFalse(e.hasAny());
        e.yearNotFuture("y2", Year.now().getValue() + 1);
        e.yearNotFuture("y3", 1500);
        assertEquals(2, e.getMap().size());
    }

    @Test
    void giuLoiDauTienCuaMoiO() {
        FormErrors e = new FormErrors();
        e.add("x", "Lỗi 1").add("x", "Lỗi 2");
        assertEquals("Lỗi 1", e.getMap().get("x"));
    }

    @Test
    void ngaySinhGioiTinhVaMaSinhVien() {
        FormErrors e = new FormErrors();
        e.birthDate("ok", "2005-04-30");
        e.birthDate("trong", "");
        e.gender("g", "Nữ");
        e.code("sv", "235748020001", "Mã sinh viên");
        assertFalse(e.hasAny(), e.getMap().toString());

        e.birthDate("tuongLai", java.time.LocalDate.now().plusDays(1).toString());
        e.birthDate("sai", "30/04/2005");
        e.birthDate("quaGia", "1900-01-01");
        e.gender("g2", "X");
        e.code("sv2", "ab", "Mã sinh viên");
        e.code("sv3", "QA 123", "Mã sinh viên");
        assertEquals(6, e.getMap().size(), e.getMap().toString());
    }
}
