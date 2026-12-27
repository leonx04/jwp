package com.jwp.app.feature.entry.model

import uniffi.jwp_core.LineItem

/**
 * Giá trị điền sẵn cho form nhập (từ quét biên lai...). Mọi trường đều là gợi ý, người dùng sửa được trước khi lưu.
 * `amount` là số đồng; `occurredAt` là UTC ms.
 */
data class EntryPrefill(
    val kind: EntryKind,
    val amount: Long? = null,
    val title: String = "",
    val note: String = "",
    val accountId: Long? = null,
    /** Danh mục chọn sẵn (nhân bản giao dịch); chỉ dùng cho chi / thu. */
    val categoryId: Long? = null,
    /** Ví nhận khi `kind` là chuyển tiền (vd trả sao kê thẻ trả sau). */
    val toAccountId: Long? = null,
    val occurredAt: Long? = null,
    /** Các món đọc được trên hoá đơn. */
    val items: List<LineItem> = emptyList(),
)
