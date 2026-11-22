package com.jwp.app.feature.security.lock

/** Rời app ngắn hơn khoảng này (ví dụ chuyển sang app khác rồi quay lại ngay) thì không khoá lại. */
const val LOCK_GRACE_MS = 15_000L

/** Sai PIN từng này lần liên tiếp thì tạm khoá ô nhập. */
const val MAX_ATTEMPTS = 5

/** Thời gian tạm khoá ô nhập sau khi sai quá số lần. */
const val LOCKOUT_MS = 30_000L

/** Quy tắc khoá / mở khoá, thuần để test được. */
object LockPolicy {
    /**
     * Có cần khoá lại khi người dùng quay về app không.
     * `backgroundedAt == null` (chưa rời app lần nào, vd mở nguội) thì không tính ở đây.
     */
    fun shouldRelock(enabled: Boolean, backgroundedAt: Long?, now: Long, graceMs: Long = LOCK_GRACE_MS): Boolean =
        enabled && backgroundedAt != null && now - backgroundedAt >= graceMs

    /** Số mili-giây còn phải chờ trước khi được nhập lại; 0 = được nhập. */
    fun lockoutRemaining(failedAttempts: Int, lastFailureAt: Long, now: Long): Long {
        if (failedAttempts < MAX_ATTEMPTS) return 0L
        return (lastFailureAt + LOCKOUT_MS - now).coerceAtLeast(0L)
    }
}
