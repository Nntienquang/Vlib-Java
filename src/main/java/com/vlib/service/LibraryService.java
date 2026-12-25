package com.vlib.service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.vlib.dal.AuthorDAO;
import com.vlib.dal.BookCopyDAO;
import com.vlib.dal.BookDAO;
import com.vlib.dal.CategoryDAO;
import com.vlib.dal.EmailLogDAO;
import com.vlib.dal.FineDAO;
import com.vlib.dal.PasswordResetDAO;
import com.vlib.dal.PublisherDAO;
import com.vlib.dal.ReportDAO;
import com.vlib.dal.LoanDAO;
import com.vlib.dal.ReaderDAO;
import com.vlib.dal.ReservationDAO;
import com.vlib.dal.ReviewDAO;
import com.vlib.dal.SchemaDAO;
import com.vlib.dal.SettingsDAO;
import com.vlib.dal.StatsDAO;
import com.vlib.dal.UserDAO;
import com.vlib.model.Author;
import com.vlib.model.Book;
import com.vlib.model.BookCopy;
import com.vlib.model.EmailLog;
import com.vlib.model.FinePayment;
import com.vlib.model.Loan;
import com.vlib.model.PageResult;
import com.vlib.model.Publisher;
import com.vlib.model.Reader;
import com.vlib.model.Reservation;
import com.vlib.model.Review;
import com.vlib.model.SessionUser;
import com.vlib.model.Settings;
import com.vlib.model.UserAccount;
import com.vlib.service.mail.MailService;

/**
 * Tầng nghiệp vụ (Service) của VLib.
 *
 *   Controller (Spring MVC)  ->  LibraryService  ->  DAO (package dal, JDBC)  ->  MySQL
 *
 * - Mọi thao tác GHI (thêm sách, mượn, trả, gia hạn...) gọi DAO để lưu vào MySQL,
 *   sau đó nạp lại dữ liệu.
 * - Thao tác ĐỌC dùng bản dữ liệu đã nạp từ MySQL. Dữ liệu được nạp lại sau mỗi lần ghi
 *   và tối đa mỗi {@value #RELOAD_MS} ms (xem reloadIfStale), nên sửa trực tiếp trong
 *   MySQL Workbench cũng thấy ngay trên web.
 * - Quy tắc nghiệp vụ (được mượn không, phí trễ, gia hạn...) nằm ở lớp này.
 */
@Service
public class LibraryService {

    private static final long RELOAD_MS = 3000;
    /** Tiền đền mặc định khi sách chưa nhập giá. */
    public static final long DEFAULT_LOST_FEE = 100_000;

    @Autowired
    private MailService mail;

    private final Settings settings = new Settings();
    private volatile List<Map<String, String>> categories = List.of();
    private volatile List<Book> books = List.of();
    private volatile List<BookCopy> copies = List.of();
    private volatile List<Reader> readers = List.of();
    private volatile List<Loan> loans = List.of();
    private volatile List<Reservation> reservations = List.of();
    private volatile List<String> monthLabels = List.of();
    private volatile List<Integer> monthValues = List.of();
    private volatile List<Map<String, String>> activities = List.of();
    private volatile long loadedAt;
    private volatile boolean schemaChecked;

    /* =================== Nạp dữ liệu từ MySQL qua các DAO =================== */

    /** Nạp lại nếu dữ liệu đã cũ hơn RELOAD_MS (GlobalModelAdvice gọi trước mỗi request). */
    public void reloadIfStale() {
        if (System.currentTimeMillis() - loadedAt > RELOAD_MS) reload();
    }

    /** Đọc toàn bộ dữ liệu từ MySQL rồi tính các thông tin dẫn xuất (còn bao nhiêu cuốn, quá hạn...). */
    public synchronized void reload() {
        if (!schemaChecked) {
            try (SchemaDAO dao = new SchemaDAO()) { dao.upgrade(); }
            schemaChecked = true;
        }
        try (ReaderDAO rdao = new ReaderDAO()) {
            rdao.expireOldCards();
        }
        Settings s;
        try (SettingsDAO dao = new SettingsDAO()) { s = dao.get(); }
        copySettings(s, settings);

        List<Map<String, String>> cats;
        try (CategoryDAO dao = new CategoryDAO()) { cats = dao.getAll(); }
        List<Book> bs;
        try (BookDAO dao = new BookDAO()) { bs = dao.getAll(); }
        Map<Long, Book> bookMap = bs.stream().collect(Collectors.toMap(Book::getId, Function.identity()));
        List<BookCopy> cs;
        try (BookCopyDAO dao = new BookCopyDAO()) { cs = dao.getAll(bookMap); }
        Map<String, BookCopy> copyMap = cs.stream().collect(Collectors.toMap(BookCopy::getCode, Function.identity()));
        List<Reader> rs;
        try (ReaderDAO dao = new ReaderDAO()) { rs = dao.getAll(); }
        Map<Long, Reader> readerMap = rs.stream().collect(Collectors.toMap(Reader::getId, Function.identity()));
        List<Loan> ls;
        try (LoanDAO dao = new LoanDAO()) { ls = dao.getAll(readerMap, copyMap); }
        List<Reservation> res;
        try (ReservationDAO dao = new ReservationDAO()) { res = dao.getAll(readerMap, bookMap); }
        Map<String, Integer> monthly;
        try (StatsDAO dao = new StatsDAO()) { monthly = dao.monthlyLoans(); }

        categories = cats;
        books = bs;
        copies = cs;
        readers = rs;
        loans = ls;
        reservations = res;
        monthLabels = new ArrayList<>(monthly.keySet());
        monthValues = new ArrayList<>(monthly.values());
        refresh();
        activities = buildActivities();
        loadedAt = System.currentTimeMillis();
    }

    private static void copySettings(Settings from, Settings to) {
        to.setLoanDays(from.getLoanDays());
        to.setMaxBooks(from.getMaxBooks());
        to.setFinePerDay(from.getFinePerDay());
        to.setRenewTimes(from.getRenewTimes());
        to.setReserveHoldDays(from.getReserveHoldDays());
        to.setRemindBeforeDays(from.getRemindBeforeDays());
        to.setLibraryName(from.getLibraryName());
        to.setEmail(from.getEmail());
        to.setBankBin(from.getBankBin());
        to.setBankAccount(from.getBankAccount());
        to.setBankHolder(from.getBankHolder());
    }

    /** Tính lại tình trạng bản sao, số lượng còn, thống kê độc giả sau mỗi thay đổi. */
    private synchronized void refresh() {
        // Bản Mất / Hỏng / Thanh lý lấy luôn tình trạng vật lý làm trạng thái, không bao giờ "Có sẵn"
        for (BookCopy c : copies) {
            c.setStatus(c.isUsable() ? BookCopy.AVAILABLE : c.getCondition());
            c.setDueDate("");
            c.setHoldForReaderId(null);
        }
        for (Loan l : loans) {
            if (l.getReturnOn() == null) { l.getCopy().setStatus(BookCopy.BORROWED); l.getCopy().setDueDate(l.getDueDate()); }
        }
        // Bản sao đang giữ cho người đặt trước có trạng thái READY
        for (Reservation r : reservations) {
            if (Reservation.READY.equals(r.getStatus())) {
                copies.stream().filter(c -> c.getBookId() == r.getBook().getId() && BookCopy.AVAILABLE.equals(c.getStatus()))
                        .findFirst().ifPresent(c -> { c.setStatus(BookCopy.HOLD); c.setHoldForReaderId(r.getReader().getId()); });
            }
        }
        for (Book b : books) {
            List<BookCopy> cs = copiesOf(b.getId());
            b.setTotalCopies((int) cs.stream().filter(BookCopy::isCounted).count());
            b.setAvailableCopies((int) cs.stream().filter(c -> BookCopy.AVAILABLE.equals(c.getStatus())).count());
        }
        int maxBorrow = books.stream().mapToInt(Book::getBorrowCount).max().orElse(1);
        for (Book b : books) b.setPopularityPct(b.getBorrowCount() * 100 / Math.max(1, maxBorrow));
        for (Reader r : readers) {
            List<Loan> act = activeLoansOf(r.getId());
            r.setActiveLoans(act.size());
            r.setOverdueLoans((int) act.stream().filter(l -> Loan.OVERDUE.equals(l.getStatus())).count());
            r.setDueSoon((int) act.stream().filter(l -> Loan.OVERDUE.equals(l.getStatus()) || l.getDaysLeft() <= 3).count());
            r.setFineDue(act.stream().mapToLong(Loan::getFine).sum());
        }
        Map<Long, Long> debt = new LinkedHashMap<>();
        Map<Long, Integer> total = new LinkedHashMap<>();
        for (Loan l : loans) {
            debt.merge(l.getReader().getId(), l.getFineOwed(), Long::sum);
            total.merge(l.getReader().getId(), 1, Integer::sum);
        }
        for (Reader r : readers) {
            r.setDebt(debt.getOrDefault(r.getId(), 0L));
            r.setTotalLoans(total.getOrDefault(r.getId(), 0));
        }
        // Vị trí trong hàng chờ đặt trước theo từng đầu sách
        Map<Long, Integer> pos = new LinkedHashMap<>();
        for (Reservation r : reservations) r.setPosition(pos.merge(r.getBook().getId(), 1, Integer::sum));
    }

    /** Hoạt động gần đây: 6 sự kiện mượn / trả / đặt trước mới nhất. */
    private List<Map<String, String>> buildActivities() {
        record Event(LocalDate day, long order, Map<String, String> data) { }
        List<Event> events = new ArrayList<>();
        for (Loan l : loans) {
            events.add(new Event(l.getBorrowOn(), l.getId() * 2, act("borrow", "book-up",
                    "<b>" + Fmt.html(l.getReader().getName()) + "</b> mượn " + Fmt.html(l.getBook().getTitle()), ago(l.getBorrowOn()))));
            if (l.getReturnOn() != null) {
                int late = l.getOverdueDays();
                events.add(new Event(l.getReturnOn(), l.getId() * 2 + 1, act(late > 0 ? "late" : "return", "book-down",
                        "<b>" + Fmt.html(l.getReader().getName()) + "</b> trả " + Fmt.html(l.getBook().getTitle()) + (late > 0 ? ", trễ " + late + " ngày" : ""),
                        ago(l.getReturnOn()))));
            }
        }
        LocalDate today = LocalDate.now();
        for (Reservation r : reservations) {
            LocalDate d = LocalDate.parse(r.getCreatedDate(), java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            events.add(new Event(d, r.getId(), act("reserve", "bookmark-plus",
                    "<b>" + Fmt.html(r.getReader().getName()) + "</b> đặt trước " + Fmt.html(r.getBook().getTitle()), ago(d))));
        }
        return events.stream()
                .filter(e -> !e.day().isAfter(today))
                .sorted(Comparator.comparing(Event::day).thenComparingLong(Event::order).reversed())
                .limit(6).map(Event::data).toList();
    }

    private static String ago(LocalDate d) {
        long days = ChronoUnit.DAYS.between(d, LocalDate.now());
        return days <= 0 ? "Hôm nay" : days == 1 ? "Hôm qua" : days + " ngày trước";
    }

    private Map<String, String> act(String type, String icon, String text, String time) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("type", type); m.put("icon", icon); m.put("text", text); m.put("time", time);
        return m;
    }

    public static String copyCode(long bookId, int index) {
        return String.format("BK%04d%02d", bookId, index);
    }

    /* =================== Danh mục =================== */

    public Settings getSettings() { return settings; }
    public List<Map<String, String>> getCategories() { return categories; }

    public String categoryName(String slug) {
        return categories.stream().filter(c -> c.get("slug").equals(slug)).map(c -> c.get("name")).findFirst().orElse(slug);
    }

    public List<Map<String, Object>> categoryCounts() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, String> c : categories) {
            Map<String, Object> m = new LinkedHashMap<>(c);
            m.put("count", books.stream().filter(b -> b.getCategory().equals(c.get("slug"))).count());
            out.add(m);
        }
        return out;
    }

    /** Thống kê theo chủ đề cho dashboard: số đầu sách và % bản sao đang được mượn. */
    public List<Map<String, Object>> categoryStats() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, String> c : categories) {
            List<BookCopy> cs = copies.stream().filter(x -> x.getBook().getCategory().equals(c.get("slug"))).toList();
            long borrowed = cs.stream().filter(x -> !BookCopy.AVAILABLE.equals(x.getStatus())).count();
            Map<String, Object> m = new LinkedHashMap<>(c);
            m.put("count", books.stream().filter(b -> b.getCategory().equals(c.get("slug"))).count());
            m.put("loanPct", cs.isEmpty() ? 0 : borrowed * 100 / cs.size());
            out.add(m);
        }
        return out;
    }

    /* =================== Sách =================== */

    public List<Book> getBooks() { return books; }

    public Book book(long id) {
        return books.stream().filter(b -> b.getId() == id).findFirst().orElse(null);
    }

    public List<Book> search(String q, String cat, String sort, boolean availableOnly) {
        String key = normalize(q);
        Comparator<Book> order = switch (sort == null ? "" : sort) {
            case "new" -> Comparator.comparingInt(Book::getAddedOffset).reversed();
            case "popular" -> Comparator.comparingInt(Book::getBorrowCount).reversed();
            case "title" -> Comparator.comparing(Book::getTitle);
            default -> Comparator.comparingLong(Book::getId);
        };
        return books.stream()
                .filter(b -> cat == null || cat.isBlank() || b.getCategory().equals(cat))
                .filter(b -> !availableOnly || b.getAvailableCopies() > 0)
                .filter(b -> key.isEmpty() || normalize(b.getTitle() + " " + b.getAuthor() + " " + b.getIsbn()).contains(key))
                .sorted(order)
                .collect(Collectors.toList());
    }

    public List<Book> newBooks(int n) { return search(null, null, "new", false).stream().limit(n).toList(); }
    public List<Book> popularBooks(int n) { return search(null, null, "popular", false).stream().limit(n).toList(); }

    public List<Book> related(Book book, int n) {
        return books.stream().filter(b -> b.getCategory().equals(book.getCategory()) && b.getId() != book.getId())
                .sorted(Comparator.comparingInt(Book::getBorrowCount).reversed()).limit(n).toList();
    }

    /** Thêm mới (id = null) hoặc cập nhật đầu sách; thêm bản sao nếu copyCount tăng. */
    public synchronized Book saveBook(Book form, Long id, int copyCount) {
        // Sprint 4: ô "Nhà xuất bản" là tên -> tìm id trong bảng publishers, chưa có thì thêm mới
        String publisher = form.getPublisher() == null ? "" : form.getPublisher().trim();
        if (publisher.isEmpty()) form.setPublisherId(null);
        else try (PublisherDAO dao = new PublisherDAO()) { form.setPublisherId(dao.findOrCreate(publisher)); }
        // Ô "Tác giả" có thể nhiều tên cách nhau dấu phẩy -> id từng tác giả (chưa có thì thêm mới)
        List<Long> authorIds = new ArrayList<>();
        try (AuthorDAO dao = new AuthorDAO()) {
            for (String name : AuthorDAO.splitNames(form.getAuthor())) authorIds.add(dao.findOrCreate(name));
        }
        long bookId;
        try (BookDAO dao = new BookDAO()) {
            if (id == null) {
                bookId = dao.insert(form);
            } else {
                if (dao.getById(id) == null) return null;
                form.setId(id);
                dao.update(form);
                bookId = id;
            }
            dao.setAuthors(bookId, authorIds);
        }
        try (BookCopyDAO dao = new BookCopyDAO()) {
            if (id != null) dao.updateShelf(bookId, form.getShelf());
            // Chỉ thêm bản sao khi số bản còn dùng được ít hơn số người dùng nhập.
            // Mã mới nối tiếp số lớn nhất đã dùng, kể cả bản đã thanh lý (mã không bao giờ bị dùng lại).
            int have = (int) copiesOf(bookId).stream().filter(BookCopy::isCounted).count();
            int next = dao.maxIndex(bookId);
            for (int i = have; i < copyCount; i++) dao.insert(copyCode(bookId, ++next), bookId, form.getShelf());
        }
        reload();
        return book(bookId);
    }

    /**
     * Xóa đầu sách. Không xóa khi có bản đang được mượn, và cũng không xóa sách đã từng được mượn
     * (xóa sẽ kéo theo mất lịch sử mượn và phí). Sách cũ không dùng nữa thì thanh lý từng bản sao.
     */
    public synchronized void deleteBook(long id) {
        Book b = book(id);
        if (b == null) throw new IllegalStateException("Không tìm thấy đầu sách.");
        if (loans.stream().anyMatch(l -> l.getReturnOn() == null && l.getBook().getId() == id))
            throw new IllegalStateException("Không xóa được: vẫn còn bản sao của “" + b.getTitle() + "” đang được mượn.");
        try (BookDAO dao = new BookDAO()) {
            int n = dao.countLoans(id);
            if (n > 0) throw new IllegalStateException("Không xóa được: “" + b.getTitle() + "” đã có " + n
                    + " lượt mượn, xóa sẽ mất lịch sử. Hãy thanh lý các bản sao ở trang Bản sao.");
            dao.delete(id);
        }
        CoverStorage.delete(b.getCoverUrl());
        reload();
    }

    /**
     * Ảnh bìa (US-15): lưu ảnh mới (thay ảnh cũ) hoặc bỏ ảnh. Trả về false nếu không ghi được file.
     * Ảnh cũ chỉ bị xóa sau khi CSDL đã trỏ sang ảnh mới.
     */
    public synchronized boolean saveCover(long bookId, org.springframework.web.multipart.MultipartFile file, boolean remove) {
        Book b = book(bookId);
        String old = b == null ? null : b.getCoverUrl();
        String name = null;
        if (file != null && !file.isEmpty()) {
            try { name = CoverStorage.save(bookId, file); }
            catch (java.io.IOException e) { return false; }
        } else if (!remove) {
            return true;
        }
        try (BookDAO dao = new BookDAO()) { dao.setCover(bookId, name); }
        if (old != null && !old.equals(name)) CoverStorage.delete(old);
        reload();
        return true;
    }

    /* =================== Tác giả, nhà xuất bản (Sprint 4) =================== */

    public PageResult<Author> pageAuthors(String q, int page, int size) {
        try (AuthorDAO dao = new AuthorDAO()) { return dao.search(q, page, size); }
    }
    public List<String> authorNames() {
        try (AuthorDAO dao = new AuthorDAO()) { return dao.allNames(); }
    }
    public Author author(long id) {
        try (AuthorDAO dao = new AuthorDAO()) { return dao.getById(id); }
    }
    public boolean authorNameExists(String name, Long excludeId) {
        try (AuthorDAO dao = new AuthorDAO()) { return dao.nameExists(name, excludeId); }
    }
    public synchronized long addAuthor(Author a) {
        try (AuthorDAO dao = new AuthorDAO()) { return dao.insert(a); }
    }
    /** Sửa tên tác giả: mọi đầu sách của tác giả hiện tên mới ngay, vì sách chỉ lưu id tác giả. */
    public synchronized void updateAuthor(Author a) {
        try (AuthorDAO dao = new AuthorDAO()) { dao.update(a); }
        reload();
    }
    public synchronized void deleteAuthor(long id) {
        Author a = author(id);
        if (a == null) throw new IllegalStateException("Không tìm thấy tác giả.");
        try (AuthorDAO dao = new AuthorDAO()) {
            if (dao.deleteIfNoBooks(id) == 0)
                throw new IllegalStateException("Không xóa được: “" + a.getName() + "” còn " + a.getBookCount() + " đầu sách.");
        }
    }

    public PageResult<Publisher> pagePublishers(String q, int page, int size) {
        try (PublisherDAO dao = new PublisherDAO()) { return dao.search(q, page, size); }
    }
    public List<String> publisherNames() {
        try (PublisherDAO dao = new PublisherDAO()) { return dao.allNames(); }
    }
    public Publisher publisher(long id) {
        try (PublisherDAO dao = new PublisherDAO()) { return dao.getById(id); }
    }
    public boolean publisherNameExists(String name, Long excludeId) {
        try (PublisherDAO dao = new PublisherDAO()) { return dao.nameExists(name, excludeId); }
    }
    public synchronized long addPublisher(Publisher p) {
        try (PublisherDAO dao = new PublisherDAO()) { return dao.insert(p); }
    }
    public synchronized void updatePublisher(Publisher p) {
        try (PublisherDAO dao = new PublisherDAO()) { dao.update(p); }
        reload();
    }
    public synchronized void deletePublisher(long id) {
        Publisher p = publisher(id);
        if (p == null) throw new IllegalStateException("Không tìm thấy nhà xuất bản.");
        try (PublisherDAO dao = new PublisherDAO()) {
            if (dao.deleteIfNoBooks(id) == 0)
                throw new IllegalStateException("Không xóa được: “" + p.getName() + "” còn " + p.getBookCount() + " đầu sách.");
        }
    }

    /* =================== Đánh giá sách (Sprint 4) =================== */

    public List<Review> reviewsOf(long bookId) {
        try (ReviewDAO dao = new ReviewDAO()) { return dao.ofBook(bookId, false); }
    }
    public Review myReview(long bookId, long readerId) {
        try (ReviewDAO dao = new ReviewDAO()) { return dao.find(bookId, readerId); }
    }
    public boolean canReview(long readerId, long bookId) {
        try (ReviewDAO dao = new ReviewDAO()) { return dao.hasBorrowed(readerId, bookId); }
    }

    /** Độc giả viết hoặc sửa đánh giá. Trả về lỗi để hiện cho người dùng, null nếu thành công. */
    public synchronized String saveReview(long bookId, long readerId, Integer stars, String comment) {
        if (book(bookId) == null) return "Không tìm thấy sách.";
        if (stars == null || stars < 1 || stars > 5) return "Hãy chọn từ 1 đến 5 sao.";
        String c = comment == null ? "" : comment.trim();
        if (c.length() > 1000) return "Nhận xét tối đa 1000 ký tự.";
        try (ReviewDAO dao = new ReviewDAO()) {
            if (!dao.hasBorrowed(readerId, bookId)) return "Bạn cần mượn cuốn sách này trước khi đánh giá.";
            dao.save(bookId, readerId, stars, c.isEmpty() ? null : c);
        }
        reload();
        return null;
    }

    public synchronized boolean deleteMyReview(long bookId, long readerId) {
        int n;
        try (ReviewDAO dao = new ReviewDAO()) { n = dao.deleteOwn(bookId, readerId); }
        reload();
        return n > 0;
    }

    public PageResult<Review> pageReviews(String q, Integer stars, String status, int page, int size) {
        try (ReviewDAO dao = new ReviewDAO()) { return dao.search(q, stars, status, page, size); }
    }
    public Review review(long id) {
        try (ReviewDAO dao = new ReviewDAO()) { return dao.getById(id); }
    }
    /** Thủ thư ẩn nhận xét không phù hợp (điểm sao của đánh giá bị ẩn không tính vào trung bình). */
    public synchronized void setReviewHidden(long id, boolean hidden) {
        try (ReviewDAO dao = new ReviewDAO()) { dao.setHidden(id, hidden); }
        reload();
    }
    public synchronized void deleteReview(long id) {
        try (ReviewDAO dao = new ReviewDAO()) { dao.delete(id); }
        reload();
    }

    /* =================== Bản sao =================== */

    public List<BookCopy> getCopies() { return copies; }
    public List<BookCopy> copiesOf(long bookId) { return copies.stream().filter(c -> c.getBookId() == bookId).toList(); }

    public BookCopy copy(String code) {
        return copies.stream().filter(c -> c.getCode().equalsIgnoreCase(code)).findFirst().orElse(null);
    }

    /**
     * Chuẩn hóa ISBN để so khớp mã vạch in trên sách: bỏ dấu gạch, khoảng trắng; ISBN-10 đổi sang ISBN-13 (978...).
     * Mã vạch EAN-13 trên bìa sách chính là ISBN-13. Trả về null nếu không giống ISBN.
     */
    public static String isbnKey(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("[\\s-]", "").toUpperCase();
        if (s.matches("97[89]\\d{10}")) return s;
        if (s.matches("\\d{9}[\\dX]")) {
            String core = "978" + s.substring(0, 9);
            int sum = 0;
            for (int i = 0; i < 12; i++) sum += (core.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
            return core + ((10 - sum % 10) % 10);
        }
        return null;
    }

    /** Mã có phải mã vạch in trên bìa sách không: ISBN (978/979, ISBN-10) hoặc EAN-8/UPC-A/EAN-13 khác (893...). */
    public static boolean looksLikeBookBarcode(String raw) {
        if (raw == null) return false;
        String s = raw.replaceAll("[\\s-]", "").toUpperCase();
        return isbnKey(s) != null || s.matches("\\d{8}|\\d{12,14}");
    }

    /**
     * Các bản sao khớp mã vạch quét được: so với ISBN (đã chuẩn hóa) và với mã vạch trên bìa.
     * Có thể thuộc nhiều đầu sách nếu dữ liệu nhập trùng mã; nơi gọi phải xử lý trường hợp đó.
     */
    public List<BookCopy> copiesByBarcode(String raw) {
        if (!looksLikeBookBarcode(raw)) return List.of();
        String digits = raw.replaceAll("[\\s-]", "").toUpperCase();
        String key = isbnKey(digits);
        return copies.stream().filter(c -> {
            Book b = c.getBook();
            return (key != null && key.equals(isbnKey(b.getIsbn()))) || digits.equals(b.getBarcode());
        }).toList();
    }

    /** Giữ tên cũ cho chỗ gọi theo ISBN. */
    public List<BookCopy> copiesByIsbn(String raw) { return copiesByBarcode(raw); }

    public List<BookCopy> filterCopies(Long bookId, String status) {
        return filterCopies(bookId, status, "");
    }

    /** q: tìm theo mã bản sao hoặc tên sách, không phân biệt hoa thường và dấu. */
    public List<BookCopy> filterCopies(Long bookId, String status, String q) {
        String k = q == null ? "" : normalize(q.trim());
        return copies.stream()
                .filter(c -> bookId == null || c.getBookId() == bookId)
                .filter(c -> status == null || status.isBlank() || c.getStatus().equals(status))
                .filter(c -> k.isEmpty() || normalize(c.getCode()).contains(k) || normalize(c.getBook().getTitle()).contains(k))
                .toList();
    }

    /* =================== Độc giả =================== */

    public List<Reader> getReaders() { return readers; }
    public Reader reader(long id) { return readers.stream().filter(r -> r.getId() == id).findFirst().orElse(null); }

    public Reader readerByCode(String code) {
        return readers.stream().filter(r -> r.getCode().equalsIgnoreCase(code)).findFirst().orElse(null);
    }

    public List<Reader> filterReaders(String q, String status) {
        String key = normalize(q);
        return readers.stream()
                .filter(r -> status == null || status.isBlank() || r.getStatus().equals(status))
                .filter(r -> key.isEmpty() || normalize(r.getName() + " " + r.getCode() + " " + r.getEmail()).contains(key))
                .toList();
    }

    public Map<String, Long> readerCounts() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("all", (long) readers.size());
        m.put("active", readers.stream().filter(r -> "ACTIVE".equals(r.getStatus())).count());
        m.put("expired", readers.stream().filter(r -> "EXPIRED".equals(r.getStatus())).count());
        m.put("locked", readers.stream().filter(r -> "LOCKED".equals(r.getStatus())).count());
        return m;
    }

    /** Cấp thẻ mới và tạo tài khoản đăng nhập (tên đăng nhập = email, mật khẩu mặc định 123456). */
    public synchronized Reader addReader(Reader form) {
        return addReader(form, "123456");
    }

    /** Đăng ký / cấp thẻ với mật khẩu cho trước. Email trùng thì báo lỗi, không tạo gì. */
    public synchronized Reader addReader(Reader form, String password) {
        if (emailExists(form.getEmail(), null))
            throw new IllegalStateException("Email " + form.getEmail() + " đã được dùng cho một thẻ khác.");
        checkStudentCode(form.getStudentCode(), null);
        long id;
        try (ReaderDAO dao = new ReaderDAO()) { id = dao.insert(form); }
        try (UserDAO dao = new UserDAO()) { dao.insertReaderAccount(form.getEmail().trim(), password, form.getName(), id); }
        reload();
        return reader(id);
    }

    public synchronized Reader toggleLock(long id) {
        Reader r = reader(id);
        if (r == null) return null;
        try (ReaderDAO dao = new ReaderDAO()) { dao.updateStatus(id, "LOCKED".equals(r.getStatus()) ? "ACTIVE" : "LOCKED"); }
        reload();
        return reader(id);
    }

    /* =================== Phiếu mượn =================== */

    public List<Loan> getLoans() { return loans; }

    public List<Loan> activeLoansOf(long readerId) {
        return loans.stream().filter(l -> l.getReader().getId() == readerId && l.getReturnOn() == null)
                .sorted(Comparator.comparing(Loan::getDueOn)).toList();
    }

    public List<Loan> historyOf(long readerId) {
        return loans.stream().filter(l -> l.getReader().getId() == readerId && l.getReturnOn() != null)
                .sorted(Comparator.comparing(Loan::getReturnOn).reversed()).toList();
    }

    public List<Loan> filterLoans(String status, String q) {
        String key = normalize(q);
        return loans.stream()
                .filter(l -> status == null || status.isBlank() || l.getStatus().equals(status))
                .filter(l -> key.isEmpty() || normalize(l.getReader().getName() + " " + l.getReader().getCode() + " " + l.getCopyCode() + " " + l.getBook().getTitle()).contains(key))
                .sorted(Comparator.comparing(Loan::getBorrowOn).reversed())
                .toList();
    }

    public List<Loan> overdueLoans() {
        return loans.stream().filter(l -> Loan.OVERDUE.equals(l.getStatus()))
                .sorted(Comparator.comparingInt(Loan::getOverdueDays).reversed()).toList();
    }

    public Map<String, Long> loanCounts() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("all", (long) loans.size());
        m.put("borrowing", loans.stream().filter(l -> Loan.BORROWING.equals(l.getStatus())).count());
        m.put("overdue", loans.stream().filter(l -> Loan.OVERDUE.equals(l.getStatus())).count());
        m.put("returned", loans.stream().filter(l -> Loan.RETURNED.equals(l.getStatus())).count());
        return m;
    }

    public Loan activeLoanOfCopy(String code) {
        return loans.stream().filter(l -> l.getReturnOn() == null && l.getCopyCode().equalsIgnoreCase(code)).findFirst().orElse(null);
    }

    public LocalDate dueDateFromToday() { return LocalDate.now().plusDays(settings.getLoanDays()); }

    /**
     * Tạo phiếu mượn cho nhiều bản sao.
     * Bước 1: kiểm tra quy tắc nghiệp vụ (thẻ còn hạn, không nợ sách, chưa vượt số cuốn).
     * Bước 2: LoanDAO.checkout lưu trong một transaction, khóa dòng bản sao bằng
     *         SELECT ... FOR UPDATE để hai thủ thư không cho mượn trùng một cuốn.
     */
    public synchronized String checkout(String readerCode, List<String> codes) {
        return checkout(readerCode, codes, null);
    }

    /** actor: tên đăng nhập thủ thư cho mượn, lưu vào phiếu để tra cứu ai đã xử lý. */
    public synchronized String checkout(String readerCode, List<String> codes, String actor) {
        reload();
        Reader r = readerByCode(readerCode);
        String err = canBorrow(r);
        if (err != null) throw new IllegalStateException(err);
        if (r.getActiveLoans() + codes.size() > settings.getMaxBooks())
            throw new IllegalStateException(r.getName() + " chỉ được mượn thêm " + (settings.getMaxBooks() - r.getActiveLoans()) + " cuốn.");
        for (String code : codes) {
            String ce = canLend(copy(code), r);
            if (ce != null) throw new IllegalStateException(code + ": " + ce);
        }
        try (LoanDAO dao = new LoanDAO()) {
            dao.checkout(r.getId(), codes, settings.getLoanDays(), settings.getFinePerDay(), actor);
        }
        reload();
        return "Đã cho " + r.getName() + " mượn " + codes.size() + " cuốn, hạn trả " + Fmt.date(dueDateFromToday()) + ".";
    }

    /** Nhận trả; phí trễ tính theo ngày hôm nay trước khi lưu. */
    public synchronized Map<String, Object> returnCopies(List<String> codes) {
        return returnCopies(codes, null);
    }

    public synchronized Map<String, Object> returnCopies(List<String> codes, String actor) {
        reload();
        LocalDate today = LocalDate.now();
        long fine = 0;
        for (String code : codes) {
            Loan l = activeLoanOfCopy(code);
            if (l == null) continue;
            long late = Math.max(0, ChronoUnit.DAYS.between(l.getDueOn(), today));
            fine += late * l.getFinePerDay();
        }
        int n;
        List<Long> promoted;
        try (LoanDAO dao = new LoanDAO()) { n = dao.returnCopies(codes, actor); promoted = new ArrayList<>(dao.getPromoted()); }
        reload();
        if (!promoted.isEmpty()) notifyReady(promoted);   // US-40: báo người đặt trước
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("count", n);
        m.put("fine", fine);
        return m;
    }

    /** Độc giả tự gia hạn phiếu của mình. */
    public synchronized boolean renew(long loanId, long readerId) {
        reload();
        Loan l = loans.stream().filter(x -> x.getId() == loanId && x.getReader().getId() == readerId).findFirst().orElse(null);
        if (l == null || renewError(l) != null) return false;
        try (LoanDAO dao = new LoanDAO()) { dao.renew(loanId, settings.getLoanDays()); }
        reload();
        return true;
    }

    /** Thủ thư gia hạn hộ (US-29): cùng quy tắc với độc giả tự gia hạn. Trả về thông báo kết quả. */
    public synchronized String renewByStaff(long loanId) {
        reload();
        Loan l = loans.stream().filter(x -> x.getId() == loanId).findFirst().orElse(null);
        if (l == null) throw new IllegalStateException("Không tìm thấy phiếu mượn #" + loanId + ".");
        String err = renewError(l);
        if (err != null) throw new IllegalStateException(err);
        try (LoanDAO dao = new LoanDAO()) { dao.renew(loanId, settings.getLoanDays()); }
        reload();
        Loan after = loans.stream().filter(x -> x.getId() == loanId).findFirst().orElse(l);
        return "Đã gia hạn phiếu #" + loanId + " (" + l.getBook().getTitle() + ") đến " + after.getDueDate() + ".";
    }

    /** null nếu phiếu gia hạn được, ngược lại là lý do (quy tắc BR gia hạn). */
    public String renewError(Loan l) {
        if (l.getReturnOn() != null) return "Phiếu đã trả, không gia hạn được.";
        if ("LOCKED".equals(l.getReader().getStatus())) return "Thẻ của " + l.getReader().getName() + " đang bị khóa, không gia hạn được.";
        if ("EXPIRED".equals(l.getReader().getStatus())) return "Thẻ của " + l.getReader().getName() + " đã hết hạn, cần gia hạn thẻ trước.";
        if (Loan.OVERDUE.equals(l.getStatus())) return "Sách đã quá hạn, phải trả trước, không gia hạn được.";
        if (l.getRenewed() >= settings.getRenewTimes()) return "Phiếu đã gia hạn " + l.getRenewed() + " lần, tối đa " + settings.getRenewTimes() + " lần.";
        if (reservations.stream().anyMatch(r -> r.getBook().getId() == l.getBook().getId()))
            return "Đang có độc giả đặt trước “" + l.getBook().getTitle() + "”, không gia hạn được.";
        return null;
    }

    public synchronized void returnLoan(long loanId) {
        returnLoan(loanId, null);
    }

    public synchronized void returnLoan(long loanId, String actor) {
        loans.stream().filter(l -> l.getId() == loanId).findFirst()
                .ifPresent(l -> returnCopies(List.of(l.getCopyCode()), actor));
    }

    /** null nếu độc giả được phép mượn, ngược lại trả về lý do. */
    public String canBorrow(Reader r) {
        if (r == null) return "Không tìm thấy thẻ độc giả.";
        if ("LOCKED".equals(r.getStatus())) return "Thẻ của " + r.getName() + " đang bị khóa.";
        if ("EXPIRED".equals(r.getStatus())) return "Thẻ của " + r.getName() + " đã hết hạn ngày " + r.getExpiryDate() + ".";
        if (r.getOverdueLoans() > 0) return r.getName() + " đang có " + r.getOverdueLoans() + " cuốn quá hạn, cần trả trước khi mượn tiếp.";
        if (r.getDebt() > 0) return r.getName() + " còn nợ phí " + r.getDebtText() + ", cần nộp trước khi mượn tiếp.";
        if (r.getActiveLoans() >= settings.getMaxBooks()) return r.getName() + " đã mượn đủ " + settings.getMaxBooks() + " cuốn.";
        return null;
    }

    /** null nếu bản sao cho mượn được với độc giả này. */
    public String canLend(BookCopy c, Reader r) {
        if (c == null) return "Mã sách không tồn tại.";
        if (!c.isUsable()) return "Bản sao đang ở tình trạng " + c.getConditionLabel().toLowerCase() + ", không cho mượn.";
        if (BookCopy.BORROWED.equals(c.getStatus())) {
            Loan l = activeLoanOfCopy(c.getCode());
            return "Cuốn này đang được " + (l != null ? l.getReader().getName() : "người khác") + " mượn, hạn " + c.getDueDate() + ".";
        }
        if (BookCopy.HOLD.equals(c.getStatus()) && !Objects.equals(c.getHoldForReaderId(), r.getId()))
            return "Cuốn này đang được giữ cho người đặt trước.";
        return null;
    }

    /* =================== Đặt trước =================== */

    public List<Reservation> getReservations() { return reservations; }

    public List<Reservation> reservationsOf(long readerId) {
        return reservations.stream().filter(r -> r.getReader().getId() == readerId).toList();
    }

    public Reservation reservationFor(long readerId, long bookId) {
        return reservations.stream().filter(r -> r.getReader().getId() == readerId && r.getBook().getId() == bookId).findFirst().orElse(null);
    }

    public synchronized Reservation reserve(long bookId, long readerId) {
        Reservation exist = reservationFor(readerId, bookId);
        if (exist != null) return exist;
        Book b = book(bookId);
        if (b == null) throw new IllegalStateException("Không tìm thấy sách.");
        if (activeLoansOf(readerId).stream().anyMatch(l -> l.getBook().getId() == bookId))
            throw new IllegalStateException("Bạn đang mượn cuốn này rồi.");
        Reader rd = reader(readerId);
        if (rd == null || !"ACTIVE".equals(rd.getStatus()))
            throw new IllegalStateException("Thẻ của bạn đang bị khóa hoặc đã hết hạn, chưa đặt trước được. Hãy liên hệ thư viện.");
        long active = reservationsOf(readerId).size();
        if (active >= settings.getMaxBooks())
            throw new IllegalStateException("Bạn đã có " + active + " yêu cầu mượn / đặt trước, tối đa " + settings.getMaxBooks()
                    + ". Hãy hủy bớt hoặc nhận sách trước khi đặt thêm.");
        if (b.getAvailableCopies() > 0) {
            // Còn sách trên kệ: đăng ký mượn = giữ ngay 1 cuốn, độc giả đến quầy nhận trong số ngày giữ.
            // Áp đúng điều kiện mượn ở quầy (quá hạn, nợ phí, đủ số cuốn) để không giữ sách cho người không mượn được.
            String err = canBorrow(rd);
            if (err != null) throw new IllegalStateException(err.replace(rd.getName(), "Bạn"));
            long held = reservationsOf(readerId).stream().filter(x -> Reservation.READY.equals(x.getStatus())).count();
            if (rd.getActiveLoans() + held >= settings.getMaxBooks())
                throw new IllegalStateException("Bạn đang mượn " + rd.getActiveLoans() + " cuốn và có " + held + " cuốn đang giữ chờ nhận, tối đa "
                        + settings.getMaxBooks() + ". Hãy nhận hoặc hủy bớt sách đang giữ.");
            long id;
            try (ReservationDAO dao = new ReservationDAO()) { id = dao.insertReady(readerId, bookId); }
            reload();
            notifyReady(List.of(id));
            return reservationFor(readerId, bookId);
        }
        try (ReservationDAO dao = new ReservationDAO()) { dao.insert(readerId, bookId); }
        reload();
        return reservationFor(readerId, bookId);
    }

    /* =================== Cài đặt =================== */

    /** Lưu cài đặt hiện tại (đã được SettingsController gán) vào MySQL. */
    public synchronized void saveSettings() {
        try (SettingsDAO dao = new SettingsDAO()) { dao.update(settings); }
        reload();
    }

    /* =================== Thống kê =================== */

    public Map<String, Object> stats() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalBooks", books.size());
        m.put("totalCopies", copies.size());
        m.put("availableCopies", copies.stream().filter(c -> BookCopy.AVAILABLE.equals(c.getStatus())).count());
        m.put("activeLoans", loans.stream().filter(l -> l.getReturnOn() == null).count());
        m.put("overdue", overdueLoans().size());
        m.put("fineText", Fmt.money(overdueLoans().stream().mapToLong(Loan::getFine).sum()));
        m.put("readers", readers.stream().filter(r -> "ACTIVE".equals(r.getStatus())).count());
        m.put("reservations", reservations.size());
        LocalDate today = LocalDate.now();
        m.put("todayBorrow", loans.stream().filter(l -> l.getBorrowOn().equals(today)).count());
        m.put("todayReturn", loans.stream().filter(l -> today.equals(l.getReturnOn())).count());
        // So cùng kỳ: ngày 1 → hôm nay của tháng này so với cùng khoảng ngày tháng trước
        int[] same;
        try (StatsDAO dao = new StatsDAO()) { same = dao.samePeriodLoans(); }
        m.put("loansThisMonth", same[0]);
        m.put("loansSamePeriodLastMonth", same[1]);
        m.put("monthDelta", same[1] == 0 ? null : Math.round((same[0] - same[1]) * 100.0 / same[1]));
        return m;
    }

    public List<Book> topBooks(int n) { return popularBooks(n); }
    public List<Map<String, String>> recentActivities() { return activities.stream().limit(6).toList(); }

    public String monthlyLabelsJson() {
        return monthLabels.stream().map(s -> "\"" + s + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    public String monthlyValuesJson() {
        return monthValues.stream().map(String::valueOf).collect(Collectors.joining(",", "[", "]"));
    }

    /* =================== Danh sách phân trang (truy vấn SQL trực tiếp) =================== */

    public PageResult<Book> pageBooks(String q, String cat, String sort, boolean availableOnly, int page, int size) {
        try (BookDAO dao = new BookDAO()) { return dao.search(q, cat, sort, availableOnly, page, size); }
    }

    public PageResult<Reader> pageReaders(String q, String status, int page, int size) {
        try (ReaderDAO dao = new ReaderDAO()) { return dao.search(q, status, page, size); }
    }

    public PageResult<Loan> pageLoans(String status, String q, LocalDate from, LocalDate to, int page, int size) {
        try (LoanDAO dao = new LoanDAO()) { return dao.search(status, q, from, to, page, size); }
    }

    public boolean barcodeExists(String code, Long excludeBookId) {
        try (BookDAO dao = new BookDAO()) { return dao.barcodeExists(code, excludeBookId); }
    }

    public boolean isbnExists(String isbn, Long excludeBookId) {
        try (BookDAO dao = new BookDAO()) { return dao.isbnExists(isbn, excludeBookId); }
    }

    public boolean emailExists(String email, Long excludeReaderId) {
        try (ReaderDAO dao = new ReaderDAO()) { return dao.emailExists(email, excludeReaderId); }
    }

    /* =================== Chủ đề =================== */

    public List<Map<String, Object>> categoriesWithCount() {
        try (CategoryDAO dao = new CategoryDAO()) { return dao.getAllWithCount(); }
    }

    public boolean categoryExists(String slug) {
        try (CategoryDAO dao = new CategoryDAO()) { return dao.exists(slug); }
    }

    public boolean categoryNameExists(String name, String excludeSlug) {
        try (CategoryDAO dao = new CategoryDAO()) { return dao.nameExists(name, excludeSlug); }
    }

    public synchronized void addCategory(String slug, String name, String description) {
        try (CategoryDAO dao = new CategoryDAO()) { dao.insert(slug, name, description); }
        reload();
    }

    public synchronized void renameCategory(String slug, String name, String description) {
        try (CategoryDAO dao = new CategoryDAO()) { dao.update(slug, name, description); }
        reload();
    }

    /** Không xóa chủ đề còn sách (quy tắc BR-18). */
    public synchronized void deleteCategory(String slug) {
        try (CategoryDAO dao = new CategoryDAO()) {
            int n = dao.countBooks(slug);
            if (n > 0) throw new IllegalStateException("Không xóa được: chủ đề này còn " + n + " đầu sách. Hãy chuyển sách sang chủ đề khác trước.");
            dao.delete(slug);
        }
        reload();
    }

    /** "Kỹ năng sống" -> "ky-nang-song" */
    public static String slugify(String name) {
        return normalize(name).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    /* =================== Người dùng (chỉ ADMIN) =================== */

    public PageResult<UserAccount> pageUsers(String q, String role, int page, int size) {
        try (UserDAO dao = new UserDAO()) { return dao.search(q, role, page, size); }
    }

    public Map<String, Integer> userCounts() {
        Map<String, Integer> m = new LinkedHashMap<>();
        try (UserDAO dao = new UserDAO()) {
            m.put("all", dao.countByRole(""));
            m.put("admin", dao.countByRole(SessionUser.ADMIN));
            m.put("librarian", dao.countByRole(SessionUser.LIBRARIAN));
            m.put("reader", dao.countByRole(SessionUser.READER));
        }
        return m;
    }

    public boolean usernameExists(String username) {
        try (UserDAO dao = new UserDAO()) { return dao.usernameExists(username); }
    }

    /** Tạo tài khoản thủ thư / quản trị viên, trả về mật khẩu tạm để báo cho người được cấp. */
    public synchronized String createStaff(UserAccount form) {
        if (!SessionUser.ADMIN.equals(form.getRole()) && !SessionUser.LIBRARIAN.equals(form.getRole()))
            throw new IllegalStateException("Chỉ tạo được tài khoản Thủ thư hoặc Quản trị viên ở đây. Độc giả được tạo khi cấp thẻ.");
        String temp = randomPassword();
        form.setUsername(form.getUsername().trim());
        form.setFullName(form.getFullName().trim().replaceAll("\\s+", " "));
        try (UserDAO dao = new UserDAO()) {
            if (dao.emailUsed(form.getEmail().trim(), null))
                throw new IllegalStateException("Email " + form.getEmail().trim() + " đã được dùng cho tài khoản hoặc thẻ khác.");
            dao.insertStaff(form, temp);
        }
        return temp;
    }

    public String passwordStamp(String username) {
        try (UserDAO dao = new UserDAO()) { return dao.passwordStamp(username); }
    }

    public UserAccount userByUsername(String username) {
        try (UserDAO dao = new UserDAO()) { return dao.getByUsername(username); }
    }

    /** Đổi vai trò giữa Thủ thư và Quản trị viên (tài khoản độc giả gắn với thẻ nên không đổi). */
    public synchronized UserAccount changeRole(String actorUsername, long id, String role) {
        try (UserDAO dao = new UserDAO()) {
            UserAccount u = dao.getById(id);
            if (u == null) throw new IllegalStateException("Không tìm thấy tài khoản.");
            if (u.getUsername().equals(actorUsername)) throw new IllegalStateException("Bạn không thể tự đổi vai trò của chính mình.");
            if (SessionUser.READER.equals(u.getRole()) || SessionUser.READER.equals(role))
                throw new IllegalStateException("Tài khoản độc giả gắn với thẻ thư viện, không đổi vai trò được.");
            if (SessionUser.ADMIN.equals(u.getRole()) && !SessionUser.ADMIN.equals(role) && "ACTIVE".equals(u.getStatus()) && dao.countActiveAdmins() <= 1)
                throw new IllegalStateException("Hệ thống phải còn ít nhất một quản trị viên.");
            dao.updateRole(id, role);
            return dao.getById(id);
        }
    }

    /** Khóa / mở khóa tài khoản (quy tắc BR-20). */
    public synchronized UserAccount toggleUserLock(String actorUsername, long id) {
        try (UserDAO dao = new UserDAO()) {
            UserAccount u = dao.getById(id);
            if (u == null) throw new IllegalStateException("Không tìm thấy tài khoản.");
            if (u.getUsername().equals(actorUsername)) throw new IllegalStateException("Bạn không thể tự khóa tài khoản của mình.");
            boolean lock = !u.isLocked();
            if (lock && SessionUser.ADMIN.equals(u.getRole()) && dao.countActiveAdmins() <= 1)
                throw new IllegalStateException("Hệ thống phải còn ít nhất một quản trị viên hoạt động.");
            dao.updateStatus(id, lock ? "LOCKED" : "ACTIVE");
            return dao.getById(id);
        }
    }

    /**
     * Sửa thông tin nhân viên. keepPosition = true khi nhân viên tự sửa hồ sơ của mình (không tự đổi chức vụ).
     * Thông tin độc giả sửa ở trang Độc giả để khớp với thẻ.
     */
    public synchronized UserAccount updateStaff(long id, UserAccount form, boolean keepPosition) {
        try (UserDAO dao = new UserDAO()) {
            UserAccount u = dao.getById(id);
            if (u == null) throw new IllegalStateException("Không tìm thấy tài khoản.");
            if (SessionUser.READER.equals(u.getRole()))
                throw new IllegalStateException("Thông tin độc giả sửa ở trang Độc giả để khớp với thẻ thư viện.");
            if (dao.emailUsed(form.getEmail().trim(), id))
                throw new IllegalStateException("Email " + form.getEmail().trim() + " đã được dùng cho tài khoản hoặc thẻ khác.");
            form.setId(id);
            form.setFullName(form.getFullName().trim().replaceAll("\\s+", " "));
            if (keepPosition) form.setPosition(u.getPosition());
            dao.updateStaff(form);
            return dao.getById(id);
        }
    }

    /**
     * Xóa tài khoản thủ thư / quản trị viên. Không tự xóa mình, không xóa quản trị viên hoạt động cuối cùng.
     * Tài khoản độc giả xóa cùng thẻ ở trang Độc giả. Nhật ký thao tác lưu tên đăng nhập nên vẫn giữ nguyên.
     */
    public synchronized UserAccount deleteStaff(String actorUsername, long id) {
        try (UserDAO dao = new UserDAO()) {
            UserAccount u = dao.getById(id);
            if (u == null) throw new IllegalStateException("Không tìm thấy tài khoản.");
            if (u.getUsername().equals(actorUsername)) throw new IllegalStateException("Bạn không thể tự xóa tài khoản của mình.");
            if (SessionUser.READER.equals(u.getRole()))
                throw new IllegalStateException("Tài khoản độc giả gắn với thẻ thư viện. Hãy xóa thẻ ở trang Độc giả.");
            if (SessionUser.ADMIN.equals(u.getRole()) && "ACTIVE".equals(u.getStatus()) && dao.countActiveAdmins() <= 1)
                throw new IllegalStateException("Hệ thống phải còn ít nhất một quản trị viên hoạt động.");
            dao.delete(id);
            return u;
        }
    }

    /** Đặt lại mật khẩu, trả về mật khẩu tạm mới. */
    public synchronized String resetUserPassword(long id) {
        String temp = randomPassword();
        try (UserDAO dao = new UserDAO()) {
            if (dao.getById(id) == null) throw new IllegalStateException("Không tìm thấy tài khoản.");
            dao.resetPassword(id, temp);
        }
        return temp;
    }

    public UserAccount user(long id) {
        try (UserDAO dao = new UserDAO()) { return dao.getById(id); }
    }

    /** Người dùng tự đổi mật khẩu; false nếu mật khẩu cũ sai. */
    public boolean changePassword(String username, String oldPassword, String newPassword) {
        try (UserDAO dao = new UserDAO()) { return dao.changePassword(username, oldPassword, newPassword); }
    }

    private static String randomPassword() {
        String chars = "abcdefghjkmnpqrstuvwxyz23456789";
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 8; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    /* =================== Đăng nhập =================== */

    /**
     * Kiểm tra tài khoản trong bảng users (mật khẩu băm SHA-256).
     * Tài khoản demo: admin/admin123, thuthu/123456, docgia/123456;
     * độc giả đăng nhập được bằng mã thẻ hoặc email, mật khẩu 123456.
     */
    public SessionUser authenticate(String username, String password) {
        if (username == null || password == null || username.isBlank()) return null;
        try (UserDAO dao = new UserDAO()) {
            return dao.login(username.trim(), password);
        }
    }

    /* =================== Tiện ích =================== */

    /** Bỏ dấu tiếng Việt, chữ thường: "Lập Trình" -> "lap trinh" để tìm kiếm không dấu. */
    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s.toLowerCase().trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.replace('đ', 'd');
    }

    /* =================== Sprint 2: bản sao (US-14) =================== */

    /** Đổi tình trạng vật lý của bản sao: GOOD (khôi phục) | DAMAGED | LOST | RETIRED. */
    public synchronized String setCopyCondition(String code, String condition) {
        reload();
        BookCopy c = copy(code);
        if (c == null) throw new IllegalStateException("Không tìm thấy bản sao " + code + ".");
        if (!List.of(BookCopy.GOOD, BookCopy.DAMAGED, BookCopy.LOST, BookCopy.RETIRED).contains(condition))
            throw new IllegalStateException("Tình trạng không hợp lệ.");
        if (BookCopy.BORROWED.equals(c.getStatus()))
            throw new IllegalStateException("Bản " + code + " đang được mượn. Nếu độc giả làm mất, hãy bấm Báo mất ở phiếu mượn.");
        try (BookCopyDAO dao = new BookCopyDAO()) { dao.updateCondition(c.getCode(), condition); }
        reload();
        BookCopy after = copy(code);
        return "Bản " + c.getCode() + ": " + after.getConditionLabel().toLowerCase() + ".";
    }

    /** Xóa bản sao nhập nhầm; bản đã từng được mượn thì chỉ được thanh lý. */
    public synchronized void deleteCopy(String code) {
        BookCopy c = copy(code);
        if (c == null) throw new IllegalStateException("Không tìm thấy bản sao " + code + ".");
        int n;
        try (BookCopyDAO dao = new BookCopyDAO()) { n = dao.deleteIfUnused(c.getCode()); }
        if (n == 0) throw new IllegalStateException("Bản " + c.getCode() + " đã có lịch sử mượn, không xóa được. Hãy chọn Thanh lý.");
        reload();
    }

    /* =================== Sprint 2: độc giả (US-18..21) =================== */

    public synchronized Reader updateReader(long id, Reader form) {
        Reader cur = reader(id);
        if (cur == null) throw new IllegalStateException("Không tìm thấy độc giả.");
        if (emailExists(form.getEmail().trim(), id))
            throw new IllegalStateException("Email " + form.getEmail().trim() + " đã được dùng cho một thẻ khác.");
        checkStudentCode(form.getStudentCode(), id);
        form.setId(id);
        form.setName(form.getName().trim());
        form.setEmail(form.getEmail().trim());
        try (ReaderDAO dao = new ReaderDAO()) { dao.update(form); }
        try (UserDAO dao = new UserDAO()) { dao.syncReaderAccount(id, form.getName(), cur.getEmail(), form.getEmail()); }
        reload();
        return reader(id);
    }

    /** Độc giả tự sửa thông tin liên hệ; các trường in trên thẻ giữ nguyên. */
    public synchronized Reader updateOwnProfile(long id, String phone, String gender, String birthDate, String address) {
        Reader cur = reader(id);
        if (cur == null) throw new IllegalStateException("Không tìm thấy thẻ độc giả.");
        Reader f = new Reader();
        f.setId(id);
        f.setName(cur.getName()); f.setEmail(cur.getEmail()); f.setType(cur.getType());
        f.setFaculty(cur.getFaculty()); f.setClassName(cur.getClassName()); f.setStudentCode(cur.getStudentCode());
        f.setPhone(phone == null ? "" : phone.trim());
        f.setGender(gender); f.setBirthDate(birthDate); f.setAddress(address == null ? "" : address.trim());
        try (ReaderDAO dao = new ReaderDAO()) { dao.update(f); }
        reload();
        return reader(id);
    }

    public boolean studentCodeExists(String code, Long excludeReaderId) {
        if (code == null || code.isBlank()) return false;
        try (ReaderDAO dao = new ReaderDAO()) { return dao.studentCodeExists(code.trim(), excludeReaderId); }
    }

    private void checkStudentCode(String code, Long excludeId) {
        if (code == null || code.isBlank()) return;
        try (ReaderDAO dao = new ReaderDAO()) {
            if (dao.studentCodeExists(code.trim(), excludeId))
                throw new IllegalStateException("Mã " + code.trim() + " đã được dùng cho một thẻ khác.");
        }
    }

    public synchronized Reader renewCard(long id) {
        if (reader(id) == null) throw new IllegalStateException("Không tìm thấy độc giả.");
        try (ReaderDAO dao = new ReaderDAO()) { dao.renewCard(id); }
        reload();
        return reader(id);
    }

    /** Chỉ xóa thẻ chưa từng mượn sách; thẻ đã có lịch sử thì khóa thay vì xóa. */
    public synchronized String deleteReader(long id) {
        Reader r = reader(id);
        if (r == null) throw new IllegalStateException("Không tìm thấy độc giả.");
        if (r.getActiveLoans() > 0) throw new IllegalStateException(r.getName() + " đang mượn " + r.getActiveLoans() + " cuốn, không xóa được.");
        if (r.getDebt() > 0) throw new IllegalStateException(r.getName() + " còn nợ phí " + r.getDebtText() + ", không xóa được.");
        int n;
        try (ReaderDAO dao = new ReaderDAO()) { n = dao.deleteIfNoLoans(id); }
        if (n == 0) throw new IllegalStateException(r.getName() + " đã có lịch sử mượn, không xóa được để giữ lịch sử. Hãy khóa thẻ.");
        reload();
        return r.getName();
    }

    public List<Loan> loansOf(long readerId) {
        return loans.stream().filter(l -> l.getReader().getId() == readerId)
                .sorted(Comparator.comparing(Loan::getBorrowOn).reversed().thenComparing(Loan::getId, Comparator.reverseOrder())).toList();
    }

    /* =================== Sprint 2: phí (US-33, US-34) =================== */

    public List<FinePayment> paymentsOf(long readerId) {
        try (FineDAO dao = new FineDAO()) { return dao.byReader(readerId); }
    }

    public Loan loan(long id) {
        return loans.stream().filter(l -> l.getId() == id).findFirst().orElse(null);
    }

    /** Ghi nhận thu phí cho một phiếu đã đóng. amount null = thu đủ số còn nợ. */
    public synchronized String collectFine(long loanId, Long amount, String staff) {
        reload();
        Loan l = loan(loanId);
        if (l == null) throw new IllegalStateException("Không tìm thấy phiếu mượn #" + loanId + ".");
        if (l.getReturnOn() == null) throw new IllegalStateException("Phiếu #" + loanId + " chưa trả sách. Hãy nhận trả trước rồi thu phí.");
        long owed = l.getFineOwed();
        if (owed <= 0) throw new IllegalStateException("Phiếu #" + loanId + " không còn nợ phí.");
        long amt = amount == null ? owed : amount;
        if (amt <= 0) throw new IllegalStateException("Số tiền thu phải lớn hơn 0.");
        if (amt > owed) throw new IllegalStateException("Số tiền thu (" + Fmt.money(amt) + ") lớn hơn số còn nợ (" + Fmt.money(owed) + ").");
        try (FineDAO dao = new FineDAO()) {
            dao.insert(l.getReader().getId(), loanId, amt, staff, l.isLost() ? "Đền sách mất" : "Phí trễ hạn");
        }
        reload();
        return "Đã thu " + Fmt.money(amt) + " của " + l.getReader().getName() + " cho phiếu #" + loanId
                + (amt < owed ? ", còn nợ " + Fmt.money(owed - amt) + "." : ".");
    }

    /** Báo mất sách: đóng phiếu, tính tiền đền = giá sách (chưa có giá thì mức mặc định). */
    public synchronized String markLost(long loanId) {
        return markLost(loanId, null);
    }

    public synchronized String markLost(long loanId, String actor) {
        reload();
        Loan l = loan(loanId);
        if (l == null || l.getReturnOn() != null) throw new IllegalStateException("Chỉ báo mất được phiếu đang mượn.");
        long fee = l.getBook().getPrice() > 0 ? l.getBook().getPrice() : DEFAULT_LOST_FEE;
        try (LoanDAO dao = new LoanDAO()) {
            if (!dao.markLost(loanId, fee, actor)) throw new IllegalStateException("Phiếu #" + loanId + " vừa được xử lý ở nơi khác.");
        }
        reload();
        Loan after = loan(loanId);
        return "Đã ghi nhận mất " + l.getCopyCode() + ". " + l.getReader().getName() + " cần nộp "
                + Fmt.money(after == null ? fee : after.getFineOwed()) + " (tiền đền " + Fmt.money(fee) + " + phí trễ nếu có).";
    }

    /* =================== Sprint 2: đặt trước (US-31, US-32) =================== */

    /** Trang Đặt trước (thủ thư) và lịch sử đặt trước của một độc giả. */
    public com.vlib.model.PageResult<Reservation> pageReservations(String status, String q, Long readerId, int page, int size) {
        Map<Long, Reader> rm = new HashMap<>(); readers.forEach(r -> rm.put(r.getId(), r));
        Map<Long, Book> bm = new HashMap<>(); books.forEach(b -> bm.put(b.getId(), b));
        com.vlib.model.PageResult<Reservation> pg;
        try (ReservationDAO dao = new ReservationDAO()) { pg = dao.search(status, q, readerId, page, size, rm, bm); }
        // Vị trí trong hàng chờ lấy từ danh sách đang hiệu lực
        for (Reservation x : pg.getItems()) {
            Reservation live = reservation(x.getId());
            if (live != null) x.setPosition(live.getPosition());
        }
        return pg;
    }

    public Map<String, Long> reservationCounts() {
        try (ReservationDAO dao = new ReservationDAO()) { return dao.countByStatus(); }
    }

    public Reservation reservation(long id) {
        return reservations.stream().filter(r -> r.getId() == id).findFirst().orElse(null);
    }

    /**
     * Hủy đặt trước. readerId khác null nghĩa là độc giả tự hủy (chỉ được hủy của mình).
     * Nếu yêu cầu đang giữ sách (READY) thì chuyển sách giữ cho người kế tiếp trong hàng chờ.
     */
    public synchronized String cancelReservation(long id, Long readerId) {
        return cancelReservation(id, readerId, null);
    }

    /** actor: tên đăng nhập người hủy, lưu vào lịch sử đặt trước. */
    public synchronized String cancelReservation(long id, Long readerId, String actor) {
        reload();
        Reservation r = reservation(id);
        if (r == null || (readerId != null && r.getReader().getId() != readerId))
            throw new IllegalStateException("Không tìm thấy yêu cầu đặt trước.");
        Long promoted = null;
        try (ReservationDAO dao = new ReservationDAO()) {
            dao.close(id, Reservation.CANCELLED, actor);
            if (Reservation.READY.equals(r.getStatus())) promoted = dao.promoteNext(r.getBook().getId());
        }
        reload();
        if (promoted != null) notifyReady(List.of(promoted));
        return "Đã hủy đặt trước “" + r.getBook().getTitle() + "” của " + r.getReader().getName() + "."
                + (promoted != null ? " Sách được chuyển cho người kế tiếp trong hàng chờ." : "");
    }

    /** Hủy các yêu cầu đã giữ sách quá N ngày (Cài đặt) và chuyển cho người kế tiếp. Trả về số yêu cầu đã hủy. */
    public synchronized int expireHolds() {
        List<Long> promoted = new ArrayList<>();
        int n = 0;
        try (ReservationDAO dao = new ReservationDAO()) {
            for (long[] x : dao.expiredHolds(settings.getReserveHoldDays())) {
                dao.close(x[0], Reservation.EXPIRED, null);
                n++;
                Long p = dao.promoteNext(x[1]);
                if (p != null) promoted.add(p);
            }
        }
        if (n > 0) reload();
        if (!promoted.isEmpty()) notifyReady(promoted);
        return n;
    }

    /* =================== Sprint 3: email nhắc hạn (US-38..41) =================== */

    public MailService getMail() { return mail; }

    /** Email "sách đặt trước đã sẵn sàng" cho các yêu cầu vừa chuyển sang READY. */
    public void notifyReady(List<Long> reservationIds) {
        for (Long id : reservationIds) {
            Reservation r = reservation(id);
            if (r == null) continue;
            String html = emailLayout("Sách của bạn đã sẵn sàng",
                    "<p>Chào " + Fmt.html(r.getReader().getName()) + ",</p>"
                  + "<p>Cuốn <b>" + Fmt.html(r.getBook().getTitle()) + "</b> đã được thư viện giữ riêng cho bạn (kệ "
                  + Fmt.html(r.getBook().getShelf()) + "). Hãy đến nhận <b>trước hết ngày " + r.holdUntil(settings.getReserveHoldDays())
                  + "</b>; quá hạn này yêu cầu sẽ tự hủy để chuyển sách cho người khác.</p>"
                  + "<p>Mang thẻ độc giả (mã " + r.getReader().getCode() + ") đến quầy để nhận sách.</p>");
            mail.send(r.getReader().getEmail(), "[VLib] Sách đã sẵn sàng để nhận: " + r.getBook().getTitle(), html, "READY", r.getReader().getId(), null);
        }
    }

    /** Nhắc các phiếu còn đúng N ngày đến hạn (N = Cài đặt). Mỗi phiếu chỉ được nhắc 1 lần mỗi ngày. */
    public synchronized int sendDueSoonReminders() {
        reload();
        LocalDate target = LocalDate.now().plusDays(settings.getRemindBeforeDays());
        List<Loan> due = loans.stream().filter(l -> l.getReturnOn() == null && l.getDueOn().equals(target)).toList();
        return sendReminders(due, "DUE_SOON");
    }

    /** Nhắc mọi phiếu quá hạn (mỗi phiếu tối đa 1 email mỗi ngày). */
    public synchronized int sendOverdueReminders() {
        reload();
        return sendReminders(overdueLoans(), "OVERDUE");
    }

    /** Thủ thư bấm nhắc một phiếu. */
    public synchronized String remindLoan(long loanId) {
        reload();
        Loan l = loan(loanId);
        if (l == null || l.getReturnOn() != null) throw new IllegalStateException("Chỉ nhắc được phiếu đang mượn.");
        int n = sendReminders(List.of(l), Loan.OVERDUE.equals(l.getStatus()) ? "OVERDUE" : "DUE_SOON");
        if (n == 0) throw new IllegalStateException("Phiếu #" + loanId + " đã được nhắc hôm nay, mai mới nhắc lại được.");
        return "Đã gửi email nhắc tới " + l.getReader().getEmail() + ".";
    }

    /** Gom các phiếu theo độc giả: mỗi độc giả nhận một email liệt kê các cuốn cần trả. Trả về số email. */
    private int sendReminders(List<Loan> list, String kind) {
        java.util.Set<Long> done;
        try (EmailLogDAO dao = new EmailLogDAO()) { done = dao.loansRemindedToday(); }
        Map<Reader, List<Loan>> byReader = new LinkedHashMap<>();
        for (Loan l : list) {
            if (done.contains(l.getId())) continue;
            byReader.computeIfAbsent(l.getReader(), k -> new ArrayList<>()).add(l);
        }
        int sent = 0;
        for (Map.Entry<Reader, List<Loan>> e : byReader.entrySet()) {
            Reader r = e.getKey();
            boolean overdue = "OVERDUE".equals(kind);
            StringBuilder rows = new StringBuilder();
            for (Loan l : e.getValue()) {
                rows.append("<tr><td style=\"padding:6px 10px;border-bottom:1px solid #eee\">").append(Fmt.html(l.getBook().getTitle()))
                    .append("</td><td style=\"padding:6px 10px;border-bottom:1px solid #eee\">").append(l.getCopyCode())
                    .append("</td><td style=\"padding:6px 10px;border-bottom:1px solid #eee\">").append(l.getDueDate())
                    .append(overdue ? "</td><td style=\"padding:6px 10px;border-bottom:1px solid #eee;color:#b42318\">" + l.getOverdueDays()
                            + " ngày, " + l.getFineText() : "").append("</td></tr>");
            }
            String intro = overdue
                    ? "<p>Các sách dưới đây đã <b>quá hạn trả</b>. Phí trễ hạn là " + Fmt.money(settings.getFinePerDay()) + " mỗi ngày mỗi cuốn, hãy trả sớm nhất có thể.</p>"
                    : "<p>Các sách dưới đây sẽ <b>đến hạn trả sau " + settings.getRemindBeforeDays() + " ngày</b>. Bạn có thể gia hạn ở trang Sách của tôi nếu chưa ai đặt trước.</p>";
            String html = emailLayout(overdue ? "Sách đã quá hạn trả" : "Sách sắp đến hạn trả",
                    "<p>Chào " + Fmt.html(r.getName()) + " (" + r.getCode() + "),</p>" + intro
                  + "<table style=\"border-collapse:collapse;width:100%;font-size:14px\"><tr style=\"background:#f3f5fb;text-align:left\">"
                  + "<th style=\"padding:6px 10px\">Sách</th><th style=\"padding:6px 10px\">Mã bản</th><th style=\"padding:6px 10px\">Hạn trả</th>"
                  + (overdue ? "<th style=\"padding:6px 10px\">Trễ / phí</th>" : "") + "</tr>" + rows + "</table>");
            String subject = (overdue ? "[VLib] Nhắc trả sách quá hạn (" : "[VLib] Sách sắp đến hạn trả (") + e.getValue().size() + " cuốn)";
            String ids = e.getValue().stream().map(l -> String.valueOf(l.getId())).collect(Collectors.joining(","));
            EmailLog log = mail.send(r.getEmail(), subject, html, kind, r.getId(), ids);
            if (!"FAILED".equals(log.getStatus())) sent++;
        }
        return sent;
    }

    private String emailLayout(String title, String body) {
        return "<div style=\"font-family:Arial,Helvetica,sans-serif;max-width:600px;margin:auto;color:#1c2333\">"
             + "<div style=\"background:#2f4cf5;color:#fff;padding:16px 20px;border-radius:10px 10px 0 0;font-size:18px;font-weight:bold\">"
             + Fmt.html(settings.getLibraryName()) + "</div>"
             + "<div style=\"border:1px solid #e3e7f2;border-top:0;padding:20px;border-radius:0 0 10px 10px\">"
             + "<h2 style=\"margin:0 0 12px;font-size:18px\">" + Fmt.html(title) + "</h2>" + body
             + "<p style=\"color:#6b7280;font-size:12px;margin-top:24px\">Email tự động từ hệ thống VLib. Liên hệ: "
             + Fmt.html(settings.getEmail()) + "</p></div></div>";
    }

    public com.vlib.model.PageResult<EmailLog> pageEmails(String kind, int page, int size) {
        return pageEmails(kind, page, size, true);
    }

    public com.vlib.model.PageResult<EmailLog> pageEmails(String kind, int page, int size, boolean includeReset) {
        try (EmailLogDAO dao = new EmailLogDAO()) { return dao.search(kind, page, size, includeReset); }
    }

    public EmailLog email(long id) {
        try (EmailLogDAO dao = new EmailLogDAO()) { return dao.getById(id); }
    }

    /* =================== Sprint 3: quên mật khẩu (US-05) =================== */

    public static final int RESET_MINUTES = 30;

    /**
     * Gửi link đặt lại mật khẩu nếu email có tài khoản. Luôn im lặng khi email không tồn tại
     * để người lạ không dò được email nào đã đăng ký.
     */
    public void requestPasswordReset(String email, String baseUrl) {
        if (email == null || email.isBlank()) return;
        Long userId;
        try (UserDAO dao = new UserDAO()) { userId = dao.findIdByEmail(email.trim()); }
        if (userId == null) return;
        byte[] raw = new byte[32];
        new java.security.SecureRandom().nextBytes(raw);
        String token = java.util.HexFormat.of().formatHex(raw);
        try (PasswordResetDAO dao = new PasswordResetDAO()) { dao.insert(UserDAO.sha256(token), userId, RESET_MINUTES); }
        String link = baseUrl + "/reset-password?token=" + token;
        String html = emailLayout("Đặt lại mật khẩu",
                "<p>Có người (có thể là bạn) vừa yêu cầu đặt lại mật khẩu cho tài khoản VLib gắn với email này.</p>"
              + "<p><a href=\"" + link + "\" style=\"display:inline-block;background:#2f4cf5;color:#fff;padding:10px 18px;border-radius:8px;text-decoration:none\">Đặt mật khẩu mới</a></p>"
              + "<p>Link dùng được một lần và hết hạn sau " + RESET_MINUTES + " phút. Nếu bạn không yêu cầu, hãy bỏ qua email này.</p>");
        mail.send(email.trim(), "[VLib] Đặt lại mật khẩu", html, "RESET", null, null);
    }

    public boolean resetTokenValid(String token) {
        if (token == null || token.isBlank()) return false;
        try (PasswordResetDAO dao = new PasswordResetDAO()) { return dao.validUser(UserDAO.sha256(token)) != null; }
    }

    /** Đặt mật khẩu mới bằng mã trong email; false nếu mã sai, hết hạn hoặc đã dùng. */
    public synchronized boolean resetPassword(String token, String newPassword) {
        String hash = UserDAO.sha256(token == null ? "" : token);
        Long userId;
        try (PasswordResetDAO dao = new PasswordResetDAO()) {
            userId = dao.validUser(hash);
            if (userId == null || !dao.markUsed(hash)) return false;
        }
        try (UserDAO dao = new UserDAO()) { dao.resetPassword(userId, newPassword); }
        return true;
    }

    /* =================== Sprint 3: báo cáo (US-47) =================== */

    public Map<String, Object> report(LocalDate from, LocalDate to) {
        Map<String, Object> m = new LinkedHashMap<>();
        try (ReportDAO dao = new ReportDAO()) {
            m.put("summary", dao.summary(from, to));
            m.put("topBooks", dao.topBooks(from, to, 10));
            m.put("lateReaders", dao.lateReaders(from, to, 10));
            m.put("byCategory", dao.byCategory(from, to));
            m.put("byDay", dao.byDay(from, to));
        }
        return m;
    }

    /* =================== Sprint 4: gợi ý sách (US-49) =================== */

    /** Sách cùng chủ đề với những gì độc giả đã mượn, phổ biến nhất, chưa từng mượn, đang còn trên kệ. */
    public List<Book> recommend(long readerId, int n) {
        List<Loan> mine = loans.stream().filter(l -> l.getReader().getId() == readerId).toList();
        java.util.Set<Long> read = mine.stream().map(l -> l.getBook().getId()).collect(Collectors.toSet());
        Map<String, Long> catScore = mine.stream().collect(Collectors.groupingBy(l -> l.getBook().getCategory(), Collectors.counting()));
        return books.stream()
                .filter(b -> !read.contains(b.getId()) && b.getAvailableCopies() > 0)
                .sorted(Comparator.<Book>comparingLong(b -> catScore.getOrDefault(b.getCategory(), 0L)).reversed()
                        .thenComparing(Comparator.comparingInt(Book::getBorrowCount).reversed()))
                .limit(n).toList();
    }
}
