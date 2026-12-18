package com.vlib.dal;

import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.vlib.model.Book;
import com.vlib.model.BookCopy;
import com.vlib.model.PageResult;
import com.vlib.model.Loan;
import com.vlib.model.Reader;

/**
 * Truy vấn bảng loans (phiếu mượn).
 * Mượn và trả dùng TRANSACTION: hoặc lưu tất cả, hoặc không lưu gì.
 */
public class LoanDAO extends DBContext {

    /** Ghép tổng tiền đã thu của từng phiếu (bảng fine_payments). */
    private static final String PAID_JOIN =
            "LEFT JOIN (SELECT loan_id, SUM(amount) AS paid FROM fine_payments GROUP BY loan_id) p ON p.loan_id = l.id";

    /** Biểu thức SQL tính phí còn nợ của phiếu đã đóng (trễ hạn x phí/ngày + tiền đền - đã thu). */
    public static final String OWED_SQL =
            "(GREATEST(DATEDIFF(l.return_date, l.due_date), 0) * l.fine_per_day + l.lost_fee - COALESCE(p.paid, 0))";

    /** Id các yêu cầu đặt trước vừa chuyển sang READY ở lần returnCopies gần nhất (để gửi email). */
    private final List<Long> promoted = new ArrayList<>();
    public List<Long> getPromoted() { return promoted; }

    public List<Loan> getAll(Map<Long, Reader> readers, Map<String, BookCopy> copies) {
        List<Loan> list = new ArrayList<>();
        String sql = "SELECT l.*, COALESCE(p.paid, 0) AS paid FROM loans l " + PAID_JOIN + " ORDER BY l.id";
        try (PreparedStatement st = connection.prepareStatement(sql);
             ResultSet rs = st.executeQuery()) {
            while (rs.next()) {
                Reader r = readers.get(rs.getLong("reader_id"));
                BookCopy c = copies.get(rs.getString("copy_code"));
                if (r == null || c == null) continue;
                Loan l = new Loan();
                l.setId(rs.getLong("id"));
                l.setReader(r);
                l.setCopy(c);
                l.setBorrowOn(rs.getDate("borrow_date").toLocalDate());
                l.setDueOn(rs.getDate("due_date").toLocalDate());
                Date ret = rs.getDate("return_date");
                l.setReturnOn(ret == null ? null : ret.toLocalDate());
                l.setRenewed(rs.getInt("renewed"));
                l.setFinePerDay(rs.getLong("fine_per_day"));
                l.setLostFee(rs.getLong("lost_fee"));
        l.setIssuedBy(rs.getString("issued_by"));
        l.setReturnedBy(rs.getString("returned_by"));
                l.setIssuedBy(rs.getString("issued_by"));
                l.setReturnedBy(rs.getString("returned_by"));
                l.setPaid(rs.getLong("paid"));
                list.add(l);
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return list;
    }

    /**
     * Cho mượn nhiều bản sao trong MỘT transaction.
     * SELECT ... FOR UPDATE khóa dòng bản sao: nếu hai thủ thư cùng quét một cuốn,
     * người thứ hai phải chờ, sau đó thấy cuốn sách đã được mượn và bị từ chối.
     */
    public void checkout(long readerId, List<String> codes, int loanDays, long finePerDay) {
        checkout(readerId, codes, loanDays, finePerDay, null);
    }

    /** Như trên, ghi thêm tên đăng nhập thủ thư cho mượn (cột issued_by, Sprint 5). */
    public void checkout(long readerId, List<String> codes, int loanDays, long finePerDay, String issuedBy) {
        try {
            connection.setAutoCommit(false);
            for (String code : codes) {
                long bookId;
                try (PreparedStatement lock = connection.prepareStatement(
                        "SELECT book_id FROM book_copies WHERE code = ? FOR UPDATE")) {
                    lock.setString(1, code);
                    try (ResultSet rs = lock.executeQuery()) {
                        if (!rs.next()) throw new DataException("Không tìm thấy bản sao " + code + ".");
                        bookId = rs.getLong(1);
                    }
                }
                try (PreparedStatement check = connection.prepareStatement(
                        "SELECT COUNT(*) FROM loans WHERE copy_code = ? AND return_date IS NULL")) {
                    check.setString(1, code);
                    try (ResultSet rs = check.executeQuery()) {
                        rs.next();
                        if (rs.getInt(1) > 0) throw new DataException("Cuốn " + code + " vừa được người khác mượn.");
                    }
                }
                try (PreparedStatement ins = connection.prepareStatement(
                        "INSERT INTO loans (reader_id, copy_code, borrow_date, due_date, fine_per_day, issued_by) "
                      + "VALUES (?, ?, CURDATE(), DATE_ADD(CURDATE(), INTERVAL ? DAY), ?, ?)")) {
                    ins.setLong(1, readerId);
                    ins.setString(2, code);
                    ins.setInt(3, loanDays);
                    ins.setLong(4, finePerDay);
                    ins.setString(5, issuedBy);
                    ins.executeUpdate();
                }
                try (PreparedStatement up = connection.prepareStatement(
                        "UPDATE books SET borrow_count = borrow_count + 1 WHERE id = ?")) {
                    up.setLong(1, bookId);
                    up.executeUpdate();
                }
                // Độc giả đã nhận sách mình đặt trước: đóng yêu cầu (giữ làm lịch sử)
                try (PreparedStatement del = connection.prepareStatement(
                        "UPDATE reservations SET status = 'FULFILLED', closed_date = CURDATE(), closed_by = ? "
                      + "WHERE reader_id = ? AND book_id = ? AND status IN ('WAITING', 'READY')")) {
                    del.setString(1, issuedBy);
                    del.setLong(2, readerId);
                    del.setLong(3, bookId);
                    del.executeUpdate();
                }
            }
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            rollback();
            throw e instanceof DataException de ? de : new DataException(e);
        } finally {
            autoCommit();
        }
    }

    /**
     * Nhận trả các bản sao. Nếu đầu sách có người đặt trước,
     * yêu cầu đứng đầu hàng chờ chuyển sang READY (sách được giữ cho người đó).
     * Trả về số cuốn đã nhận.
     */
    public int returnCopies(List<String> codes) {
        return returnCopies(codes, null);
    }

    /** Như trên, ghi thêm tên đăng nhập thủ thư nhận trả (cột returned_by, Sprint 5). */
    public int returnCopies(List<String> codes, String returnedBy) {
        int count = 0;
        try {
            connection.setAutoCommit(false);
            for (String code : codes) {
                int n;
                try (PreparedStatement up = connection.prepareStatement(
                        "UPDATE loans SET return_date = CURDATE(), returned_by = ? WHERE copy_code = ? AND return_date IS NULL")) {
                    up.setString(1, returnedBy);
                    up.setString(2, code);
                    n = up.executeUpdate();
                }
                if (n == 0) continue;
                count += n;
                Long firstWaiting = null;
                try (PreparedStatement q = connection.prepareStatement(
                        "SELECT r.id FROM reservations r JOIN book_copies c ON c.book_id = r.book_id "
                      + "WHERE c.code = ? AND r.status = 'WAITING' ORDER BY r.id LIMIT 1")) {
                    q.setString(1, code);
                    try (ResultSet rs = q.executeQuery()) {
                        if (rs.next()) firstWaiting = rs.getLong(1);
                    }
                }
                if (firstWaiting != null) {
                    try (PreparedStatement ready = connection.prepareStatement(
                            "UPDATE reservations SET status = 'READY', ready_date = CURDATE() WHERE id = ?")) {
                        ready.setLong(1, firstWaiting);
                        ready.executeUpdate();
                    }
                    promoted.add(firstWaiting);
                }
            }
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            rollback();
            throw e instanceof DataException de ? de : new DataException(e);
        } finally {
            autoCommit();
        }
        return count;
    }

    /**
     * Danh sách phiếu mượn có lọc và phân trang bằng SQL.
     * status: BORROWING | OVERDUE | RETURNED | "" (tất cả); from/to: lọc theo ngày mượn (có thể null).
     */
    public PageResult<Loan> search(String status, String q, LocalDate from, LocalDate to, int page, int size) {
        String key = q == null ? "" : q.trim();
        String like = "%" + key + "%";
        String statusCond = switch (status == null ? "" : status) {
            case "BORROWING" -> " AND l.return_date IS NULL AND l.due_date >= CURDATE()";
            case "OVERDUE" -> " AND l.return_date IS NULL AND l.due_date < CURDATE()";
            case "RETURNED" -> " AND l.return_date IS NOT NULL";
            case "UNPAID" -> " AND l.return_date IS NOT NULL AND " + OWED_SQL + " > 0";
            default -> "";
        };
        String from_ = " FROM loans l " + PAID_JOIN + " JOIN readers r ON r.id = l.reader_id "
                + "JOIN book_copies bc ON bc.code = l.copy_code JOIN books b ON b.id = bc.book_id "
                + "WHERE (? = '' OR r.name LIKE ? OR r.code LIKE ? OR l.copy_code LIKE ? OR b.title LIKE ?) "
                + "AND (? IS NULL OR l.borrow_date >= ?) AND (? IS NULL OR l.borrow_date <= ?)" + statusCond;
        String cols = "SELECT l.*, COALESCE(p.paid, 0) AS paid, r.code AS r_code, r.name AS r_name, r.avatar_hue AS r_hue, r.email AS r_email, "
                + "b.id AS b_id, b.title AS b_title, " + BookDAO.AUTHOR_SQL + " AS b_author, b.cover_hue AS b_hue, b.cover_style AS b_style, b.cover_url AS b_cover, bc.shelf AS bc_shelf";
        try {
            long total;
            try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*)" + from_)) {
                bind(st, key, like, from, to);
                try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            List<Loan> list = new ArrayList<>();
            try (PreparedStatement st = connection.prepareStatement(cols + from_ + " ORDER BY l.borrow_date DESC, l.id DESC LIMIT ? OFFSET ?")) {
                int i = bind(st, key, like, from, to);
                st.setInt(i++, size);
                st.setInt(i, PageResult.offset(page, size));
                try (ResultSet rs = st.executeQuery()) {
                    while (rs.next()) list.add(mapJoined(rs));
                }
            }
            return new PageResult<>(list, page, size, total);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    private int bind(PreparedStatement st, String key, String like, LocalDate from, LocalDate to) throws SQLException {
        st.setString(1, key);
        st.setString(2, like);
        st.setString(3, like);
        st.setString(4, like);
        st.setString(5, like);
        Date f = from == null ? null : Date.valueOf(from);
        Date t = to == null ? null : Date.valueOf(to);
        st.setDate(6, f);
        st.setDate(7, f);
        st.setDate(8, t);
        st.setDate(9, t);
        return 10;
    }

    /** Dựng Loan kèm Reader, BookCopy, Book rút gọn từ một dòng JOIN. */
    private Loan mapJoined(ResultSet rs) throws SQLException {
        Reader r = new Reader();
        r.setId(rs.getLong("reader_id"));
        r.setCode(rs.getString("r_code"));
        r.setName(rs.getString("r_name"));
        r.setEmail(rs.getString("r_email"));
        r.setHue(rs.getInt("r_hue"));
        Book b = new Book();
        b.setId(rs.getLong("b_id"));
        b.setTitle(rs.getString("b_title"));
        b.setAuthor(rs.getString("b_author"));
        b.setHue(rs.getInt("b_hue"));
        b.setV(rs.getInt("b_style"));
        b.setCoverUrl(rs.getString("b_cover"));
        b.setShelf(rs.getString("bc_shelf"));
        BookCopy c = new BookCopy(rs.getString("copy_code"), b);
        Loan l = new Loan();
        l.setId(rs.getLong("id"));
        l.setReader(r);
        l.setCopy(c);
        l.setBorrowOn(rs.getDate("borrow_date").toLocalDate());
        l.setDueOn(rs.getDate("due_date").toLocalDate());
        Date ret = rs.getDate("return_date");
        l.setReturnOn(ret == null ? null : ret.toLocalDate());
        l.setRenewed(rs.getInt("renewed"));
        l.setFinePerDay(rs.getLong("fine_per_day"));
        l.setLostFee(rs.getLong("lost_fee"));
        l.setIssuedBy(rs.getString("issued_by"));
        l.setReturnedBy(rs.getString("returned_by"));
        l.setPaid(rs.getLong("paid"));
        return l;
    }

    /** Gia hạn thêm "days" ngày. */
    public void renew(long loanId, int days) {
        String sql = "UPDATE loans SET due_date = DATE_ADD(due_date, INTERVAL ? DAY), renewed = renewed + 1 WHERE id = ?";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setInt(1, days);
            st.setLong(2, loanId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /**
     * Báo mất sách: đóng phiếu (ngày trả = hôm nay), ghi tiền đền, chuyển bản sao sang LOST.
     * Hai câu lệnh trong một transaction.
     */
    public boolean markLost(long loanId, long fee) {
        return markLost(loanId, fee, null);
    }

    public boolean markLost(long loanId, long fee, String by) {
        try {
            connection.setAutoCommit(false);
            String code = null;
            try (PreparedStatement q = connection.prepareStatement(
                    "SELECT copy_code FROM loans WHERE id = ? AND return_date IS NULL FOR UPDATE")) {
                q.setLong(1, loanId);
                try (ResultSet rs = q.executeQuery()) { if (rs.next()) code = rs.getString(1); }
            }
            if (code == null) { connection.rollback(); return false; }
            try (PreparedStatement up = connection.prepareStatement(
                    "UPDATE loans SET return_date = CURDATE(), lost_fee = ?, returned_by = ? WHERE id = ?")) {
                up.setLong(1, fee);
                up.setString(2, by);
                up.setLong(3, loanId);
                up.executeUpdate();
            }
            try (PreparedStatement up = connection.prepareStatement("UPDATE book_copies SET status = 'LOST' WHERE code = ?")) {
                up.setString(1, code);
                up.executeUpdate();
            }
            connection.commit();
            return true;
        } catch (SQLException | RuntimeException e) {
            rollback();
            throw e instanceof DataException de ? de : new DataException(e);
        } finally {
            autoCommit();
        }
    }

    private void rollback() {
        try { connection.rollback(); } catch (SQLException ignored) { }
    }

    private void autoCommit() {
        try { connection.setAutoCommit(true); } catch (SQLException ignored) { }
    }
}
