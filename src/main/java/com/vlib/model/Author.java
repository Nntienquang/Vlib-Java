package com.vlib.model;

/** Tác giả. Quan hệ nhiều-nhiều với đầu sách qua bảng book_authors. */
public class Author {
    private long id;
    private String name;
    private String nationality;
    private String bio;
    private Integer birthYear;  // năm sinh (Sprint 5), null nếu chưa rõ
    private int bookCount;      // số đầu sách của tác giả (tính bằng COUNT khi đọc danh sách)

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getNationality() { return nationality; }
    public void setNationality(String nationality) { this.nationality = nationality; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public int getBookCount() { return bookCount; }
    public void setBookCount(int bookCount) { this.bookCount = bookCount; }
    public Integer getBirthYear() { return birthYear; }
    public void setBirthYear(Integer birthYear) { this.birthYear = birthYear; }
}
