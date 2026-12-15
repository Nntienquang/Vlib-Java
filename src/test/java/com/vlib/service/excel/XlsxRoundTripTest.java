package com.vlib.service.excel;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Ghi file Excel rồi đọc lại phải ra đúng dữ liệu (US-42, US-43). */
class XlsxRoundTripTest {

    @Test
    void ghiRoiDocLaiTiengVietVaSo() throws IOException {
        XlsxWriter w = new XlsxWriter();
        w.sheet("Sách", List.of("ISBN", "Tên sách", "Số trang"))
         .row("9780132350884", "Lập trình <Java> & \"Spring\"", 464)
         .row(null, "Dế Mèn", 144L);
        List<List<String>> rows = XlsxReader.readFirstSheet(new ByteArrayInputStream(w.toBytes()));
        assertEquals(3, rows.size());
        assertEquals(List.of("ISBN", "Tên sách", "Số trang"), rows.get(0));
        assertEquals("9780132350884", rows.get(1).get(0));
        assertEquals("Lập trình <Java> & \"Spring\"", rows.get(1).get(1));
        assertEquals("464", rows.get(1).get(2));
        assertEquals("", rows.get(2).get(0), "Ô trống giữ đúng vị trí cột");
        assertEquals("Dế Mèn", rows.get(2).get(1));
    }

    @Test
    void tenCotExcel() {
        assertEquals("A", XlsxWriter.colName(0));
        assertEquals("Z", XlsxWriter.colName(25));
        assertEquals("AA", XlsxWriter.colName(26));
        assertEquals(27, XlsxReader.colIndex("AB12"));
    }

    @Test
    void fileKhongPhaiExcelBaoLoi() {
        assertThrows(IOException.class, () -> XlsxReader.readFirstSheet(new ByteArrayInputStream("xin chao".getBytes())));
    }
}
