package com.jwp.app.feature.transactions

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow

/** Trạng thái form thêm giao dịch. */
@Immutable
data class TransactionFormState(
    val kind: Flow,
    /** Số tiền người dùng gõ (`50k`, `1,5tr`...); Rust đọc ra số đồng khi lưu. */
    val amountText: String = "",
    val accountId: Long? = null,
    val categoryId: Long? = null,
    val note: String = "",
    /** Ví chưa lưu trữ, dùng để chọn. */
    val accounts: List<Account> = emptyList(),
    /** Mọi danh mục chưa ẩn; màn hình lọc theo [kind]. */
    val categories: List<Category> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    /** Ví đang chọn; mặc định là ví đầu tiên. */
    val effectiveAccountId: Long? get() = accountId ?: accounts.firstOrNull()?.id

    /** Danh mục cùng chiều thu/chi với giao dịch. */
    val categoriesForKind: List<Category> get() = categories.filter { it.kind == kind }

    /** Danh mục đang chọn, chỉ hợp lệ nếu cùng chiều. */
    val effectiveCategoryId: Long? get() = categoryId?.takeIf { id -> categoriesForKind.any { it.id == id } }
}
