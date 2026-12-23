package com.jwp.app.feature.receipt.batch

import androidx.compose.runtime.Immutable
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import uniffi.jwp_core.Flow
import uniffi.jwp_core.TransactionInput

/** Tình trạng một ảnh trong lô. */
enum class BatchStatus {
    /** Đang chờ hoặc đang đọc. */
    READING,

    /** Đọc được, chưa lưu. */
    READY,

    /** Không đọc được gì dùng được. */
    FAILED,

    /** Đã ghi vào sổ. */
    SAVED,
}

/** Vì sao một khoản bị nghi nhập trùng. */
enum class DuplicateReason {
    /** Mã giao dịch đã có trong sổ. */
    IN_BOOK,

    /** Giống một ảnh đứng trước trong cùng lô. */
    IN_BATCH,
}

/** Một ảnh trong lô quét. Số tiền giữ dạng chữ người dùng gõ. */
@Immutable
data class BatchRow(
    val index: Int,
    val status: BatchStatus = BatchStatus.READING,
    val prefill: EntryPrefill? = null,
    val amountText: String = "",
    val title: String = "",
    val kind: EntryKind = EntryKind.EXPENSE,
    /** Ví đọc / chọn được; `null` thì dùng ví mặc định của lô. */
    val accountId: Long? = null,
    val transactionRef: String? = null,
    val duplicate: DuplicateReason? = null,
    val selected: Boolean = false,
    /** Không đọc được gì từ ảnh: người dùng tự nhập số tiền. */
    val unread: Boolean = false,
)

/**
 * Đánh dấu khoản nghi trùng với khoản đứng trước trong lô: cùng mã giao dịch, hoặc (khi thiếu mã) cùng số tiền,
 * cùng thời điểm và cùng chiều. Khoản nghi trùng bị bỏ chọn; người dùng vẫn chọn lại được.
 */
fun markDuplicates(rows: List<BatchRow>): List<BatchRow> {
    val refs = mutableSetOf<String>()
    val moments = mutableSetOf<Triple<Long, Long, EntryKind>>()
    return rows.map { row ->
        val prefill = row.prefill
        if (row.status != BatchStatus.READY || prefill == null) return@map row
        val ref = row.transactionRef
        val moment = prefill.amount?.let { amount -> prefill.occurredAt?.let { Triple(amount, it, prefill.kind) } }
        val repeated = if (ref != null) ref in refs else moment != null && moment in moments
        ref?.let(refs::add)
        moment?.let(moments::add)
        if (repeated && row.duplicate == null) row.copy(duplicate = DuplicateReason.IN_BATCH, selected = false) else row
    }
}

/**
 * Giao dịch sẽ ghi cho một dòng; `null` nếu chưa đủ dữ liệu. `parse` đọc chữ số tiền; `fallbackAccount` là ví
 * mặc định của lô; `nowMs` dùng khi biên lai không có ngày giờ.
 */
fun BatchRow.toInput(fallbackAccount: Long?, categoryId: Long?, nowMs: Long, parse: (String) -> Long): TransactionInput? {
    val data = prefill ?: return null
    val amount = runCatching { parse(amountText.trim()) }.getOrNull()?.takeIf { it > 0 } ?: return null
    val account = accountId ?: fallbackAccount ?: return null
    return TransactionInput(
        accountId = account,
        categoryId = categoryId,
        kind = if (kind == EntryKind.INCOME) Flow.INCOME else Flow.EXPENSE,
        amount = amount,
        title = title.trim(),
        note = data.note.trim().ifEmpty { null },
        occurredAt = data.occurredAt ?: nowMs,
    )
}
