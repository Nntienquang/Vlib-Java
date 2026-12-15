package com.vlib.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Tên thao tác trong nhật ký được suy ra từ đường dẫn (US-56). */
class AuditActionTest {

    @Test
    void tenThaoTacTiengViet() {
        assertEquals("Đầu sách: xóa", AuditInterceptor.action("/admin/books/3/delete"));
        assertEquals("Phiếu mượn: thu phí", AuditInterceptor.action("/admin/loans/12/pay"));
        assertEquals("Độc giả: sửa", AuditInterceptor.action("/admin/readers/4"));
        assertEquals("Tài khoản: đổi mật khẩu", AuditInterceptor.action("/account/password"));
    }
}
