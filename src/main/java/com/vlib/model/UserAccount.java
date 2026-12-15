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
    // Thông tin nhân viên (Sprint 5); tài khoản độc giả dùng thông tin trên thẻ
    private String staffCode;
    private String email;
    private String phone;
    private String gender;
    private String birthDate;      // yyyy-MM-dd hoặc ""
    private String position;
    private String createdAt;      // dd/MM/yyyy
    private String lastLoginAt;    // dd/MM/yyyy HH:mm hoặc ""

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
    public boolean isStaff() { return !SessionUser.READER.equals(role); }
    public String getBirthDateText() {
        return birthDate == null || birthDate.isEmpty() ? "" : Fmt.date(java.time.LocalDate.parse(birthDate));
    }
    public String getStaffCode() { return staffCode; }
    public void setStaffCode(String staffCode) { this.staffCode = staffCode; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getBirthDate() { return birthDate; }
    public void setBirthDate(String birthDate) { this.birthDate = birthDate; }
    public String getPosition() { return position; }
    public void setPosition(String position) { this.position = position; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
    public String getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(String lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public int getHue() { return hue; }
    public void setHue(int hue) { this.hue = hue; }
}
