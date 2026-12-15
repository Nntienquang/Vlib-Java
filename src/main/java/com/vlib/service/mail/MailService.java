package com.vlib.service.mail;

import java.io.InputStream;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.springframework.stereotype.Service;

import com.vlib.dal.EmailLogDAO;
import com.vlib.model.EmailLog;

/**
 * Gửi email của hệ thống và ghi mọi email vào bảng email_logs.
 *
 * Cấu hình trong resources/mail.properties. Mật khẩu SMTP nên đặt bằng biến môi trường
 * VLIB_MAIL_PASSWORD thay vì ghi vào file (để không lỡ đẩy lên GitHub).
 * Khi mail.enabled=false (mặc định), email KHÔNG gửi đi mà chỉ được ghi lại với trạng thái LOGGED
 * để xem ở trang Quản trị > Nhật ký email. Cách này đủ để demo và kiểm thử trên máy không có mạng.
 */
@Service
public class MailService {

    private static final Logger LOG = Logger.getLogger(MailService.class.getName());

    private final Properties cfg = new Properties();

    public MailService() {
        try (InputStream in = MailService.class.getResourceAsStream("/mail.properties")) {
            if (in != null) cfg.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Không đọc được mail.properties", e);
        }
        // Trên VPS có thể cấu hình bằng biến môi trường thay vì sửa file: VLIB_MAIL_ENABLED, VLIB_MAIL_HOST,
        // VLIB_MAIL_PORT, VLIB_MAIL_SSL, VLIB_MAIL_USERNAME, VLIB_MAIL_FROM (mật khẩu: VLIB_MAIL_PASSWORD)
        for (String k : new String[] {"enabled", "host", "port", "ssl", "username", "from"}) {
            String v = System.getenv("VLIB_MAIL_" + k.toUpperCase());
            if (v != null && !v.isBlank()) cfg.setProperty("mail." + k, v.trim());
        }
    }

    public boolean isEnabled() {
        return Boolean.parseBoolean(cfg.getProperty("mail.enabled", "false")) && !cfg.getProperty("mail.host", "").isBlank();
    }

    public String getHost() { return cfg.getProperty("mail.host", ""); }
    public String getFrom() { return cfg.getProperty("mail.from", "thuvien@vlib.edu.vn"); }

    /**
     * Gửi (hoặc chỉ ghi lại) một email. Không ném lỗi: thất bại được ghi trạng thái FAILED kèm lý do,
     * để một email lỗi không làm hỏng thao tác mượn/trả đang chạy.
     */
    public EmailLog send(String to, String subject, String html, String kind, Long readerId, String loanIds) {
        EmailLog log = new EmailLog();
        log.setTo(to);
        log.setSubject(subject);
        log.setBody(html);
        log.setKind(kind);
        log.setReaderId(readerId);
        log.setLoanIds(loanIds);
        if (!isEnabled()) {
            log.setStatus("LOGGED");
        } else {
            try {
                client().send(getFrom(), cfg.getProperty("mail.fromName", "Thư viện VLib"), to, subject, html);
                log.setStatus("SENT");
            } catch (Exception e) {
                log.setStatus("FAILED");
                log.setError(e.getMessage());
                LOG.log(Level.WARNING, "Gửi email tới " + to + " thất bại: " + e.getMessage());
            }
        }
        // Email đặt lại mật khẩu đã gửi đi thì không lưu link thật: ai đọc được nhật ký sẽ chiếm được tài khoản.
        // Chế độ thử (LOGGED, chưa có SMTP) vẫn giữ link để demo, và chỉ quản trị viên xem được.
        if ("RESET".equals(kind) && !"LOGGED".equals(log.getStatus()))
            log.setBody(html.replaceAll("token=[0-9a-fA-F]+", "token=(đã ẩn)"));
        try (EmailLogDAO dao = new EmailLogDAO()) { dao.insert(log); }
        return log;
    }

    private SmtpClient client() {
        String pass = System.getenv("VLIB_MAIL_PASSWORD");
        if (pass == null || pass.isBlank()) pass = cfg.getProperty("mail.password", "");
        return new SmtpClient(
                cfg.getProperty("mail.host"),
                Integer.parseInt(cfg.getProperty("mail.port", "465")),
                cfg.getProperty("mail.username", ""),
                pass,
                Boolean.parseBoolean(cfg.getProperty("mail.ssl", "true")),
                Integer.parseInt(cfg.getProperty("mail.timeoutMs", "15000")));
    }
}
