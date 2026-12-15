package com.vlib.service;

import java.util.logging.Logger;

import org.springframework.stereotype.Service;

import com.vlib.dal.AuditDAO;
import com.vlib.model.SessionUser;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

/** Ghi nhật ký thao tác (US-56). Ghi lỗi thì chỉ cảnh báo, không làm hỏng thao tác chính. */
@Service
public class AuditService {

    private static final Logger LOG = Logger.getLogger(AuditService.class.getName());

    public void log(HttpServletRequest request, String action, String detail) {
        HttpSession s = request.getSession(false);
        SessionUser u = s == null ? null : (SessionUser) s.getAttribute("user");
        log(u == null ? "(khách)" : u.getUsername(), action, detail);
    }

    public void log(String username, String action, String detail) {
        try (AuditDAO dao = new AuditDAO()) {
            dao.insert(username, action, detail);
        } catch (RuntimeException e) {
            LOG.warning("Không ghi được nhật ký: " + e.getMessage());
        }
    }
}
