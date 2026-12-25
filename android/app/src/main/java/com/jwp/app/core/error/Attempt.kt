package com.jwp.app.core.error

import kotlinx.coroutines.CancellationException

/**
 * Chạy [block] và trả kết quả dạng [Result]. Khác `runCatching`: huỷ coroutine không bị nuốt
 * mà ném lại, để đóng màn hình hay đổi tab thì việc đang chạy dừng đúng cách.
 */
inline fun <T> attempt(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
