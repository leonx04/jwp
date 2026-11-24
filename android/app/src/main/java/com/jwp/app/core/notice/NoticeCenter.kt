package com.jwp.app.core.notice

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import uniffi.jwp_core.BudgetAlert

/** Thông báo ngắn hiện trên màn hình (không phải thông báo hệ thống). Nội dung chữ do giao diện dựng theo ngôn ngữ. */
sealed interface Notice {
    /** Khoản chi vừa lưu làm các ngân sách này vượt qua một mức mới. */
    data class BudgetAlerts(val alerts: List<BudgetAlert>) : Notice
}

/**
 * Kênh để bất kỳ ViewModel nào cũng đăng một thông báo, và khung ứng dụng hiển thị. Không giữ thông báo cũ:
 * không có ai đang xem thì bỏ, thông báo mới đè thông báo cũ chưa kịp hiện.
 */
class NoticeCenter {
    private val _events = MutableSharedFlow<Notice>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val events: SharedFlow<Notice> = _events.asSharedFlow()

    fun post(notice: Notice) {
        _events.tryEmit(notice)
    }

    private companion object {
        const val BUFFER = 2
    }
}
