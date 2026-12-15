package com.vlib.controller;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.vlib.controller.admin.LoanAdminControllerAccess;

/** Chống open redirect: chỉ cho quay về trang quản trị nội bộ. */
class SafeBackTest {

    @Test
    void chiNhanDuongDanNoiBo() {
        assertEquals("/admin/readers/3", LoanAdminControllerAccess.safeBack("/admin/readers/3"));
        assertEquals("/admin/loans", LoanAdminControllerAccess.safeBack("https://evil.com"));
        assertEquals("/admin/loans", LoanAdminControllerAccess.safeBack("//evil.com/admin/"));
        assertEquals("/admin/loans", LoanAdminControllerAccess.safeBack("/admin/x\r\nSet-Cookie: a=b"));
        assertEquals("/admin/loans", LoanAdminControllerAccess.safeBack(null));
    }
}
