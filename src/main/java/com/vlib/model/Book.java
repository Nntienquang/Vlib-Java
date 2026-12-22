package com.vlib.model;

/** Đầu sách. Mỗi đầu sách có nhiều bản sao (BookCopy). */
public class Book {
    private long id;
    private String isbn;
    private String title;
    private String author;        // tên các tác giả nối bằng ", " (đọc từ bảng book_authors + authors)
    private String category;      // slug chủ đề, ví dụ "cntt"
    private String categoryName;  // tên hiển thị
    private String publisher;     // tên nhà xuất bản (đọc từ bảng publishers)
    private Long publisherId;     // khóa ngoại books.publisher_id, có thể null
    private int year;
    private int pages;
    private String description;
    private String shelf;
    private int hue = 220;        // màu bìa tạo bằng CSS
    private int v = 1;            // kiểu họa tiết bìa 1..4
    private double rating;        // điểm trung bình từ bảng reviews (0 nếu chưa có đánh giá)
    private int ratingCount;      // số lượt đánh giá
    private int borrowCount;
    private int addedOffset;      // ngày thêm vào thư viện (so với hôm nay)
    private int price;
    private String language = "Tiếng Việt";  // ngôn ngữ (Sprint 5)
    private String coverUrl;      // tên file ảnh bìa đã tải lên (US-15), null thì dùng bìa tạo bằng CSS            // giá sách (đồng), dùng tính tiền đền khi làm mất

    // Giá trị tính toán, service cập nhật lại sau mỗi lần mượn/trả
    private int totalCopies = 1;
    private int availableCopies;
    private int popularityPct;

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }
    /** Mã vạch in trên bìa khi khác ISBN (nhiều sách Việt Nam in mã hàng hóa 893... thay vì 978...). */
    private String barcode;
    public String getBarcode() { return barcode; }
    public void setBarcode(String barcode) { this.barcode = barcode == null || barcode.isBlank() ? null : barcode.replaceAll("[\\s-]", ""); }
    /** Mã dùng để vẽ mã vạch hiển thị/in: mã vạch trên bìa nếu có (đó là mã in thật trên sách), không thì ISBN-13. */
    public String getScanCode() {
        return barcode != null ? barcode : com.vlib.service.LibraryService.isbnKey(isbn);
    }
    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getPublisher() { return publisher; }
    public void setPublisher(String publisher) { this.publisher = publisher; }
    public int getYear() { return year; }
    public void setYear(int year) { this.year = year; }
    public int getPages() { return pages; }
    public void setPages(int pages) { this.pages = pages; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getShelf() { return shelf; }
    public void setShelf(String shelf) { this.shelf = shelf; }
    public int getHue() { return hue; }
    public void setHue(int hue) { this.hue = hue; }
    public int getV() { return v; }
    public void setV(int v) { this.v = v; }
    public Long getPublisherId() { return publisherId; }
    public void setPublisherId(Long publisherId) { this.publisherId = publisherId; }
    public int getRatingCount() { return ratingCount; }
    public void setRatingCount(int ratingCount) { this.ratingCount = ratingCount; }
    /** Điểm làm tròn 1 chữ số, ví dụ 4.5 */
    public String getRatingText() { return String.format(java.util.Locale.US, "%.1f", rating); }
    public double getRating() { return rating; }
    public void setRating(double rating) { this.rating = rating; }
    public int getBorrowCount() { return borrowCount; }
    public void setBorrowCount(int borrowCount) { this.borrowCount = borrowCount; }
    public int getAddedOffset() { return addedOffset; }
    public void setAddedOffset(int addedOffset) { this.addedOffset = addedOffset; }
    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }
    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }
    public int getTotalCopies() { return totalCopies; }
    public void setTotalCopies(int totalCopies) { this.totalCopies = totalCopies; }
    public int getAvailableCopies() { return availableCopies; }
    public void setAvailableCopies(int availableCopies) { this.availableCopies = availableCopies; }
    public int getPopularityPct() { return popularityPct; }
    public void setPopularityPct(int popularityPct) { this.popularityPct = popularityPct; }
    public static final java.util.List<String> LANGUAGES = java.util.List.of("Tiếng Việt", "Tiếng Anh", "Tiếng Pháp", "Tiếng Nhật", "Tiếng Trung", "Khác");
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
}
