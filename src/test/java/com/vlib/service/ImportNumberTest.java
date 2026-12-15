package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Đọc số trong file Excel nhập sách: chấp nhận dấu phân cách hàng nghìn, từ chối số lẻ. */
class ImportNumberTest {

    private static Integer read(String v, FormErrors e) { return BookImportService.number(e, "price", v, "Giá"); }

    @Test
    void docSoNguyenVaPhanCachHangNghin() {
        FormErrors e = new FormErrors();
        assertEquals(150000, read("150000", e));
        assertEquals(150000, read("150.000", e));
        assertEquals(150000, read("150,000", e));
        assertEquals(1250000, read("1.250.000", e));
        assertEquals(2020, read("2020.0", e), "Ô số của Excel có thể lưu dạng 2020.0");
        assertNull(read("  ", e));
        assertFalse(e.hasAny());
    }

    @Test
    void soLeVaChuBiBaoLoi() {
        FormErrors e1 = new FormErrors();
        assertNull(read("1.5", e1), "Trước khi sửa, 1.5 bị đọc thành 15");
        assertTrue(e1.hasAny());
        FormErrors e2 = new FormErrors();
        assertNull(read("12,34", e2));
        assertTrue(e2.hasAny());
        FormErrors e3 = new FormErrors();
        assertNull(read("abc", e3));
        assertTrue(e3.hasAny());
    }
}
