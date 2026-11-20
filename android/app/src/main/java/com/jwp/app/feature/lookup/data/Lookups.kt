package com.jwp.app.feature.lookup.data

import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account
import uniffi.jwp_core.Category
import uniffi.jwp_core.JwpCore

/** Tra cứu nhanh ví và danh mục theo id, để hiển thị tên trong danh sách giao dịch. */
@Immutable
data class Lookups(
    val accounts: Map<Long, Account>,
    val categories: Map<Long, Category>,
) {
    companion object {
        val Empty = Lookups(emptyMap(), emptyMap())
    }
}

/** Tải cả ví và danh mục (kể cả đã lưu trữ, vì giao dịch cũ vẫn tham chiếu tới chúng). */
fun JwpCore.loadLookups(): Lookups = Lookups(
    accounts = listAccounts(includeArchived = true).associateBy { it.id },
    categories = listCategories(includeArchived = true).associateBy { it.id },
)
