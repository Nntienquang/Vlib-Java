package com.vlib.model;

/** Yêu cầu đặt trước một đầu sách đã được mượn hết. */
public class Reservation {
    public static final String WAITING = "WAITING";
    public static final String READY = "READY";
    // Sprint 5: yêu cầu đã đóng được giữ lại làm lịch sử thay vì xóa
    public static final String FULFILLED = "FULFILLED";   // độc giả đã nhận sách
    public static final String CANCELLED = "CANCELLED";   // độc giả hoặc thủ thư hủy
    public static final String EXPIRED = "EXPIRED";       // quá hạn giữ sách mà không đến lấy

    private long id;
    private Reader reader;
    private Book book;
    private String createdDate;
    private String status = WAITING;
    private int position = 1;
    private String closedDate = "";   // dd/MM/yyyy, chỉ có khi đã đóng
    private String closedBy;          // tên đăng nhập người hủy (null: hệ thống)
    private java.time.LocalDate readyOn;   // ngày bắt đầu giữ sách (khi READY)

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public Reader getReader() { return reader; }
    public void setReader(Reader reader) { this.reader = reader; }
    public Book getBook() { return book; }
    public void setBook(Book book) { this.book = book; }
    public String getCreatedDate() { return createdDate; }
    public void setCreatedDate(String createdDate) { this.createdDate = createdDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public java.time.LocalDate getReadyOn() { return readyOn; }
    public void setReadyOn(java.time.LocalDate readyOn) { this.readyOn = readyOn; }
    public String getReadyDate() { return com.vlib.service.Fmt.date(readyOn); }
    public int getPosition() { return position; }
    public void setPosition(int position) { this.position = position; }
    public String getClosedDate() { return closedDate; }
    public void setClosedDate(String closedDate) { this.closedDate = closedDate == null ? "" : closedDate; }
    public String getClosedBy() { return closedBy; }
    public void setClosedBy(String closedBy) { this.closedBy = closedBy; }
    public boolean isActive() { return WAITING.equals(status) || READY.equals(status); }
    public String getStatusLabel() {
        return switch (status) {
            case WAITING -> "Đang chờ";
            case READY -> "Đang giữ sách";
            case FULFILLED -> "Đã nhận sách";
            case CANCELLED -> "Đã hủy";
            case EXPIRED -> "Hết hạn giữ";
            default -> status;
        };
    }
    /** Hạn đến lấy sách (READY): ngày bắt đầu giữ + số ngày giữ trong Cài đặt. */
    public String holdUntil(int holdDays) {
        return readyOn == null ? "" : com.vlib.service.Fmt.date(readyOn.plusDays(holdDays));
    }
}
