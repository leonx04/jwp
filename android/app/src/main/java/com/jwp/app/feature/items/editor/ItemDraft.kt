package com.jwp.app.feature.items.editor

import androidx.compose.runtime.Immutable
import uniffi.jwp_core.LineItem

private const val MILLI = 1000L
private const val MAX_QUANTITY = 999L

/** Số lượng ×1000 → chữ: `2000` → "2", `500` → "0,5". */
fun formatQuantity(milli: Long, decimalSeparator: Char = ','): String {
    val whole = milli / MILLI
    val fraction = (milli % MILLI).toString().padStart(3, '0').trimEnd('0')
    return if (fraction.isEmpty()) "$whole" else "$whole$decimalSeparator$fraction"
}

/** Chữ số lượng → ×1000; nhận "2", "0,5", "1.25". Rỗng coi là 1. `null` nếu sai hoặc không dương. */
fun parseQuantity(text: String): Long? {
    val trimmed = text.trim().replace(',', '.')
    if (trimmed.isEmpty()) return MILLI
    val value = trimmed.toBigDecimalOrNull() ?: return null
    if (value.signum() <= 0 || value > MAX_QUANTITY.toBigDecimal()) return null
    return value.movePointRight(3).toLong().takeIf { it > 0 }
}

/** Một món đang sửa trong form: giữ nguyên chữ người dùng gõ để không bị nhảy con trỏ. */
@Immutable
data class ItemDraft(
    /** Mã tạm để giữ đúng ô khi thêm / xoá dòng. */
    val key: Long,
    val name: String = "",
    val quantityText: String = "1",
    val amountText: String = "",
) {
    /** Dòng chưa gõ gì: bỏ qua khi lưu. */
    val isBlank: Boolean get() = name.isBlank() && amountText.isBlank()

    /** Món hoàn chỉnh; `null` nếu còn thiếu hoặc sai. `parseMoney` đọc chữ số tiền. */
    fun toLine(parseMoney: (String) -> Long): LineItem? {
        val quantity = parseQuantity(quantityText) ?: return null
        val amount = readAmount(parseMoney) ?: return null
        return name.trim().takeIf { it.isNotEmpty() }?.let { LineItem(it, quantity, amount) }
    }

    /** Thành tiền đọc được (cho phép 0 với hàng tặng kèm); `null` nếu rỗng hoặc sai. */
    fun readAmount(parseMoney: (String) -> Long): Long? {
        val text = amountText.trim()
        if (text.isEmpty()) return null
        if (text.all { it == '0' }) return 0L
        return runCatching { parseMoney(text) }.getOrNull()
    }
}

/** Bản nháp trong form từ các món đã lưu hoặc vừa quét. */
fun List<LineItem>.toDrafts(): List<ItemDraft> = mapIndexed { index, line ->
    ItemDraft(index.toLong(), line.name, formatQuantity(line.quantityMilli), line.amount.toString())
}

/** Tổng thành tiền của các dòng đọc được. */
fun List<ItemDraft>.total(parseMoney: (String) -> Long): Long = sumOf { it.readAmount(parseMoney) ?: 0L }

/** Có dòng nào đã gõ mà chưa hợp lệ không. */
fun List<ItemDraft>.hasInvalidLine(parseMoney: (String) -> Long): Boolean =
    any { !it.isBlank && it.toLine(parseMoney) == null }

/** Các món sẽ lưu (bỏ dòng trống). */
fun List<ItemDraft>.toLines(parseMoney: (String) -> Long): List<LineItem> =
    filterNot { it.isBlank }.mapNotNull { it.toLine(parseMoney) }
