package com.vlib.model;

import com.vlib.service.Fmt;

/** Độc giả có thẻ thư viện. */
public class Reader {
    private long id;
    private String code;
    private String name;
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
