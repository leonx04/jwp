package com.jwp.app.ui.components.iconcatalog

import androidx.compose.ui.graphics.vector.ImageVector
import java.text.Normalizer
import uniffi.jwp_core.AccountKind
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow

private val BY_KEY: Map<String, IconEntry> = ICON_CATALOG.associateBy { it.key }

/** Biểu tượng cuối cùng khi khoá không có trong bảng. */
const val FALLBACK_ICON_KEY = "category"

/** Biểu tượng của một khoá; khoá lạ hoặc rỗng thì dùng biểu tượng mặc định. */
fun iconVector(key: String?): ImageVector =
    (key?.let(BY_KEY::get) ?: BY_KEY.getValue(FALLBACK_ICON_KEY)).vector

/** Khoá biểu tượng mặc định của từng danh mục có sẵn (theo `key` trong DB). */
internal val DEFAULT_CATEGORY_ICON_KEYS: Map<String, String> = mapOf(
    "food" to "restaurant",
    "transport" to "car",
    "shopping" to "shopping_bag",
    "bills" to "bill",
    "housing" to "home",
    "health" to "hospital",
    "entertainment" to "movie",
    "education" to "school",
    "other_expense" to "category",
    "salary" to "salary",
    "bonus" to "bonus",
    "gift" to "gift",
    "other_income" to "savings",
)

/** Khoá biểu tượng mặc định theo loại ví. */
internal fun defaultAccountIconKey(kind: AccountKind): String = when (kind) {
    AccountKind.CASH -> "cash"
    AccountKind.BANK -> "bank"
    AccountKind.EWALLET -> "wallet"
    AccountKind.CREDIT -> "credit_card"
    AccountKind.OTHER -> "wallet"
}

/** Khoá biểu tượng mặc định của danh mục không tự chọn: theo khoá có sẵn, không thì theo chiều thu/chi. */
fun defaultCategoryIconKey(key: String?, kind: Flow): String =
    key?.let(DEFAULT_CATEGORY_ICON_KEYS::get)
        ?: if (kind == Flow.INCOME) "trending_up" else FALLBACK_ICON_KEY

/** Biểu tượng của một danh mục: do người dùng chọn, không thì mặc định. */
fun Category.iconVector(): ImageVector = iconVector(icon ?: defaultCategoryIconKey(key, kind))

/** Biểu tượng của một ví: do người dùng chọn, không thì mặc định theo loại ví. */
fun iconForAccount(icon: String?, kind: AccountKind): ImageVector = iconVector(icon ?: defaultAccountIconKey(kind))

/** Bỏ dấu và viết thường để so khớp từ khoá (`Cà phê` → `ca phe`). */
internal fun normalizeForSearch(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('đ', 'd').replace('Đ', 'd')
        .lowercase()
        .trim()

/**
 * Tìm biểu tượng theo từ khoá. Mọi từ trong câu tìm phải xuất hiện trong từ khoá của biểu tượng
 * (không phân biệt dấu, hoa thường). Câu tìm rỗng thì trả về toàn bộ bảng.
 */
fun searchIcons(query: String, catalog: List<IconEntry> = ICON_CATALOG): List<IconEntry> {
    val words = normalizeForSearch(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return catalog
    return catalog.filter { entry ->
        val haystack = entry.key.replace('_', ' ') + " " + entry.keywords
        words.all { it in haystack }
    }
}
