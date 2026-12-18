package com.vlib.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Kết quả một trang dữ liệu (dùng cho phân trang bằng SQL LIMIT/OFFSET).
 * JSP hiển thị bằng common/pagination.jspf với biến "pg".
 */
public class PageResult<T> {
    public static final int[] SIZES = {10, 20, 50};

    private final List<T> items;
    private final int page;     // trang hiện tại, bắt đầu từ 1
    private final int size;     // số dòng mỗi trang
    private final long total;   // tổng số dòng khớp bộ lọc

    public PageResult(List<T> items, int page, int size, long total) {
        this.items = items;
        this.page = page;
        this.size = size;
        this.total = total;
    }

    /** Chuẩn hóa số trang/số dòng người dùng gửi lên (tránh số âm hoặc quá lớn). */
    public static int safePage(Integer page) { return page == null || page < 1 ? 1 : page; }
    public static int safeSize(Integer size, int def) { return size == null || size < 1 ? def : Math.min(size, 100); }
    public static int offset(int page, int size) { return (page - 1) * size; }

    /** Cắt một danh sách đã có trong bộ nhớ thành một trang (trang vượt quá thì lùi về trang cuối). */
    public static <T> PageResult<T> slice(List<T> all, int page, int size) {
        int pages = Math.max(1, (all.size() + size - 1) / size);
        int p = Math.min(Math.max(1, page), pages);
        int from = (p - 1) * size;
        return new PageResult<>(new java.util.ArrayList<>(all.subList(from, Math.min(all.size(), from + size))), p, size, all.size());
    }

    public List<T> getItems() { return items; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotal() { return total; }
    public int getTotalPages() { return (int) Math.max(1, (total + size - 1) / size); }
    public long getFrom() { return total == 0 ? 0 : (long) (page - 1) * size + 1; }
    public long getTo() { return Math.min(total, (long) page * size); }
    public boolean isHasPrev() { return page > 1; }
    public boolean isHasNext() { return page < getTotalPages(); }
    public int getPrev() { return Math.max(1, page - 1); }
    public int getNext() { return Math.min(getTotalPages(), page + 1); }

    /** Các số trang để hiển thị, 0 là dấu "…". Ví dụ: 1 … 4 5 [6] 7 8 … 20 */
    public List<Integer> getPages() {
        int last = getTotalPages();
        List<Integer> list = new ArrayList<>();
        for (int p = 1; p <= last; p++) {
            if (p == 1 || p == last || Math.abs(p - page) <= 2) list.add(p);
            else if (!list.isEmpty() && list.get(list.size() - 1) != 0) list.add(0);
        }
        return list;
    }

    public int[] getSizes() { return SIZES; }
}
