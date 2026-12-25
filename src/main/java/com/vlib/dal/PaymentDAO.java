package com.vlib.dal;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.vlib.model.BankTransaction;
import com.vlib.model.PageResult;
import com.vlib.model.PaymentRequest;

/** Yêu cầu nộp phí chuyển khoản (payment_requests) và giao dịch ngân hàng SePay báo về (bank_transactions). */
public class PaymentDAO extends DBContext {

    private static final String SELECT = "SELECT p.*, r.name AS r_name, r.code AS r_code FROM payment_requests p "
                                       + "JOIN readers r ON r.id = p.reader_id ";

    public long insert(PaymentRequest p) {
        String sql = "INSERT INTO payment_requests (code, reader_id, amount, loan_ids, status, created_at, created_by) "
                   + "VALUES (?, ?, ?, ?, 'PENDING', NOW(), ?)";
        try (PreparedStatement st = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            st.setString(1, p.getCode());
            st.setLong(2, p.getReaderId());
            st.setLong(3, p.getAmount());
            st.setString(4, join(p.getLoanIds()));
            st.setString(5, p.getCreatedBy());
            st.executeUpdate();
            try (ResultSet k = st.getGeneratedKeys()) { k.next(); return k.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public boolean codeExists(String code) {
        try (PreparedStatement st = connection.prepareStatement("SELECT 1 FROM payment_requests WHERE code = ?")) {
            st.setString(1, code);
            try (ResultSet rs = st.executeQuery()) { return rs.next(); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public PaymentRequest byCode(String code) {
        List<PaymentRequest> l = list("WHERE p.code = ?", code);
        return l.isEmpty() ? null : l.get(0);
    }

    /** Yêu cầu đang chờ của một độc giả (mới nhất trước). */
    public List<PaymentRequest> pendingOf(long readerId) {
        return list("WHERE p.reader_id = ? AND p.status = 'PENDING' ORDER BY p.id DESC", readerId);
    }

    /** Hủy mọi yêu cầu đang chờ của độc giả (khi tạo yêu cầu mới với số tiền khác). */
    public void cancelPendingOf(long readerId, String actor) {
        String sql = "UPDATE payment_requests SET status = 'CANCELLED', confirmed_by = ? WHERE reader_id = ? AND status = 'PENDING'";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, actor);
            st.setLong(2, readerId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public boolean cancel(String code, String actor) {
        String sql = "UPDATE payment_requests SET status = 'CANCELLED', confirmed_by = ? WHERE code = ? AND status = 'PENDING'";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, actor);
            st.setString(2, code);
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /** Đánh dấu đã thanh toán; chỉ thành công một lần (yêu cầu chưa PAID). */
    public boolean markPaid(String code, String via, String by, String bankRef, long received) {
        String sql = "UPDATE payment_requests SET status = 'PAID', paid_at = NOW(), paid_via = ?, confirmed_by = ?, bank_ref = ?, "
                   + "received_amount = ? WHERE code = ? AND status <> 'PAID'";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setString(1, via);
            st.setString(2, by);
            st.setString(3, bankRef);
            st.setLong(4, received);
            st.setString(5, code);
            return st.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public PageResult<PaymentRequest> search(String status, String q, int page, int size) {
        StringBuilder where = new StringBuilder("WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if ("PAID".equals(status) || "CANCELLED".equals(status)) { where.append(" AND p.status = ?"); args.add(status); }
        else if ("PENDING".equals(status)) where.append(" AND p.status = 'PENDING'");
        if (q != null && !q.isBlank()) {
            where.append(" AND (p.code LIKE ? OR r.name LIKE ? OR r.code LIKE ?)");
            String like = "%" + q.trim() + "%";
            args.add(like); args.add(like); args.add(like);
        }
        long total;
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM payment_requests p JOIN readers r ON r.id = p.reader_id " + where)) {
            bind(st, args);
            try (ResultSet rs = st.executeQuery()) { rs.next(); total = rs.getLong(1); }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        int p = Math.max(1, Math.min(page, (int) Math.max(1, (total + size - 1) / size)));
        List<Object> a2 = new ArrayList<>(args);
        a2.add(size); a2.add(PageResult.offset(p, size));
        return new PageResult<>(list(where + " ORDER BY p.id DESC LIMIT ? OFFSET ?", a2.toArray()), p, size, total);
    }

    public long countPending() {
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM payment_requests WHERE status = 'PENDING'");
             ResultSet rs = st.executeQuery()) {
            rs.next(); return rs.getLong(1);
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    /* ---------- giao dịch ngân hàng ---------- */

    /** Lưu giao dịch SePay; trả về false nếu id này đã được xử lý (SePay gửi lại). */
    public boolean insertTransaction(BankTransaction t) {
        String sql = "INSERT INTO bank_transactions (sepay_id, gateway, account_number, amount, content, reference_code, received_at, matched_code, result) "
                   + "VALUES (?, ?, ?, ?, ?, ?, NOW(), ?, ?)";
        try (PreparedStatement st = connection.prepareStatement(sql)) {
            st.setLong(1, t.getSepayId());
            st.setString(2, cut(t.getGateway(), 50));
            st.setString(3, cut(t.getAccountNumber(), 30));
            st.setLong(4, t.getAmount());
            st.setString(5, cut(t.getContent(), 255));
            st.setString(6, cut(t.getReferenceCode(), 100));
            if (t.getMatchedCode() == null) st.setNull(7, Types.VARCHAR); else st.setString(7, t.getMatchedCode());
            st.setString(8, cut(t.getResult(), 255));
            st.executeUpdate();
            return true;
        } catch (SQLIntegrityConstraintViolationException dup) {
            return false;
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState())) return false;
            throw new DataException(e);
        }
    }

    public void updateTransactionResult(long sepayId, String matchedCode, String result) {
        try (PreparedStatement st = connection.prepareStatement("UPDATE bank_transactions SET matched_code = ?, result = ? WHERE sepay_id = ?")) {
            st.setString(1, matchedCode);
            st.setString(2, cut(result, 255));
            st.setLong(3, sepayId);
            st.executeUpdate();
        } catch (SQLException e) {
            throw new DataException(e);
        }
    }

    public List<BankTransaction> recentTransactions(int limit) {
        return transactions(limit, 0);
    }

    /** Giao dịch SePay báo về theo trang (mới nhất trước): COUNT(*) lấy tổng, LIMIT ? OFFSET ? lấy một trang. */
    public com.vlib.model.PageResult<BankTransaction> pageTransactions(int page, int size) {
        long total;
        try (PreparedStatement st = connection.prepareStatement("SELECT COUNT(*) FROM bank_transactions");
             ResultSet rs = st.executeQuery()) {
            rs.next();
            total = rs.getLong(1);
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return new com.vlib.model.PageResult<>(transactions(size, com.vlib.model.PageResult.offset(page, size)), page, size, total);
    }

    private List<BankTransaction> transactions(int limit, int offset) {
        List<BankTransaction> out = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement("SELECT * FROM bank_transactions ORDER BY id DESC LIMIT ? OFFSET ?")) {
            st.setInt(1, limit);
            st.setInt(2, offset);
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) {
                    BankTransaction t = new BankTransaction();
                    t.setId(rs.getLong("id"));
                    t.setSepayId(rs.getLong("sepay_id"));
                    t.setGateway(rs.getString("gateway"));
                    t.setAccountNumber(rs.getString("account_number"));
                    t.setAmount(rs.getLong("amount"));
                    t.setContent(rs.getString("content"));
                    t.setReferenceCode(rs.getString("reference_code"));
                    Timestamp ts = rs.getTimestamp("received_at");
                    t.setReceivedAt(ts == null ? null : ts.toLocalDateTime());
                    t.setMatchedCode(rs.getString("matched_code"));
                    t.setResult(rs.getString("result"));
                    out.add(t);
                }
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return out;
    }

    /* ---------- tiện ích ---------- */

    private List<PaymentRequest> list(String tail, Object... args) {
        List<PaymentRequest> out = new ArrayList<>();
        try (PreparedStatement st = connection.prepareStatement(SELECT + tail)) {
            bind(st, Arrays.asList(args));
            try (ResultSet rs = st.executeQuery()) {
                while (rs.next()) out.add(map(rs));
            }
        } catch (SQLException e) {
            throw new DataException(e);
        }
        return out;
    }

    private static void bind(PreparedStatement st, List<Object> args) throws SQLException {
        for (int i = 0; i < args.size(); i++) {
            Object a = args.get(i);
            if (a instanceof Integer n) st.setInt(i + 1, n);
            else if (a instanceof Long n) st.setLong(i + 1, n);
            else st.setString(i + 1, String.valueOf(a));
        }
    }

    private static PaymentRequest map(ResultSet rs) throws SQLException {
        PaymentRequest p = new PaymentRequest();
        p.setId(rs.getLong("id"));
        p.setCode(rs.getString("code"));
        p.setReaderId(rs.getLong("reader_id"));
        p.setReaderName(rs.getString("r_name"));
        p.setReaderCode(rs.getString("r_code"));
        p.setAmount(rs.getLong("amount"));
        p.setLoanIds(split(rs.getString("loan_ids")));
        p.setStatus(rs.getString("status"));
        p.setCreatedAt(time(rs, "created_at"));
        p.setCreatedBy(rs.getString("created_by"));
        p.setPaidAt(time(rs, "paid_at"));
        p.setPaidVia(rs.getString("paid_via"));
        p.setConfirmedBy(rs.getString("confirmed_by"));
        p.setBankRef(rs.getString("bank_ref"));
        p.setReceivedAmount(rs.getLong("received_amount"));
        return p;
    }

    private static LocalDateTime time(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toLocalDateTime();
    }

    static String join(List<Long> ids) {
        return ids.stream().map(String::valueOf).reduce((a, b) -> a + "," + b).orElse("");
    }

    static List<Long> split(String s) {
        List<Long> out = new ArrayList<>();
        if (s == null || s.isBlank()) return out;
        for (String part : s.split(",")) {
            try { out.add(Long.parseLong(part.trim())); } catch (NumberFormatException ignored) { }
        }
        return out;
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
