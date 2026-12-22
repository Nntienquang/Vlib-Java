package com.vlib.service;

import java.net.ProxySelector;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.vlib.config.AppConfig;
import com.vlib.model.Book;
import com.vlib.model.BookCopy;

/**
 * Tra thông tin sách khi thêm đầu sách: quét/gõ ISBN là điền sẵn tên, tác giả, năm, NXB, số trang, ngôn ngữ.
 *  1. Sách đã có trong thư viện (cùng ISBN / mã vạch) → báo để thêm bản sao, không tạo trùng.
 *  2. Open Library (miễn phí, không cần khóa, có nhiều sách Việt Nam mang ISBN 978-604...).
 *  3. Google Books (dự phòng; đặt VLIB_GOOGLE_BOOKS_KEY để không bị giới hạn lượt gọi chung).
 * Mã hàng hóa 893... không có trong thư viện mở: tra theo tên sách (searchTitle).
 * Tắt hẳn: VLIB_BOOK_LOOKUP=false. Kết quả chỉ là gợi ý, thủ thư kiểm tra lại trước khi lưu.
 */
@Service
public class BookLookupService {

    private static final Logger LOG = Logger.getLogger(BookLookupService.class.getName());
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, String> LANG = Map.of("vie", "Tiếng Việt", "vi", "Tiếng Việt", "eng", "Tiếng Anh", "en", "Tiếng Anh",
            "fre", "Tiếng Pháp", "fr", "Tiếng Pháp", "jpn", "Tiếng Nhật", "ja", "Tiếng Nhật", "chi", "Tiếng Trung", "zh", "Tiếng Trung");

    @Autowired
    private LibraryService lib;

    private final HttpClient http = HttpClient.newBuilder()
            .proxy(ProxySelector.getDefault())            // theo cấu hình proxy của JVM nếu có
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(6)).build();
    private final Map<String, Map<String, Object>> cache = new ConcurrentHashMap<>();

    public boolean isEnabled() {
        return !"false".equalsIgnoreCase(AppConfig.get("VLIB_BOOK_LOOKUP", "vlib.book.lookup", "true"));
    }

    /** Tra theo mã quét được (ISBN 978/979, ISBN-10 hoặc mã vạch 893...). */
    public Map<String, Object> lookup(String raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        String code = raw == null ? "" : raw.replaceAll("[\\s-]", "").toUpperCase();
        out.put("code", code);
        if (!LibraryService.looksLikeBookBarcode(code)) return msg(out, "invalid", "Mã " + code + " không giống ISBN hay mã vạch sách.");

        // 1. Đã có trong thư viện
        List<BookCopy> mine = lib.copiesByBarcode(code);
        Book existing = !mine.isEmpty() ? mine.get(0).getBook()
                : lib.getBooks().stream().filter(b -> code.equals(b.getBarcode()) || (LibraryService.isbnKey(code) != null
                        && LibraryService.isbnKey(code).equals(LibraryService.isbnKey(b.getIsbn())))).findFirst().orElse(null);
        if (existing != null) {
            out.put("bookId", existing.getId());
            out.put("title", existing.getTitle());
            return msg(out, "exists", "Sách “" + existing.getTitle() + "” đã có trong thư viện (" + existing.getTotalCopies()
                    + " bản). Muốn thêm cuốn, mở trang sửa sách và tăng số bản sao thay vì tạo đầu sách mới.");
        }
        String isbn = LibraryService.isbnKey(code);
        if (isbn == null) return msg(out, "notfound", "Mã " + code + " là mã hàng hóa (không phải ISBN) nên thư viện mở không tra được. "
                + "Xem ISBN 978-604-… ở trang bản quyền (mặt sau trang tên sách), hoặc gõ tên sách rồi bấm Tra theo tên.");
        if (!isEnabled()) return msg(out, "off", "Tra cứu tự động đang tắt (VLIB_BOOK_LOOKUP=false).");

        Map<String, Object> hit = cache.get(isbn);
        if (hit == null) {
            hit = openLibraryIsbn(isbn);
            if (hit == null) hit = googleIsbn(isbn);
            if (hit != null) { if (cache.size() > 500) cache.clear(); cache.put(isbn, hit); }
        }
        if (hit == null) {
            // Sách Việt tái bản thường chưa có trên thư viện mở: vẫn đoán được NXB từ tiền tố ISBN
            String pub = publisherOf(isbn);
            if (pub != null) out.put("publisher", pub);
            out.put("isbn", isbn);
            return msg(out, "notfound", "ISBN " + isbn + " chưa có trên Open Library / Google Books (sách tái bản hoặc sách mới thường gặp)."
                    + (pub != null ? " Mã này của " + pub + "." : "") + " Gõ tên sách trên bìa vào ô Tên sách để xem gợi ý ấn bản đã có trong thư viện hoặc trên Open Library.");
        }
        out.putAll(hit);
        out.put("isbn", isbn);
        return msg(out, "found", "Đã điền sẵn từ " + hit.get("source") + ". Kiểm tra lại trước khi lưu.");
    }

    /** Tiền tố ISBN 978-604-x của vài NXB lớn (đã đối chiếu với sách thật). */
    private static final Map<String, String> VN_PREFIX = Map.of(
            "9786040", "NXB Giáo dục Việt Nam", "9786041", "NXB Trẻ", "9786042", "NXB Kim Đồng");

    static String publisherOf(String isbn13) {
        return isbn13 == null || isbn13.length() < 7 ? null : VN_PREFIX.get(isbn13.substring(0, 7));
    }

    /** Bỏ dấu, chữ thường: "Trên Đường Băng" ~ "tren duong bang". */
    static String fold(String s) {
        if (s == null) return "";
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replace('đ', 'd').replace('Đ', 'D').toLowerCase().replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Tra theo tên (và tác giả nếu có): ấn bản đã có trong thư viện trước, rồi tối đa 5 gợi ý Open Library.
     *  Dùng cho sách tái bản (ISBN mới chưa có trên mạng), sách in mã 893 hoặc không có mã. */
    public Map<String, Object> searchTitle(String title, String author) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (title == null || title.isBlank()) return msg(out, "invalid", "Hãy gõ tên sách trước.");
        // 1. Ấn bản khác của cùng cuốn sách đã có trong thư viện: chép được cả chủ đề, kệ, giá
        String ft = fold(title);
        List<Map<String, Object>> local = new ArrayList<>();
        if (ft.length() >= 3) for (Book b : lib.getBooks()) {
            if (!fold(b.getTitle()).contains(ft) || local.size() >= 3) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("source", "Thư viện");
            m.put("bookId", b.getId());
            m.put("title", b.getTitle());
            if (b.getAuthor() != null) m.put("author", b.getAuthor());
            if (b.getPublisher() != null) m.put("publisher", b.getPublisher());
            if (b.getPages() > 0) m.put("pages", String.valueOf(b.getPages()));
            if (b.getLanguage() != null) m.put("language", b.getLanguage());
            if (b.getDescription() != null) m.put("description", b.getDescription());
            if (b.getCategory() != null) m.put("category", b.getCategory());
            if (b.getShelf() != null) m.put("shelf", b.getShelf());
            if (b.getPrice() > 0) m.put("price", String.valueOf(b.getPrice()));
            if (b.getYear() > 0) m.put("editionYear", b.getYear());
            if (b.getIsbn() != null) m.put("editionIsbn", b.getIsbn());
            local.add(m);
        }
        if (!isEnabled()) {
            out.put("items", local);
            return msg(out, local.isEmpty() ? "off" : "found", local.isEmpty() ? "Tra cứu tự động đang tắt (VLIB_BOOK_LOOKUP=false)." : "Chọn ấn bản đã có để chép thông tin.");
        }
        String q = "title=" + enc(title.trim()) + (author == null || author.isBlank() ? "" : "&author=" + enc(author.trim()));
        JsonNode root = get("https://openlibrary.org/search.json?" + q
                + "&fields=title,author_name,first_publish_year,publisher,number_of_pages_median,language,isbn&limit=5");
        List<Map<String, Object>> items = new ArrayList<>();
        if (root != null) for (JsonNode d : root.path("docs")) {
            Map<String, Object> m = fromOpenLibrary(d);
            String isbn = null;
            for (JsonNode i : d.path("isbn")) { String k = LibraryService.isbnKey(i.asText()); if (k != null) { isbn = k; break; } }
            if (isbn != null) m.put("isbn", isbn);
            items.add(m);
        }
        // Bản ghi đầy đủ (có ISBN, tác giả, năm, NXB) lên trước: Open Library có nhiều bản ghi trùng, thiếu thông tin
        items.sort(java.util.Comparator.comparingInt((Map<String, Object> m) -> -((m.containsKey("isbn") ? 2 : 0)
                + (String.valueOf(m.getOrDefault("author", "")).isBlank() ? 0 : 1) + (m.containsKey("year") ? 1 : 0) + (m.containsKey("publisher") ? 1 : 0))));
        List<Map<String, Object>> all = new ArrayList<>(local);
        for (Map<String, Object> m : items) { m.putIfAbsent("source", "Open Library"); all.add(m); }
        out.put("items", all);
        return msg(out, all.isEmpty() ? "notfound" : "found",
                all.isEmpty() ? "Không tìm thấy sách tên “" + title.trim() + "” trong thư viện lẫn Open Library. Hãy nhập tay."
                        : (local.isEmpty() ? "" : "Thư viện đã có ấn bản khác của sách này: chọn để chép thông tin (bản tái bản). ") + "Chọn đúng sách để điền sẵn.");
    }

    /* ---------------- nguồn dữ liệu ---------------- */

    private Map<String, Object> openLibraryIsbn(String isbn) {
        JsonNode root = get("https://openlibrary.org/search.json?isbn=" + isbn
                + "&fields=title,subtitle,author_name,first_publish_year,publisher,number_of_pages_median,language&limit=1");
        if (root == null || root.path("docs").isEmpty()) return null;
        return fromOpenLibrary(root.path("docs").get(0));
    }

    private Map<String, Object> fromOpenLibrary(JsonNode d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", "Open Library");
        m.put("title", d.path("title").asText(""));
        m.put("author", join(d.path("author_name"), 5));
        if (d.hasNonNull("first_publish_year")) m.put("year", d.path("first_publish_year").asInt());
        if (d.path("publisher").size() > 0) m.put("publisher", d.path("publisher").get(0).asText());
        if (d.hasNonNull("number_of_pages_median")) m.put("pages", d.path("number_of_pages_median").asInt());
        if (d.path("language").size() > 0) m.put("language", LANG.getOrDefault(d.path("language").get(0).asText(), "Khác"));
        return m;
    }

    private Map<String, Object> googleIsbn(String isbn) {
        String key = AppConfig.get("VLIB_GOOGLE_BOOKS_KEY", "vlib.google.books.key", "");
        JsonNode root = get("https://www.googleapis.com/books/v1/volumes?q=isbn:" + isbn + "&maxResults=1" + (key.isBlank() ? "" : "&key=" + enc(key)));
        if (root == null || root.path("totalItems").asInt() == 0 || root.path("items").isEmpty()) return null;
        JsonNode v = root.path("items").get(0).path("volumeInfo");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("source", "Google Books");
        m.put("title", v.path("title").asText("") + (v.hasNonNull("subtitle") ? ": " + v.path("subtitle").asText() : ""));
        m.put("author", join(v.path("authors"), 5));
        String date = v.path("publishedDate").asText("");
        if (date.matches("\\d{4}.*")) m.put("year", Integer.parseInt(date.substring(0, 4)));
        if (v.hasNonNull("publisher")) m.put("publisher", v.path("publisher").asText());
        if (v.path("pageCount").asInt() > 0) m.put("pages", v.path("pageCount").asInt());
        if (v.hasNonNull("language")) m.put("language", LANG.getOrDefault(v.path("language").asText(), "Khác"));
        if (v.hasNonNull("description")) m.put("description", v.path("description").asText());
        return m;
    }

    private JsonNode get(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "VLib/1.0 (thu vien do an; " + lib.getSettings().getEmail() + ")")
                    .header("Accept", "application/json").GET().build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() != 200) { LOG.info("Tra sách " + url.replaceAll("key=[^&]+", "key=***") + " -> HTTP " + res.statusCode()); return null; }
            return JSON.readTree(res.body());
        } catch (Exception e) {
            LOG.info("Tra sách thất bại: " + e.getMessage());
            return null;
        }
    }

    private static String join(JsonNode arr, int max) {
        List<String> names = new ArrayList<>();
        for (JsonNode n : arr) { if (names.size() >= max) break; String s = n.asText("").trim(); if (!s.isEmpty() && !names.contains(s)) names.add(s); }
        return String.join(", ", names);
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static Map<String, Object> msg(Map<String, Object> m, String status, String message) {
        m.put("status", status);
        m.put("message", message);
        return m;
    }
}
