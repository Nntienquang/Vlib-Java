package com.vlib.dal;

import static com.vlib.dal.DaoTestSupport.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Mượn, trả, đặt trước và báo mất: các hàm dùng transaction của LoanDAO. */
class LoanDAOTest {

    @Test
    void muonRoiTraSach() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách mượn trả"); books.add(book);
            String code = newCopy(book, 1);
            long reader = newReader(); readers.add(reader);

            try (LoanDAO dao = new LoanDAO()) { dao.checkout(reader, List.of(code), 14, 2000); }
            assertEquals("1", value("SELECT COUNT(*) FROM loans WHERE copy_code = ? AND return_date IS NULL", code));
            assertEquals("1", value("SELECT borrow_count FROM books WHERE id = ?", book), "Lượt mượn phải tăng 1");

            try (LoanDAO dao = new LoanDAO()) {
                assertEquals(1, dao.returnCopies(List.of(code)));
                assertEquals(0, dao.returnCopies(List.of(code)), "Trả lần hai không còn phiếu nào để đóng");
            }
        } finally {
            cleanup(books, readers);
        }
    }

    @Test
    void khongChoMuonCuonDangCoNguoiMuonVaKhongGhiDoDang() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách mượn trùng"); books.add(book);
            String c1 = newCopy(book, 1), c2 = newCopy(book, 2);
            long a = newReader(), b = newReader(); readers.add(a); readers.add(b);

            try (LoanDAO dao = new LoanDAO()) { dao.checkout(a, List.of(c1), 14, 2000); }
            try (LoanDAO dao = new LoanDAO()) {
                // c2 còn trống nhưng c1 đang bị mượn: cả lượt phải bị hủy (rollback)
                assertThrows(DataException.class, () -> dao.checkout(b, List.of(c2, c1), 14, 2000));
            }
            assertEquals("0", value("SELECT COUNT(*) FROM loans WHERE reader_id = ?", b),
                    "Transaction phải rollback, không được tạo phiếu cho c2");
        } finally {
            cleanup(books, readers);
        }
    }

    @Test
    void traSachThiNguoiDauHangChoDuocGiuSach() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách đặt trước"); books.add(book);
            String code = newCopy(book, 1);
            long borrower = newReader(), first = newReader(), second = newReader();
            readers.addAll(List.of(borrower, first, second));

            try (LoanDAO dao = new LoanDAO()) { dao.checkout(borrower, List.of(code), 14, 2000); }
            exec("INSERT INTO reservations (reader_id, book_id, created_date, status) VALUES (?, ?, CURDATE(), 'WAITING')", first, book);
            exec("INSERT INTO reservations (reader_id, book_id, created_date, status) VALUES (?, ?, CURDATE(), 'WAITING')", second, book);

            try (LoanDAO dao = new LoanDAO()) {
                dao.returnCopies(List.of(code));
                assertEquals(1, dao.getPromoted().size());
            }
            assertEquals("READY", value("SELECT status FROM reservations WHERE reader_id = ?", first));
            assertEquals("WAITING", value("SELECT status FROM reservations WHERE reader_id = ?", second),
                    "Chỉ người đứng đầu hàng chờ được giữ sách");
        } finally {
            cleanup(books, readers);
        }
    }

    @Test
    void baoMatSachDongPhieuVaGhiTienDen() {
        requireDb();
        List<Long> books = new ArrayList<>(), readers = new ArrayList<>();
        try {
            long book = newBook("TEST Sách báo mất"); books.add(book);
            String code = newCopy(book, 1);
            long reader = newReader(); readers.add(reader);

            try (LoanDAO dao = new LoanDAO()) { dao.checkout(reader, List.of(code), 14, 2000); }
            long loanId = Long.parseLong(value("SELECT id FROM loans WHERE copy_code = ?", code));
            try (LoanDAO dao = new LoanDAO()) {
                assertTrue(dao.markLost(loanId, 80000));
                assertFalse(dao.markLost(loanId, 80000), "Phiếu đã đóng thì không báo mất lần nữa");
            }
            assertEquals("80000", value("SELECT lost_fee FROM loans WHERE id = ?", loanId));
            assertNotNull(value("SELECT return_date FROM loans WHERE id = ?", loanId), "Phiếu phải được đóng");
            assertEquals("LOST", value("SELECT status FROM book_copies WHERE code = ?", code));
        } finally {
            cleanup(books, readers);
        }
    }
}
