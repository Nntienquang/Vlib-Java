package com.vlib.model;

/** Yêu cầu đặt trước một đầu sách đã được mượn hết. */
public class Reservation {
    public static final String WAITING = "WAITING";
    public static final String READY = "READY";

    private long id;
    private Reader reader;
    private Book book;
    private String createdDate;
    private String status = WAITING;
    private int position = 1;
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
}
