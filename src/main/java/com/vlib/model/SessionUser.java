package com.vlib.model;

import java.io.Serializable;

import com.vlib.service.Fmt;

/** Người dùng đang đăng nhập, lưu trong HttpSession với tên "user". */
public class SessionUser implements Serializable {
    private static final long serialVersionUID = 1L;

    public static final String ADMIN = "ADMIN";
    public static final String LIBRARIAN = "LIBRARIAN";
    public static final String READER = "READER";

    private final String username;
    private final String name;
    private final String role;
    private final Long readerId;
    private final int hue;

    public SessionUser(String username, String name, String role, Long readerId, int hue) {
        this.username = username;
        this.name = name;
        this.role = role;
        this.readerId = readerId;
        this.hue = hue;
    }

    public boolean isStaff() { return ADMIN.equals(role) || LIBRARIAN.equals(role); }
    public String getRoleLabel() {
        return ADMIN.equals(role) ? "Quản trị viên" : LIBRARIAN.equals(role) ? "Thủ thư" : "Độc giả";
    }
    public String getInitials() { return Fmt.initials(name); }
    public String getShortName() { return Fmt.shortName(name); }
    public String getUsername() { return username; }
    public String getName() { return name; }
    public String getRole() { return role; }
    public Long getReaderId() { return readerId; }
    public int getHue() { return hue; }
}
