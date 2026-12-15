package com.vlib.model;

/** Bản sao vật lý của một đầu sách, có mã QR riêng (ví dụ BK000102 = sách 1, bản 02). */
public class BookCopy {
    public static final String AVAILABLE = "AVAILABLE";
    public static final String BORROWED = "BORROWED";
    public static final String HOLD = "HOLD"; // đang giữ cho người đặt trước
    // Tình trạng vật lý (cột book_copies.status). Khác GOOD thì không cho mượn.
    public static final String GOOD = "GOOD";
    public static final String DAMAGED = "DAMAGED";
    public static final String LOST = "LOST";
    public static final String RETIRED = "RETIRED";

    private String code;
    private Book book;
    private String shelf;
    private String status = AVAILABLE;
    private String dueDate = "";      // hạn trả nếu đang được mượn
    private Long holdForReaderId;     // giữ cho độc giả nào (khi HOLD)
    private String condition = GOOD;  // tình trạng vật lý
    private int loanCount;
    private String acquiredDate = "";  // ngày nhập kho dd/MM/yyyy (Sprint 5)            // số lần đã được mượn (bản chưa từng mượn mới được xóa)

    public BookCopy() { }
    public BookCopy(String code, Book book) {
        this.code = code;
        this.book = book;
        this.shelf = book.getShelf();
    }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public Book getBook() { return book; }
    public void setBook(Book book) { this.book = book; }
    public long getBookId() { return book.getId(); }
    public String getShelf() { return shelf; }
    public void setShelf(String shelf) { this.shelf = shelf; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getDueDate() { return dueDate; }
    public void setDueDate(String dueDate) { this.dueDate = dueDate; }
    public String getCondition() { return condition; }
    public void setCondition(String condition) { this.condition = condition == null ? GOOD : condition; }
    public boolean isUsable() { return GOOD.equals(condition); }
    /** Còn tính vào số bản của đầu sách (bản mất / đã thanh lý thì không). */
    public boolean isCounted() { return GOOD.equals(condition) || DAMAGED.equals(condition); }
    public String getConditionLabel() {
        return switch (condition) {
            case DAMAGED -> "Hỏng"; case LOST -> "Mất"; case RETIRED -> "Đã thanh lý"; default -> "Tốt";
        };
    }
    public int getLoanCount() { return loanCount; }
    public void setLoanCount(int loanCount) { this.loanCount = loanCount; }
    public Long getHoldForReaderId() { return holdForReaderId; }
    public void setHoldForReaderId(Long holdForReaderId) { this.holdForReaderId = holdForReaderId; }
    public String getAcquiredDate() { return acquiredDate; }
    public void setAcquiredDate(String acquiredDate) { this.acquiredDate = acquiredDate == null ? "" : acquiredDate; }
}
