package com.jwp.app.feature.debts.list.row

import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtView

/** Tình trạng thu / trả của một khoản nợ, quyết định cách hiển thị. */
enum class DebtProgress {
    /** Chưa thu / trả đồng nào. */
    UNTOUCHED,

    /** Đã thu / trả một phần, còn lại một phần. */
    PARTIAL,

    /** Đã thu / trả đủ. */
    SETTLED,
}

/** Số liệu hiển thị của một dòng trong Sổ nợ, tách khỏi cách vẽ để test được. */
data class DebtRowModel(
    /** Cho vay (người khác nợ mình) hay đi vay (mình nợ người khác); quyết định dùng chữ "thu" hay "trả". */
    val lent: Boolean,
    /** Tổng phải thu / trả = gốc + vay thêm + lãi. */
    val total: Long,
    val repaid: Long,
    val outstanding: Long,
    val progress: DebtProgress,
    /** Tỉ lệ đã thu / trả, 0..1. */
    val fraction: Float,
)

fun DebtView.toRowModel(): DebtRowModel {
    val total = debt.amount + increased + interest
    val progress = when {
        debt.closedAt != null || outstanding <= 0L -> DebtProgress.SETTLED
        repaid > 0L -> DebtProgress.PARTIAL
        else -> DebtProgress.UNTOUCHED
    }
    val fraction = if (total <= 0L) 0f else (repaid.toDouble() / total).coerceIn(0.0, 1.0).toFloat()
    return DebtRowModel(
        lent = debt.direction == DebtDirection.LENT,
        total = total,
        repaid = repaid,
        outstanding = outstanding,
        progress = progress,
        fraction = if (progress == DebtProgress.SETTLED) 1f else fraction,
    )
}

/**
 * Thứ tự hiển thị: khoản đã quá hạn lên đầu, rồi khoản có hạn gần nhất, rồi khoản còn nhiều nhất; các khoản đã
 * tất toán xuống cuối (mới tất toán trước). Ổn định: hai khoản bằng nhau giữ nguyên thứ tự gốc.
 */
fun List<DebtView>.sortedForDisplay(): List<DebtView> = sortedWith(
    compareBy<DebtView> { it.debt.closedAt != null }
        .thenBy { !it.overdue }
        .thenBy { it.debt.dueDate ?: "9999-12-31" }
        .thenByDescending { it.outstanding }
        .thenByDescending { it.debt.closedAt ?: 0L },
)
