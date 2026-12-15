package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.vlib.dal.AuthorDAO;

/** Tách ô "Tác giả" thành từng tên và kiểm tra dữ liệu (không cần CSDL). */
class AuthorNamesTest {

    @Test
    void tachTenTheoDauPhayBoTrungVaKhoangTrang() {
        assertEquals(List.of("Kathy Sierra", "Bert Bates"), AuthorDAO.splitNames("Kathy Sierra,  Bert   Bates "));
        assertEquals(List.of("Tô Hoài"), AuthorDAO.splitNames("Tô Hoài, tô hoài, ,"), "Bỏ tên trùng (không phân biệt hoa thường) và tên rỗng");
        assertTrue(AuthorDAO.splitNames(null).isEmpty());
    }

    @Test
    void kiemTraOTacGia() {
        FormErrors ok = new FormErrors();
        ok.authors("author", "Erich Gamma, Richard Helm");
        assertFalse(ok.hasAny());

        FormErrors empty = new FormErrors();
        empty.authors("author", " , , ");
        assertTrue(empty.hasAny(), "Chỉ có dấu phẩy là không có tác giả nào");

        FormErrors tooMany = new FormErrors();
        tooMany.authors("author", "A,B,C,D,E,F,G,H,I,J,K");
        assertTrue(tooMany.getMap().get("author").contains("Tối đa 10"));

        FormErrors tooLong = new FormErrors();
        tooLong.authors("author", "x".repeat(151));
        assertTrue(tooLong.getMap().get("author").contains("150"));
    }
}
