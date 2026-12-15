package com.vlib.model;

import com.vlib.service.Fmt;

/** Độc giả có thẻ thư viện. */
public class Reader {
    /** Các khoa gợi ý ở form đăng ký và cấp thẻ (dữ liệu demo dùng đúng các tên này). */
    public static final java.util.List<String> FACULTIES = java.util.List.of("Công nghệ thông tin", "Kinh tế", "Ngoại ngữ",
            "Sư phạm Ngữ văn", "Sư phạm Toán", "Khoa học tự nhiên", "Kỹ thuật xây dựng", "Điện tử viễn thông");

    private long id;
    private String code;
    private String studentCode;   // mã sinh viên / mã cán bộ (Sprint 5)
    private String name;
    private String gender;        // Nam | Nữ | Khác
    private String birthDate;     // yyyy-MM-dd (đúng định dạng ô <input type="date">), "" nếu chưa có
    private String address;
    private String email;
    private String phone;
    private String type;
    private String faculty;
    private String className;
    private String joinDate;
    private String expiryDate;
    private String status;   // ACTIVE | EXPIRED | LOCKED
    private int hue;

    // Tính từ danh sách phiếu mượn
    private int activeLoans;
    private int overdueLoans;
    private int dueSoon;
    private long fineDue;      // phí trễ đang tăng của sách chưa trả
    private long debt;         // phí còn nợ của phiếu đã đóng (phải nộp trước khi mượn tiếp)
    private int totalLoans;    // tổng số lượt đã mượn (0 thì mới được xóa thẻ)

    public String getInitials() { return Fmt.initials(name); }
    public String getShortName() { return Fmt.shortName(name); }
    public String getFineText() { return Fmt.money(fineDue); }
    public String getDebtText() { return Fmt.money(debt); }
    /** Tổng phải nộp = nợ của phiếu đã đóng + phí trễ đang tăng của sách chưa trả. */
    public String getTotalOwedText() { return Fmt.money(debt + fineDue); }
    public long getDebt() { return debt; }
    public void setDebt(long debt) { this.debt = debt; }
    public int getTotalLoans() { return totalLoans; }
    public void setTotalLoans(int totalLoans) { this.totalLoans = totalLoans; }

    /** Ngày sinh dạng dd/MM/yyyy để hiển thị. */
    public String getBirthDateText() {
        return birthDate == null || birthDate.isEmpty() ? "" : Fmt.date(java.time.LocalDate.parse(birthDate));
    }
    /** Nhãn của mã SV: sinh viên là "Mã sinh viên", còn lại là "Mã cán bộ". */
    public String getStudentCodeLabel() { return "Sinh viên".equals(type) ? "Mã sinh viên" : "Mã cán bộ"; }
    public String getStudentCode() { return studentCode; }
    public void setStudentCode(String studentCode) { this.studentCode = studentCode; }
    public String getGender() { return gender; }
    public void setGender(String gender) { this.gender = gender; }
    public String getBirthDate() { return birthDate; }
    public void setBirthDate(String birthDate) { this.birthDate = birthDate; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getFaculty() { return faculty; }
    public void setFaculty(String faculty) { this.faculty = faculty; }
    public String getClassName() { return className; }
    public void setClassName(String className) { this.className = className; }
    public String getJoinDate() { return joinDate; }
    public void setJoinDate(String joinDate) { this.joinDate = joinDate; }
    public String getExpiryDate() { return expiryDate; }
    public void setExpiryDate(String expiryDate) { this.expiryDate = expiryDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public int getHue() { return hue; }
    public void setHue(int hue) { this.hue = hue; }
    public int getActiveLoans() { return activeLoans; }
    public void setActiveLoans(int activeLoans) { this.activeLoans = activeLoans; }
    public int getOverdueLoans() { return overdueLoans; }
    public void setOverdueLoans(int overdueLoans) { this.overdueLoans = overdueLoans; }
    public int getDueSoon() { return dueSoon; }
    public void setDueSoon(int dueSoon) { this.dueSoon = dueSoon; }
    public long getFineDue() { return fineDue; }
    public void setFineDue(long fineDue) { this.fineDue = fineDue; }
}
