package com.jwp.app.feature.shell.navigation

import com.jwp.app.feature.entry.model.EntryRequest
import uniffi.jwp_core.Flow

/** Bảng trượt đang được yêu cầu mở. `null` nghĩa là không mở bảng nào. */
sealed interface SheetRequest {
    /** Nhập / sửa chi, thu hoặc chuyển tiền. */
    data class Entry(val request: EntryRequest) : SheetRequest

    /** Tạo ví (`accountId == null`) hoặc sửa ví. */
    data class AccountForm(val accountId: Long?) : SheetRequest

    data class AdjustBalance(val accountId: Long) : SheetRequest

    /** Tạo danh mục mới (`categoryId == null`, chọn chiều bằng `kind`) hoặc sửa danh mục. */
    data class CategoryForm(val categoryId: Long?, val kind: Flow) : SheetRequest

    /** Tạo nhãn mới (tagId rỗng) hoặc sửa nhãn. */
    data class TagForm(val tagId: Long?) : SheetRequest

    /** Tạo ngân sách mới (budgetId rỗng) hoặc sửa ngân sách. */
    data class BudgetForm(val budgetId: Long?) : SheetRequest
}
