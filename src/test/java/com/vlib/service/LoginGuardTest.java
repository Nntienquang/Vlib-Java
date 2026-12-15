package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Tạm khóa đăng nhập sau 5 lần sai (US-06). */
class LoginGuardTest {

    @Test
    void namLanSaiThiBiKhoa() {
        LoginGuard g = new LoginGuard();
        for (int i = 1; i <= 4; i++) {
            assertEquals(5 - i, g.fail("admin"));
            assertEquals(0, g.secondsLocked("admin"));
        }
        assertEquals(0, g.fail("admin"));
        assertTrue(g.secondsLocked("ADMIN ") > 0, "Không phân biệt hoa thường, khoảng trắng");
    }

    @Test
    void dangNhapDungThiXoaDem() {
        LoginGuard g = new LoginGuard();
        g.fail("thuthu");
        g.fail("thuthu");
        g.success("thuthu");
        assertEquals(4, g.fail("thuthu"));
    }

    @Test
    void taiKhoanKhacKhongBiAnhHuong() {
        LoginGuard g = new LoginGuard();
        for (int i = 0; i < 5; i++) g.fail("a");
        assertEquals(0, g.secondsLocked("b"));
    }
}
