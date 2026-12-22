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

    /** Số yêu cầu đặt trước đang giữ sách chờ độc giả đến lấy (badge trên menu Đặt trước). */
    @ModelAttribute("holdReadyCount")
    public long holdReadyCount() {
        return lib.getReservations().stream().filter(r -> com.vlib.model.Reservation.READY.equals(r.getStatus())).count();
    }

    @Autowired
    private com.vlib.service.payment.PaymentService payments;

    /** Số yêu cầu chuyển khoản đang chờ (badge trên menu Thanh toán), chỉ tính ở trang quản trị. */
    @ModelAttribute("paymentPendingCount")
    public long paymentPendingCount(jakarta.servlet.http.HttpServletRequest request) {
        if (!request.getRequestURI().contains("/admin")) return 0;
        try { return payments.countPending(); } catch (RuntimeException e) { return 0; }
    }

    /**
     * Có hiện khung "Tài khoản dùng thử khi demo" ở trang đăng nhập không.
     * Máy dev: mặc định hiện. VPS chạy thật: đặt VLIB_DEMO_ACCOUNTS=false trong /etc/vlib/vlib.env.
     */
    @ModelAttribute("demoAccounts")
    public boolean demoAccounts() {
        return !"false".equalsIgnoreCase(AppConfig.get("VLIB_DEMO_ACCOUNTS", "vlib.demo.accounts", "true"));
    }
}
