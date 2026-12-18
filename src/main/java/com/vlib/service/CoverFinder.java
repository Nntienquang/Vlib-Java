package com.vlib.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vlib.config.AppConfig;

/**
 * Tìm ảnh bìa trên mạng theo tên sách và tác giả.
 * 1. Open Library (openlibrary.org): search.json lấy mã ảnh bìa, tải ảnh theo mã (không bị giới hạn như tải theo ISBN).
 * 2. Không có thì Google Books (books.googleapis.com), thường có sách tiếng Việt hơn.
 * Gửi User-Agent kèm email liên hệ như Open Library yêu cầu; mỗi lần gọi cách nhau ít nhất 1 giây.
 * Địa chỉ các dịch vụ đổi được bằng biến môi trường (dùng để kiểm thử với máy chủ giả).
 */
public final class CoverFinder {

    private static final Logger LOG = Logger.getLogger(CoverFinder.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
    private static long lastCall;

    /** Ảnh tìm được: nội dung file và nguồn (để ghi vào thông báo). */
    public record Found(byte[] data, String source) { }

    private CoverFinder() { }

    static String olBase() { return AppConfig.get("VLIB_COVER_OL_BASE", "vlib.cover.olBase", "https://openlibrary.org"); }
    static String olCovers() { return AppConfig.get("VLIB_COVER_OL_COVERS", "vlib.cover.olCovers", "https://covers.openlibrary.org"); }
    static String gbBase() { return AppConfig.get("VLIB_COVER_GB_BASE", "vlib.cover.gbBase", "https://www.googleapis.com"); }
    /** Phần scheme://host:port của gbBase, để nhận ảnh từ máy chủ giả khi kiểm thử. */
    static String gbHost() {
        URI u = URI.create(gbBase());
        return u.getScheme() + "://" + u.getAuthority();
    }
    static String contact() { return AppConfig.get("VLIB_COVER_CONTACT", "vlib.cover.contact", "thuvien@vlib.edu.vn"); }

    /** Tìm ảnh bìa, null nếu không có hoặc mạng lỗi (không bao giờ ném lỗi ra ngoài). */
    public static Found find(String title, String author) {
        if (title == null || title.isBlank()) return null;
        try {
            Found f = openLibrary(title, author);
            if (f == null) f = googleBooks(title, author);
            return f;
        } catch (Exception e) {
            LOG.warning("Tìm ảnh bìa cho \"" + title + "\" lỗi: " + e);
            return null;
        }
    }

    private static Found openLibrary(String title, String author) throws Exception {
        String url = olBase() + "/search.json?fields=cover_i,title&limit=5&title=" + enc(title)
                + (author == null || author.isBlank() ? "" : "&author=" + enc(firstAuthor(author)));
        JsonNode docs = getJson(url).path("docs");
        for (JsonNode d : docs) {
            long id = d.path("cover_i").asLong(0);
            if (id <= 0) continue;
            byte[] img = getImage(olCovers() + "/b/id/" + id + "-L.jpg?default=false");
            if (img != null) return new Found(img, "Open Library");
        }
        return null;
    }

    private static Found googleBooks(String title, String author) throws Exception {
        String q = "intitle:" + title + (author == null || author.isBlank() ? "" : " inauthor:" + firstAuthor(author));
        JsonNode items = getJson(gbBase() + "/books/v1/volumes?maxResults=5&printType=books&q=" + enc(q)).path("items");
        for (JsonNode it : items) {
            JsonNode links = it.path("volumeInfo").path("imageLinks");
            String link = links.path("thumbnail").asText(links.path("smallThumbnail").asText(""));
            if (link.isEmpty()) continue;
            // Ảnh lớn hơn ảnh thu nhỏ mặc định; bỏ hiệu ứng mép gập giấy
            if (link.startsWith("http://books.google")) link = "https://" + link.substring(7);
            link = link.replace("&edge=curl", "").replace("zoom=1", "zoom=2");
            // Chỉ tải ảnh từ máy chủ ảnh của Google Books (hoặc máy chủ đã cấu hình khi kiểm thử)
            if (link.startsWith("https://books.google") || link.startsWith(gbHost())) {
                byte[] img = getImage(link);
                if (img == null) img = getImage(link.replace("zoom=2", "zoom=1"));
                if (img != null) return new Found(img, "Google Books");
            }
        }
        return null;
    }

    /** "Robert C. Martin, Dean Wampler" -> "Robert C. Martin" */
    static String firstAuthor(String authors) {
        String a = authors.split("[,;&]")[0].trim();
        return a.isEmpty() ? authors.trim() : a;
    }

    private static JsonNode getJson(String url) throws Exception {
        HttpResponse<String> r = HTTP.send(request(url), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return r.statusCode() == 200 ? JSON.readTree(r.body()) : JSON.createObjectNode();
    }

    /** Ảnh JPG/PNG dưới 2 MB và lớn hơn 1 KB (ảnh 1x1 "không có bìa" bị bỏ qua), null nếu không đạt. */
    private static byte[] getImage(String url) throws Exception {
        HttpResponse<byte[]> r = HTTP.send(request(url), HttpResponse.BodyHandlers.ofByteArray());
        byte[] b = r.body();
        if (r.statusCode() != 200 || b == null || b.length < 1024 || b.length > CoverStorage.MAX_BYTES) return null;
        return CoverStorage.extension(b) == null ? null : b;
    }

    private static synchronized HttpRequest request(String url) throws InterruptedException {
        long wait = lastCall + 1000 - System.currentTimeMillis();
        if (wait > 0) Thread.sleep(wait);
        lastCall = System.currentTimeMillis();
        return HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", "VLib/1.0 (thu vien do an sinh vien; " + contact() + ")")
                .GET().build();
    }

    private static String enc(String s) { return URLEncoder.encode(s.trim(), StandardCharsets.UTF_8); }
}
