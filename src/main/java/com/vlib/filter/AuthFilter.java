package com.vlib.filter;

import java.io.IOException;

import com.vlib.model.SessionUser;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

/**
 * Servlet Filter kiểm tra đăng nhập và phân quyền (khai báo trong web.xml).
 *  - /account/**          : cần đăng nhập
 *  - /admin/**, /api/circulation/** : chỉ Quản trị viên và Thủ thư
 *  - /admin/users/**, /admin/settings, /admin/audit : chỉ Quản trị viên (sai quyền: trang 403)
 */
public class AuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) res;
        String ctx = request.getContextPath();
        String path = request.getRequestURI().substring(ctx.length());

        HttpSession session = request.getSession(false);
        SessionUser user = session == null ? null : (SessionUser) session.getAttribute("user");
        boolean api = path.startsWith("/api/");
        boolean staffOnly = path.startsWith("/admin") || path.startsWith("/api/circulation") || path.startsWith("/api/ai/");

        if (user == null) {
            if (api) { deny(response, 401, "Phiên đăng nhập đã hết, hãy đăng nhập lại."); return; }
            String next = request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            response.sendRedirect(ctx + "/login?next=" + java.net.URLEncoder.encode(next, "UTF-8"));
            return;
        }
        if (staffOnly && !user.isStaff()) {
            if (api) { deny(response, 403, "Chỉ thủ thư mới được dùng chức năng này."); return; }
            response.sendError(403);          // trang error/403.jsp (khai báo trong web.xml)
            return;
        }
        // Người dùng, Cài đặt, Nhật ký thao tác chỉ dành cho Quản trị viên (tab Phân quyền trong backlog)
        boolean adminOnly = path.startsWith("/admin/users") || path.startsWith("/admin/settings") || path.startsWith("/admin/audit");
        if (adminOnly && !SessionUser.ADMIN.equals(user.getRole())) {
            response.sendError(403);
            return;
        }
        chain.doFilter(req, res);
    }

    private void deny(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"ok\":false,\"message\":\"" + message + "\"}");
    }
}
