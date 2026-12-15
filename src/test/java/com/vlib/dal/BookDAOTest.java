package com.vlib.dal;

import static com.vlib.dal.DaoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.vlib.model.Book;
import com.vlib.model.PageResult;

/** CRUD, tìm kiếm và phân trang của BookDAO trên CSDL thật (giống bài CRUD Ô tô). */
class BookDAOTest {

    @Test
    void themDocSuaXoaSach() {
        requireDb();
        List<Long> books = new ArrayList<>();
        try (BookDAO dao = new BookDAO()) {
            long id = newBook("TEST Sách CRUD");
            books.add(id);

            Book b = dao.getById(id);
            assertNotNull(b, "Thêm xong phải đọc lại được");
            assertEquals("TEST Sách CRUD", b.getTitle());
            assertEquals(80000, b.getPrice());

            b.setTitle("TEST Sách CRUD đã sửa");
            dao.update(b);
            assertEquals("TEST Sách CRUD đã sửa", dao.getById(id).getTitle());

            assertTrue(dao.isbnExists(b.getIsbn(), null), "ISBN vừa thêm phải bị coi là đã có");
            assertFalse(dao.isbnExists(b.getIsbn(), id), "Sửa chính sách đó thì không tính trùng");

            dao.delete(id);
            assertNull(dao.getById(id), "Xóa xong không còn đọc được");
        } finally {
            cleanup(books, List.of());
        }
    }

    @Test
    void phanTrangDungSoDongVaKhongTrungGiuaCacTrang() {
        requireDb();
        try (BookDAO dao = new BookDAO()) {
            PageResult<Book> p1 = dao.search("", "", "title", false, 1, 5);
            PageResult<Book> p2 = dao.search("", "", "title", false, 2, 5);
            long total = Long.parseLong(value("SELECT COUNT(*) FROM books"));
            assertEquals(total, p1.getTotal(), "Tổng phải bằng COUNT(*) của bảng books");
            assertEquals(Math.min(5, total), p1.getItems().size());
            for (Book a : p1.getItems())
                for (Book b : p2.getItems())
                    assertNotEquals(a.getId(), b.getId(), "Trang 1 và trang 2 không được có sách trùng");
        }
    }

    @Test
    void timKiemTheoTenVaChongSqlInjection() {
        requireDb();
        List<Long> books = new ArrayList<>();
        try (BookDAO dao = new BookDAO()) {
            String key = "TESTTIM" + uniq();
            books.add(newBook("Sách " + key));
            assertEquals(1, dao.search(key, "", "", false, 1, 10).getTotal());
            assertEquals(0, dao.search("' OR 1=1 --", "", "", false, 1, 10).getTotal(),
                    "Chuỗi tấn công phải được coi là chữ thường, không trả về mọi sách");
        } finally {
            cleanup(books, List.of());
        }
    }
}
