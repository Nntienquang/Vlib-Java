package com.vlib.config;

import org.springframework.stereotype.Component;
import org.springframework.web.context.ServletContextAware;

import jakarta.servlet.ServletContext;

/**
 * Số phiên bản gắn vào đường dẫn CSS/JS (?v=...) để trình duyệt lấy file mới sau mỗi lần cập nhật.
 * Nginx cho trình duyệt giữ /resources/ 7 ngày; không có số này thì người dùng vẫn chạy JavaScript cũ.
 * Đổi mỗi lần ứng dụng khởi động (mỗi lần update.sh). Dùng trong JSP: ${applicationScope.assetV}
 */
@Component
public class AssetVersion implements ServletContextAware {
    @Override
    public void setServletContext(ServletContext ctx) {
        ctx.setAttribute("assetV", Long.toString(System.currentTimeMillis() / 1000, 36));
    }
}
