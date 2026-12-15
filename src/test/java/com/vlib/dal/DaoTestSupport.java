package com.vlib.dal;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import com.vlib.model.Book;
import com.vlib.model.Reader;

/**
 * Hàm dùng chung cho test DAO. Test DAO chạy trên CSDL thật trong db.properties,
 * tự tạo dữ liệu riêng (tên bắt đầu bằng "TEST") và tự xóa sau khi chạy xong.
 * MySQL chưa chạy thì các test DAO được bỏ qua (Skipped), không báo lỗi.
 */
final class DaoTestSupport {

    private static Boolean ready;

    private DaoTestSupport() { }

    /** Gọi ở đầu mỗi test DAO: không kết nối được CSDL thì bỏ qua test. */
    static void requireDb() {
        if (ready == null) {
            try (DBContext db = new DBContext()) { ready = db.connection != null; }
            catch (RuntimeException | LinkageError e) { ready = false; }
        }
        assumeTrue(ready, "Chưa kết nối được MySQL (xem db.properties) nên bỏ qua test DAO");
    }

    /** Mã duy nhất cho mỗi lần chạy, tránh trùng ISBN, email, mã bản sao. */
    static String uniq() {
        return String.valueOf(System.nanoTime() % 1_000_000_000L);
    }

    static long newBook(String title) {
        Book b = new Book();
        b.setIsbn("979" + String.format("%010d", Long.parseLong(uniq())));
        b.setTitle(title);
        b.setCategory(firstCategory());
        b.setYear(2020);
        b.setPages(100);
        b.setDescription("Dữ liệu test, tự xóa");
        b.setShelf("T-01");
        b.setHue(200);
        b.setV(1);
        b.setPrice(80000);
        try (PublisherDAO p = new PublisherDAO()) { b.setPublisherId(p.findOrCreate("TEST NXB")); }
        long authorId;
        try (AuthorDAO a = new AuthorDAO()) { authorId = a.findOrCreate("TEST Tác Giả"); }
        try (BookDAO dao = new BookDAO()) {
            long id = dao.insert(b);
            dao.setAuthors(id, List.of(authorId));
            return id;
        }
    }

    static String newCopy(long bookId, int index) {
        String code = String.format("BK%04d%02d", bookId, index);
        try (BookCopyDAO dao = new BookCopyDAO()) { dao.insert(code, bookId, "T-01"); }
        return code;
    }

    static long newReader() {
        Reader r = new Reader();
        r.setName("TEST Độc Giả");
        r.setEmail("test" + uniq() + "@vlib.test");
        r.setPhone("0912345678");
        r.setType("Sinh viên");
        r.setFaculty("TEST");
        r.setClassName("TEST");
        try (ReaderDAO dao = new ReaderDAO()) { return dao.insert(r); }
    }

    /**
     * Xóa sách và độc giả test; bản sao, phiếu mượn, đặt trước, đánh giá, liên kết tác giả bị xóa theo
     * (ON DELETE CASCADE). Sau đó xóa tác giả / NXB tên "TEST..." không còn sách.
     */
    static void cleanup(List<Long> books, List<Long> readers) {
        for (Long id : readers) exec("DELETE FROM readers WHERE id = ?", id);
        for (Long id : books) exec("DELETE FROM books WHERE id = ?", id);
        exec("DELETE FROM authors WHERE name LIKE 'TEST%' AND NOT EXISTS (SELECT 1 FROM book_authors ba WHERE ba.author_id = authors.id)");
        exec("DELETE FROM publishers WHERE name LIKE 'TEST%' AND NOT EXISTS (SELECT 1 FROM books b WHERE b.publisher_id = publishers.id)");
    }

    static void exec(String sql, Object... params) {
        try (DBContext db = new DBContext(); PreparedStatement st = db.connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) st.setObject(i + 1, params[i]);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đọc một giá trị (cột đầu, dòng đầu) để kiểm tra kết quả trong CSDL. */
    static String value(String sql, Object... params) {
        try (DBContext db = new DBContext(); PreparedStatement st = db.connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) st.setObject(i + 1, params[i]);
            try (ResultSet rs = st.executeQuery()) { return rs.next() ? rs.getString(1) : null; }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    static String firstCategory() {
        return value("SELECT slug FROM categories ORDER BY slug LIMIT 1");
    }
}
