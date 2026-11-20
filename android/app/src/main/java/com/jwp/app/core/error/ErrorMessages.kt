package com.jwp.app.core.error

import androidx.annotation.StringRes
import com.jwp.app.R
import uniffi.jwp_core.AppException

/**
 * Đổi lỗi từ lõi Rust thành câu báo cho người dùng (đã dịch qua string resource).
 * Lỗi lạ rơi về câu chung chung.
 */
@StringRes
fun Throwable.errorMessageRes(): Int = when (this) {
    is AppException.Database -> R.string.error_database
    is AppException.NotFound -> R.string.error_not_found
    is AppException.InvalidInput -> R.string.error_invalid_input
    else -> R.string.error_unknown
}
