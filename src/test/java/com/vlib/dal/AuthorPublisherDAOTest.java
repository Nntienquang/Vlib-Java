package com.vlib.dal;

import static com.vlib.dal.DaoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.vlib.model.Book;

/** Bảng authors, book_authors (nhiều-nhiều) và publishers (một-nhiều). */
class AuthorPublisherDAOTest {

    @Test
    void sachNhieuTacGiaGiuDungThuTuVaKhongXoaTacGiaConSach() {
        requireDb();
        List<Long> books = new ArrayList<>();
        try {
            long book = newBook("TEST Sách hai tác giả"); books.add(book);
            String u = uniq();
            long a, b;
            try (AuthorDAO dao = new AuthorDAO()) {
                a = dao.findOrCreate("TEST An " + u);
                b = dao.findOrCreate("TEST Bình " + u);
                assertEquals(a, dao.findOrCreate("TEST An " + u), "Tên đã có thì dùng lại, không tạo trùng");
            }
            try (BookDAO dao = new BookDAO()) {
                dao.setAuthors(book, List.of(b, a));
                assertEquals("TEST Bình " + u + ", TEST An " + u, dao.getById(book).getAuthor(), "Tên nối theo đúng thứ tự trên bìa");
                assertEquals(1, dao.search("TEST An " + u, "", "", false, 1, 10).getTotal(), "Tìm sách theo tên tác giả");
            }
            try (AuthorDAO dao = new AuthorDAO()) {
                assertEquals(0, dao.deleteIfNoBooks(a), "Tác giả còn sách không được xóa");
            }
            exec("DELETE FROM books WHERE id = ?", book);
            try (AuthorDAO dao = new AuthorDAO()) {
                assertEquals(1, dao.deleteIfNoBooks(a), "Hết sách thì xóa được");
                assertEquals(1, dao.deleteIfNoBooks(b));
            }
        } finally {
            cleanup(books, List.of());
        }
    }

    @Test
    void nhaXuatBanCoNhieuSachVaChanXoa() {
        requireDb();
        List<Long> books = new ArrayList<>();
        try {
            String name = "TEST NXB " + uniq();
            long pub;
            try (PublisherDAO dao = new PublisherDAO()) {
                pub = dao.findOrCreate(name);
                assertEquals(pub, dao.findOrCreate(name));
                assertTrue(dao.nameExists(name, null));
                assertFalse(dao.nameExists(name, pub));
            }
            long book = newBook("TEST Sách của NXB"); books.add(book);
            try (BookDAO dao = new BookDAO()) {
                Book b = dao.getById(book);
                b.setPublisherId(pub);
                dao.update(b);
                assertEquals(name, dao.getById(book).getPublisher(), "Tên NXB đọc qua khóa ngoại publisher_id");
            }
            try (PublisherDAO dao = new PublisherDAO()) {
                assertEquals(1, dao.getById(pub).getBookCount());
                assertEquals(0, dao.deleteIfNoBooks(pub), "NXB còn sách không được xóa");
            }
        } finally {
            cleanup(books, List.of());
        }
    }
}
