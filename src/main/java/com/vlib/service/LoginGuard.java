package com.vlib.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Chống dò mật khẩu (US-06): sai 5 lần liên tiếp thì tạm khóa đăng nhập tài khoản đó 5 phút.
 * Lưu trong bộ nhớ (Map), khởi động lại Tomcat là xóa hết, đủ cho phạm vi đồ án.
 */
@Component
public class LoginGuard {

    public static final int MAX_FAILS = 5;
    public static final Duration LOCK_TIME = Duration.ofMinutes(5);

    private record Entry(int fails, Instant lockedUntil) { }

    private final Map<String, Entry> map = new ConcurrentHashMap<>();

    /** Số giây còn bị khóa, 0 nếu được phép thử. */
    public long secondsLocked(String login) {
        Entry e = map.get(key(login));
        if (e == null || e.lockedUntil() == null) return 0;
        long s = Duration.between(Instant.now(), e.lockedUntil()).getSeconds();
        if (s <= 0) { map.remove(key(login)); return 0; }
        return s;
    }

    /** Ghi nhận một lần sai; trả về số lần còn được thử trước khi bị khóa. */
    public int fail(String login) {
        Entry e = map.merge(key(login), new Entry(1, null),
                (old, one) -> new Entry(old.fails() + 1, old.fails() + 1 >= MAX_FAILS ? Instant.now().plus(LOCK_TIME) : null));
        return Math.max(0, MAX_FAILS - e.fails());
    }

    public void success(String login) { map.remove(key(login)); }

    private static String key(String login) { return login == null ? "" : login.trim().toLowerCase(); }
}
