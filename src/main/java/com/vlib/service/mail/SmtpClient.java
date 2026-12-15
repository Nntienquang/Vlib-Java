package com.vlib.service.mail;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Gửi email qua giao thức SMTP bằng Socket (chỉ dùng thư viện chuẩn của Java, không cần thêm JAR).
 *
 * Các bước giống hệt khi gõ tay bằng telnet:
 *   EHLO -> (STARTTLS) -> AUTH LOGIN -> MAIL FROM -> RCPT TO -> DATA -> nội dung -> "." -> QUIT
 *
 * Dùng với Gmail: host smtp.gmail.com, cổng 465 (SSL) hoặc 587 (STARTTLS),
 * mật khẩu là "Mật khẩu ứng dụng" 16 ký tự tạo trong tài khoản Google (không phải mật khẩu Gmail).
 */
public class SmtpClient {

    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final boolean ssl;        // true: cổng 465 (SSL ngay từ đầu); false: cổng 587 / 25 (STARTTLS nếu máy chủ hỗ trợ)
    private final int timeoutMs;

    private Socket socket;
    private BufferedReader in;
    private OutputStream out;

    public SmtpClient(String host, int port, String username, String password, boolean ssl, int timeoutMs) {
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
        this.ssl = ssl;
        this.timeoutMs = timeoutMs;
    }

    /** Gửi một email HTML tiếng Việt. Ném IOException kèm câu trả lời của máy chủ nếu thất bại. */
    public void send(String from, String fromName, String to, String subject, String html) throws IOException {
        try {
            open();
            expect(220);
            String ehlo = command("EHLO vlib.local", 250);
            if (!ssl && ehlo.contains("STARTTLS")) {
                command("STARTTLS", 220);
                upgradeToTls();
                command("EHLO vlib.local", 250);
            }
            if (username != null && !username.isBlank()) {
                command("AUTH LOGIN", 334);
                command(b64(username), 334);
                command(b64(password), 235);
            }
            command("MAIL FROM:<" + from + ">", 250);
            command("RCPT TO:<" + to + ">", 250, 251);
            command("DATA", 354);
            write(buildMessage(from, fromName, to, subject, html));
            command(".", 250);
            try { command("QUIT", 221); } catch (IOException ignored) { }
        } finally {
            close();
        }
    }

    /** Dựng nội dung MIME: tiêu đề mã hóa UTF-8 (=?UTF-8?B?...?=), thân HTML mã hóa base64. */
    static String buildMessage(String from, String fromName, String to, String subject, String html) {
        String date = ZonedDateTime.now().format(DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.US));
        StringBuilder sb = new StringBuilder();
        sb.append("Date: ").append(date).append("\r\n");
        sb.append("From: ").append(encodeWord(fromName)).append(" <").append(from).append(">\r\n");
        sb.append("To: <").append(to).append(">\r\n");
        sb.append("Subject: ").append(encodeWord(subject)).append("\r\n");
        sb.append("Message-ID: <").append(UUID.randomUUID()).append("@vlib.local>\r\n");
        sb.append("MIME-Version: 1.0\r\n");
        sb.append("Content-Type: text/html; charset=UTF-8\r\n");
        sb.append("Content-Transfer-Encoding: base64\r\n\r\n");
        String body = Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(html.getBytes(StandardCharsets.UTF_8));
        sb.append(body).append("\r\n");
        return sb.toString();
    }

    private static String encodeWord(String s) {
        return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)) + "?=";
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    private void open() throws IOException {
        if (ssl) {
            SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.startHandshake();
            socket = s;
        } else {
            socket = new Socket();
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
        }
        socket.setSoTimeout(timeoutMs);
        bindStreams();
    }

    private void upgradeToTls() throws IOException {
        SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                .createSocket(socket, host, port, true);
        s.startHandshake();
        socket = s;
        bindStreams();
    }

    private void bindStreams() throws IOException {
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = socket.getOutputStream();
    }

    private String command(String line, int... ok) throws IOException {
        write(line + "\r\n");
        return expect(ok);
    }

    private void write(String s) throws IOException {
        out.write(s.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    /** Đọc câu trả lời (có thể nhiều dòng "250-...") và kiểm tra mã. */
    private String expect(int... ok) throws IOException {
        StringBuilder all = new StringBuilder();
        String line;
        do {
            line = in.readLine();
            if (line == null) throw new IOException("Máy chủ SMTP đóng kết nối.");
            all.append(line).append('\n');
        } while (line.length() > 3 && line.charAt(3) == '-');
        int code = Integer.parseInt(line.substring(0, 3));
        for (int c : ok) if (c == code) return all.toString();
        throw new IOException("SMTP trả về: " + all.toString().trim());
    }

    private void close() {
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
    }
}
