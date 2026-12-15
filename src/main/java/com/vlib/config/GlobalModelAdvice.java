package com.vlib.config;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.vlib.model.Settings;
import com.vlib.service.LibraryService;

/**
 * Chạy trước MỌI Controller:
 *  - Nạp lại dữ liệu từ MySQL nếu đã cũ (lib.reloadIfStale()).
 *  - Thêm dữ liệu dùng chung vào Model cho mọi trang JSP (menu, footer, sidebar).
 */
@ControllerAdvice
public class GlobalModelAdvice {

    @Autowired
    private LibraryService lib;

    @ModelAttribute("settings")
    public Settings settings() {
        lib.reloadIfStale();
        return lib.getSettings();
    }

    @ModelAttribute("categories")
    public List<Map<String, String>> categories() {
        lib.reloadIfStale();
        return lib.getCategories();
    }

    /** Số phiếu quá hạn hiện ở badge đỏ trên menu quản trị. */
    @ModelAttribute("overdueCount")
    public int overdueCount() {
        lib.reloadIfStale();
        return lib.overdueLoans().size();
    }
}
