package com.jwp.app.feature.entry.model

/** Yêu cầu mở form nhập: tạo mới hoặc sửa một giao dịch / lần chuyển tiền có sẵn. */
sealed interface EntryRequest {
    /** Tạo mới; `fromAccountId` điền sẵn ví nguồn (vd bấm "Chuyển tiền" từ chi tiết ví). */
    data class New(val kind: EntryKind, val accountId: Long? = null, val prefill: EntryPrefill? = null) : EntryRequest

    data class EditTransaction(val id: Long) : EntryRequest

    data class EditTransfer(val id: Long) : EntryRequest

    /** Khoá ổn định để ViewModel của form không bị dùng lẫn giữa các lần mở. */
    val key: String
        get() = when (this) {
            is New -> "new-${kind.name}-${accountId ?: 0}-${prefill?.hashCode() ?: 0}"
            is EditTransaction -> "tx-$id"
            is EditTransfer -> "tf-$id"
        }
}
