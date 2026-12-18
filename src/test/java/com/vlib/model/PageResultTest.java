package com.vlib.model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Tính số trang, vị trí, kiểm tra tham số phân trang (US-51). */
class PageResultTest {

    @Test
    void tinhSoTrangVaKhoangDangXem() {
        PageResult<Integer> p = new PageResult<>(List.of(1, 2, 3), 3, 10, 23);
        assertEquals(3, p.getTotalPages());
        assertEquals(21, p.getFrom());
        assertEquals(23, p.getTo());
        assertTrue(p.isHasPrev());
        assertFalse(p.isHasNext());
    }

    @Test
    void offsetTheoTrang() {
        assertEquals(0, PageResult.offset(1, 10));
        assertEquals(40, PageResult.offset(5, 10));
    }

    @Test
    void thamSoSaiDuocDuaVeGiaTriAnToan() {
        assertEquals(1, PageResult.safePage(null));
        assertEquals(1, PageResult.safePage(-5));
        assertEquals(10, PageResult.safeSize(null, 10));
        assertTrue(PageResult.safeSize(100000, 10) <= 100, "Không cho xin quá 100 dòng một trang");
    }

    @Test
    void danhSachRongVanCoMotTrang() {
        PageResult<Integer> p = new PageResult<>(List.of(), 1, 10, 0);
        assertEquals(0, p.getFrom());
        assertFalse(p.isHasNext());
    }

    @Test
    void catDanhSachTrongBoNho() {
        java.util.List<Integer> all = java.util.stream.IntStream.rangeClosed(1, 45).boxed().toList();
        PageResult<Integer> p2 = PageResult.slice(all, 2, 20);
        assertEquals(java.util.List.of(21, 22, 23), p2.getItems().subList(0, 3));
        assertEquals(20, p2.getItems().size());
        PageResult<Integer> last = PageResult.slice(all, 99, 20);   // vượt quá: lùi về trang cuối
        assertEquals(3, last.getPage());
        assertEquals(5, last.getItems().size());
        assertEquals(41, last.getFrom());
        assertEquals(0, PageResult.slice(java.util.List.<Integer>of(), 1, 20).getItems().size());
    }
}
