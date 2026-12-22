package com.vlib.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Chuẩn hóa ISBN để máy quét mã vạch EAN-13 trên bìa khớp với ISBN đã nhập. */
class IsbnKeyTest {

    @Test
    void isbn13GiuNguyenVaBoGachNgang() {
        assertEquals("9780132350884", LibraryService.isbnKey("978-0-13-235088-4"));
        assertEquals("9786049999990", LibraryService.isbnKey(" 9786049999990 "));
    }

    @Test
    void isbn10DoiSangIsbn13() {
        assertEquals("9780132350884", LibraryService.isbnKey("0132350882"));
        assertEquals("9780306406157", LibraryService.isbnKey("0-306-40615-2"));
        assertEquals("9781566199094", LibraryService.isbnKey("156619909X"));
    }

    @Test
    void khongPhaiIsbn() {
        assertNull(LibraryService.isbnKey("BK000101"));
        assertNull(LibraryService.isbnKey("DG2026001"));
        assertNull(LibraryService.isbnKey("12345"));
        assertNull(LibraryService.isbnKey(null));
    }
}
