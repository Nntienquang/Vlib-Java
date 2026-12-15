package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Đánh giá của độc giả cho một đầu sách: 1–5 sao kèm nhận xét. */
public class Review {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private long id;
    private long bookId;
    private String bookTitle;
    private long readerId;
    private String readerName;
    private String readerCode;
    private int stars;
    private String comment;
    private LocalDateTime createdAt;
    private boolean hidden;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public long getBookId() { return bookId; }
    public void setBookId(long bookId) { this.bookId = bookId; }
    public String getBookTitle() { return bookTitle; }
    public void setBookTitle(String bookTitle) { this.bookTitle = bookTitle; }
    public long getReaderId() { return readerId; }
    public void setReaderId(long readerId) { this.readerId = readerId; }
    public String getReaderName() { return readerName; }
    public void setReaderName(String readerName) { this.readerName = readerName; }
    public String getReaderCode() { return readerCode; }
    public void setReaderCode(String readerCode) { this.readerCode = readerCode; }
    public int getStars() { return stars; }
    public void setStars(int stars) { this.stars = stars; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }

    /** Ngày đánh giá dạng 05/12/2026. */
    public String getDateText() { return createdAt == null ? "" : createdAt.format(FMT); }
    /** "★★★★☆" để hiển thị nhanh trong bảng. */
    public String getStarsText() { return "★".repeat(stars) + "☆".repeat(Math.max(0, 5 - stars)); }
}
