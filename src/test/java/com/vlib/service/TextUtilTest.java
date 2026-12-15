package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** Tìm kiếm không dấu, tạo mã chủ đề, định dạng tiền, chống XSS khi ghép HTML. */
class TextUtilTest {

    @Test
    void boDauTiengViet() {
        assertEquals("lap trinh java", LibraryService.normalize("  Lập Trình JAVA "));
        assertEquals("duong", LibraryService.normalize("Đường"));
        assertEquals("", LibraryService.normalize(null));
    }

    @Test
    void taoMaChuDeTuTen() {
        assertEquals("ky-nang-song", LibraryService.slugify("Kỹ năng sống"));
        assertEquals("cong-nghe-thong-tin", LibraryService.slugify("  Công nghệ   thông tin! "));
    }

    @Test
    void dinhDangTien() {
        assertEquals("12.000 đ", Fmt.money(12000));
        assertEquals("0 đ", Fmt.money(0));
        assertEquals("1.250.000 đ", Fmt.money(1250000));
    }

    @Test
    void thoatKyTuHtml() {
        assertEquals("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;", Fmt.html("<script>alert('x')</script>"));
        assertEquals("A &amp; B", Fmt.html("A & B"));
    }

    @Test
    void maBanSao() {
        assertEquals("BK000102", LibraryService.copyCode(1, 2));
        assertEquals("BK002410", LibraryService.copyCode(24, 10));
    }
}
