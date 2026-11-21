package com.jwp.app.feature.lookup.category

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import uniffi.jwp_core.Category

/**
 * Danh mục mặc định lưu trong DB bằng `key`; tên hiển thị lấy từ string resource để dịch được.
 * Dùng bảng tường minh (không tra theo tên) để R8 không xoá nhầm các chuỗi này.
 */
internal val DEFAULT_CATEGORY_NAMES: Map<String, Int> = mapOf(
    "food" to R.string.category_food,
    "transport" to R.string.category_transport,
    "shopping" to R.string.category_shopping,
    "bills" to R.string.category_bills,
    "housing" to R.string.category_housing,
    "health" to R.string.category_health,
    "entertainment" to R.string.category_entertainment,
    "education" to R.string.category_education,
    "other_expense" to R.string.category_other_expense,
    "salary" to R.string.category_salary,
    "bonus" to R.string.category_bonus,
    "gift" to R.string.category_gift,
    "other_income" to R.string.category_other_income,
)

/** Tên hiển thị: danh mục mặc định dịch theo key, danh mục tự tạo giữ nguyên tên đã nhập. */
@Composable
fun Category.displayName(): String {
    val res = key?.let(DEFAULT_CATEGORY_NAMES::get)
    return if (res != null) stringResource(res) else name.orEmpty()
}

/** Tên đã dịch của mọi danh mục mặc định theo khoá, dùng khi xuất file (CSV) ngoài giao diện. */
fun Context.defaultCategoryLabels(): Map<String, String> =
    DEFAULT_CATEGORY_NAMES.mapValues { (_, res) -> getString(res) }
