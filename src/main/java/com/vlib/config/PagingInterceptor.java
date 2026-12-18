package com.vlib.config;

import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

import com.vlib.model.PageResult;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Trang vượt quá trang cuối (ví dụ xóa dòng duy nhất của trang 3 rồi quay lại trang 3, hoặc gõ page=999)
 * thì chuyển về trang cuối còn dữ liệu, thay vì hiện bảng trống "Hiển thị 41–40".
 * Áp dụng cho mọi trang GET có đối tượng "pg" (PageResult) trong Model.
 */
public class PagingInterceptor implements HandlerInterceptor {

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView mv) {
        if (mv == null || !"GET".equals(request.getMethod()) || mv.getViewName() == null || mv.getViewName().startsWith("redirect:")) return;
        if (!(mv.getModel().get("pg") instanceof PageResult<?> pg)) return;
        if (pg.getTotal() == 0 || pg.getPage() <= pg.getTotalPages()) return;
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        String query = request.getQueryString() == null ? "" : request.getQueryString().replaceAll("(^|&)page=[^&]*", "");
        if (query.startsWith("&")) query = query.substring(1);
        mv.clear();
        mv.setViewName("redirect:" + uri + "?" + (query.isEmpty() ? "" : query + "&") + "page=" + pg.getTotalPages());
    }
}
