package com.vlib.model;

import com.vlib.service.Fmt;

/** Một dòng trong bảng users, dùng cho trang Quản lý người dùng. */
public class UserAccount {
    private long id;
    private String username;
    private String fullName;
    private String role;      // ADMIN | LIBRARIAN | READER
    private String status;    // ACTIVE | LOCKED
    private Long readerId;
    private String readerCode;
    private int hue;

    public String getRoleLabel() {
        return SessionUser.ADMIN.equals(role) ? "Quản trị viên" : SessionUser.LIBRARIAN.equals(role) ? "Thủ thư" : "Độc giả";
    }
    public String getInitials() { return Fmt.initials(fullName); }
    public boolean isLocked() { return "LOCKED".equals(status); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getReaderId() { return readerId; }
    public void setReaderId(Long readerId) { this.readerId = readerId; }
    public String getReaderCode() { return readerCode; }
    public void setReaderCode(String readerCode) { this.readerCode = readerCode; }
    public int getHue() { return hue; }
    public void setHue(int hue) { this.hue = hue; }
}
