package com.vlib.dal;

import static com.vlib.dal.DaoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.vlib.model.Reader;

/** Cấp thẻ, gia hạn và xóa thẻ độc giả; giữ an toàn cho bản sao đã từng được mượn. */
class ReaderDAOTest {

    @Test
    void capTheSinhMaVaChanTrungEmail() {
        requireDb();
        List<Long> readers = new ArrayList<>();
        try (ReaderDAO dao = new ReaderDAO()) {
            long id = newReader(); readers.add(id);
            Reader r = dao.getById(id);
            assertTrue(r.getCode().matches("DG\\d{7,}"), "Mã thẻ dạng DG + số: " + r.getCode());
            assertEquals("ACTIVE", r.getStatus());
            assertTrue(dao.emailExists(r.getEmail(), null));
            assertFalse(dao.emailExists(r.getEmail(), id), "Sửa chính thẻ đó thì không tính trùng email");

            Reader copy = new Reader();
            copy.setName("TEST Trùng"); copy.setEmail(r.getEmail());
            assertThrows(DataException.class, () -> dao.insert(copy), "Email trùng phải bị từ chối");
        } finally {
            cleanup(List.of(), readers);
        }
    }

    @Test
    void luuMaSinhVienNgaySinhVaChanTrungMa() {
        requireDb();
        List<Long> readers = new ArrayList<>();
        try (ReaderDAO dao = new ReaderDAO()) {
            long id = newReader(); readers.add(id);
            Reader r = dao.getById(id);
            r.setStudentCode("TEST" + id); r.setGender("Nam"); r.setBirthDate("2004-09-02"); r.setAddress("1 Lê Duẩn");
            dao.update(r);
            Reader back = dao.getById(id);
            assertEquals("TEST" + id, back.getStudentCode());
            assertEquals("02/09/2004", back.getBirthDateText());
            assertTrue(dao.studentCodeExists("TEST" + id, null));
            assertFalse(dao.studentCodeExists("TEST" + id, id), "Sửa chính thẻ đó thì không tính trùng mã");

            long other = newReader(); readers.add(other);
            Reader o = dao.getById(other);
            o.setStudentCode("TEST" + id);
            assertThrows(DataException.class, () -> dao.update(o), "Mã sinh viên trùng phải bị từ chối");
            back.setStudentCode(""); back.setBirthDate("");
            dao.update(back);
            assertNull(dao.getById(id).getStudentCode(), "Ô trống lưu NULL để nhiều thẻ cùng không có mã");
        } finally {
            cleanup(List.of(), readers);
        }
    }

    @Test
    void giaHanTheHetHanThemMotNamTuHomNay() {
        requireDb();
        List<Long> readers = new ArrayList<>();
        try (ReaderDAO dao = new ReaderDAO()) {
            long id = newReader(); readers.add(id);
            exec("UPDATE readers SET status = 'EXPIRED', expiry_date = DATE_SUB(CURDATE(), INTERVAL 30 DAY) WHERE id = ?", id);
            dao.renewCard(id);
            assertEquals("ACTIVE", value("SELECT status FROM readers WHERE id = ?", id));
            assertEquals("1", value("SELECT expiry_date = DATE_ADD(CURDATE(), INTERVAL 1 YEAR) FROM readers WHERE id = ?", id),
                    "Thẻ đã hết hạn thì tính 1 năm từ hôm nay");
        } finally {
            cleanup(List.of(), readers);
        }
    }

    @Test
    void chiXoaTheVaBanSaoChuaTungMuon() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách xóa"); books.add(book);
            String used = newCopy(book, 1), unused = newCopy(book, 2);
            long borrower = newReader(), fresh = newReader();
            readers.add(borrower); readers.add(fresh);
            try (LoanDAO dao = new LoanDAO()) { dao.checkout(borrower, List.of(used), 14, 2000); }

            try (ReaderDAO dao = new ReaderDAO()) {
                assertEquals(0, dao.deleteIfNoLoans(borrower), "Độc giả đã mượn sách không được xóa");
                assertEquals(1, dao.deleteIfNoLoans(fresh));
            }
            try (BookCopyDAO dao = new BookCopyDAO()) {
                assertEquals(2, dao.maxIndex(book));
                assertEquals(0, dao.deleteIfUnused(used), "Bản sao đã mượn không được xóa");
                assertEquals(1, dao.deleteIfUnused(unused));
                assertEquals(1, dao.maxIndex(book));
            }
            try (BookDAO dao = new BookDAO()) {
                assertEquals(1, dao.countLoans(book), "Sách có lịch sử mượn: Controller dựa vào số này để chặn xóa");
            }
        } finally {
            cleanup(books, readers);
        }
    }
}
