package com.vlib.service;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;

import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

/** Kiểm tra ảnh bìa (US-15) theo nội dung file, không theo tên đuôi; chặn tên file lạ. */
class CoverStorageTest {

    /** MultipartFile tối giản để thử, không cần máy chủ. */
    private static MultipartFile file(String name, byte[] data) {
        return new MultipartFile() {
            public String getName() { return "coverFile"; }
            public String getOriginalFilename() { return name; }
            public String getContentType() { return "image/png"; }
            public boolean isEmpty() { return data.length == 0; }
            public long getSize() { return data.length; }
            public byte[] getBytes() { return data; }
            public InputStream getInputStream() { return new ByteArrayInputStream(data); }
            public void transferTo(File dest) { throw new UnsupportedOperationException(); }
        };
    }

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0};

    @Test
    void nhanPngVaJpgTheoNoiDung() {
        assertNull(CoverStorage.check(file("bia.png", PNG)));
        assertNull(CoverStorage.check(file("anh-chup.PNG.jpg", JPG)), "Tên đuôi không quan trọng, nội dung là JPEG");
        assertNull(CoverStorage.check(null), "Không chọn ảnh thì không lỗi");
        assertNull(CoverStorage.check(file("x.png", new byte[0])));
    }

    @Test
    void tuChoiFileGiaAnhVaQuaLon() {
        assertEquals("Chỉ nhận ảnh JPG hoặc PNG.", CoverStorage.check(file("shell.png", "<% out.print(1); %>".getBytes())));
        assertEquals("Chỉ nhận ảnh JPG hoặc PNG.", CoverStorage.check(file("a.gif", "GIF89a....".getBytes())));
        byte[] big = new byte[(int) CoverStorage.MAX_BYTES + 1];
        System.arraycopy(JPG, 0, big, 0, JPG.length);
        assertEquals("Ảnh bìa tối đa 2 MB.", CoverStorage.check(file("to.jpg", big)));
    }

    @Test
    void chiDocTenFileDungMau() {
        assertNull(CoverStorage.find("../../etc/passwd"));
        assertNull(CoverStorage.find("book-1-abcdef12.jsp"));
        assertNull(CoverStorage.find("book-1-ABCDEF12.png"), "Chữ hoa không đúng mẫu máy chủ đặt");
        assertTrue("book-12-a1b2c3d4.jpg".matches(CoverStorage.NAME_PATTERN));
    }

    @Test
    void anhMauDongGoiDuChoMotTramSach() {
        for (int id = 1; id <= 100; id++) {
            byte[] img = CoverStorage.seed("book-" + id + "-00000000.jpg");
            assertNotNull(img, "Thiếu ảnh mẫu sách " + id);
            assertEquals("jpg", CoverStorage.extension(img), "Ảnh mẫu sách " + id + " không phải JPEG");
        }
        assertNull(CoverStorage.seed("book-101-00000000.jpg"));
        assertNull(CoverStorage.seed("../db.properties"), "Không đọc file khác trong classpath");
    }
}
