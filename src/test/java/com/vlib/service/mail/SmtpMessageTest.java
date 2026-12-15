package com.vlib.service.mail;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

/** Nội dung email MIME: tiêu đề tiếng Việt mã hóa UTF-8, thân HTML base64 (US-38). */
class SmtpMessageTest {

    @Test
    void tieuDeVaThanEmailMaHoaDung() {
        String msg = SmtpClient.buildMessage("thuvien@vlib.edu.vn", "Thư viện VLib", "a@b.vn", "Nhắc trả sách", "<p>Chào bạn</p>");
        assertTrue(msg.contains("Subject: =?UTF-8?B?" + Base64.getEncoder().encodeToString("Nhắc trả sách".getBytes(StandardCharsets.UTF_8)) + "?="));
        assertTrue(msg.contains("Content-Type: text/html; charset=UTF-8"));
        String body = msg.substring(msg.indexOf("\r\n\r\n") + 4).replace("\r\n", "");
        assertEquals("<p>Chào bạn</p>", new String(Base64.getDecoder().decode(body), StandardCharsets.UTF_8));
        assertFalse(msg.contains("\n.\r\n"), "Không có dòng chỉ gồm dấu chấm (kết thúc DATA sớm)");
    }
}
