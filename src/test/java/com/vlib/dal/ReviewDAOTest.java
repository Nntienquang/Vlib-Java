package com.vlib.dal;

import static com.vlib.dal.DaoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Đánh giá: chỉ người đã mượn, mỗi người 1 đánh giá / sách, đánh giá bị ẩn không tính điểm. */
class ReviewDAOTest {

    @Test
    void chiNguoiDaMuonMoiDuocDanhGia() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách đánh giá"); books.add(book);
            String code = newCopy(book, 1);
            long reader = newReader(); readers.add(reader);
            try (ReviewDAO dao = new ReviewDAO()) { assertFalse(dao.hasBorrowed(reader, book)); }
            try (LoanDAO dao = new LoanDAO()) { dao.checkout(reader, List.of(code), 14, 2000); }
            try (ReviewDAO dao = new ReviewDAO()) { assertTrue(dao.hasBorrowed(reader, book), "Đang mượn cũng tính là đã mượn"); }
        } finally {
            cleanup(books, readers);
        }
    }

    @Test
    void moiNguoiMotDanhGiaVaDanhGiaAnKhongTinhDiem() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách điểm sao"); books.add(book);
            long a = newReader(), b = newReader(); readers.add(a); readers.add(b);
            try (ReviewDAO dao = new ReviewDAO()) {
                dao.save(book, a, 4, "Lần đầu");
                dao.save(book, a, 2, "Sửa lại");       // cùng người: sửa, không thêm dòng mới
                dao.save(book, b, 5, null);
                assertEquals(2, dao.ofBook(book, true).size());
                assertEquals(2, dao.find(book, a).getStars());
                assertEquals("Sửa lại", dao.find(book, a).getComment());
            }
            try (BookDAO dao = new BookDAO()) {
                assertEquals(3.5, dao.getById(book).getRating(), 0.001, "(2 + 5) / 2");
                assertEquals(2, dao.getById(book).getRatingCount());
            }
            try (ReviewDAO dao = new ReviewDAO()) {
                dao.setHidden(dao.find(book, a).getId(), true);
                assertEquals(1, dao.ofBook(book, false).size(), "Trang độc giả không thấy đánh giá bị ẩn");
            }
            try (BookDAO dao = new BookDAO()) {
                assertEquals(5.0, dao.getById(book).getRating(), 0.001, "Đánh giá bị ẩn không tính vào trung bình");
            }
            try (ReviewDAO dao = new ReviewDAO()) {
                assertEquals(1, dao.deleteOwn(book, b));
                assertNull(dao.find(book, b));
            }
        } finally {
            cleanup(books, readers);
        }
    }
}
