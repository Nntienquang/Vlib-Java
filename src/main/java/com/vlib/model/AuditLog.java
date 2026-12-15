package com.vlib.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Một dòng nhật ký thao tác: ai làm gì, lúc nào - bảng audit_logs. */
public class AuditLog {
    private long id;
    private LocalDateTime at;
    private String username;
    private String action;
    private String detail;

    public String getAtText() { return at == null ? "" : at.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss")); }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    public LocalDateTime getAt() { return at; }
    public void setAt(LocalDateTime at) { this.at = at; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getAction() { return action; }
    public void setAction(String action) { this.action = action; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
}
