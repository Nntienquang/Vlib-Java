package com.vlib.job;

import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.vlib.service.LibraryService;

/**
 * Tác vụ chạy tự động (bật bằng <task:annotation-driven/> trong spring-config-mvc.xml).
 *  - 7:00 mỗi ngày: email nhắc sách sắp đến hạn và quá hạn (US-38, US-39).
 *  - Mỗi giờ: hủy yêu cầu đặt trước đã giữ sách quá N ngày, chuyển cho người kế tiếp (US-32).
 */
@Component
public class DailyJobs {

    private static final Logger LOG = Logger.getLogger(DailyJobs.class.getName());

    @Autowired
    private LibraryService lib;

    @Scheduled(cron = "0 0 7 * * *", zone = "Asia/Ho_Chi_Minh")
    public void remind() {
        try {
            int due = lib.sendDueSoonReminders();
            int over = lib.sendOverdueReminders();
            LOG.info("Nhắc hạn: " + due + " email sắp hạn, " + over + " email quá hạn.");
        } catch (RuntimeException e) {
            LOG.warning("Tác vụ nhắc hạn lỗi: " + e.getMessage());
        }
    }

    @Scheduled(cron = "0 5 * * * *", zone = "Asia/Ho_Chi_Minh")
    public void expireHolds() {
        try {
            int n = lib.expireHolds();
            if (n > 0) LOG.info("Đã hủy " + n + " yêu cầu đặt trước quá hạn giữ.");
        } catch (RuntimeException e) {
            LOG.warning("Tác vụ hủy giữ sách lỗi: " + e.getMessage());
        }
    }
}
