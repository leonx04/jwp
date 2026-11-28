package com.jwp.app.feature.receipt.read

import android.content.Context
import android.net.Uri
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.receipt.ocr.ReceiptRecognizer
import com.jwp.app.feature.receipt.ocr.mergeRows
import com.jwp.app.feature.receipt.scan.hasUsefulData
import com.jwp.app.feature.receipt.scan.toPrefill
import com.jwp.app.feature.receipt.scan.withItems
import uniffi.jwp_core.TransactionFilter

/** Kết quả đọc một ảnh biên lai. */
sealed interface ReceiptRead {
    /** Ảnh không có chữ nào. */
    data object NoText : ReceiptRead

    /** Có chữ nhưng không tìm thấy số tiền, người nhận hay món nào. */
    data object NothingFound : ReceiptRead

    /**
     * Đọc được. `transactionRef` là mã giao dịch trên biên lai; `alreadyImported` nghĩa là mã đó đã có trong sổ.
     */
    data class Found(val prefill: EntryPrefill, val transactionRef: String?, val alreadyImported: Boolean) : ReceiptRead
}

/** Nhận dạng chữ trên ảnh rồi nhờ lõi hiểu thành dữ liệu điền sẵn. Lỗi đọc ảnh ném ra cho nơi gọi xử lý. */
suspend fun readReceipt(context: Context, uri: Uri, gateway: CoreGateway): ReceiptRead {
    val text = mergeRows(ReceiptRecognizer.recognize(context.applicationContext, uri))
    if (text.isBlank()) return ReceiptRead.NoText
    return gateway.query { core ->
        val draft = core.parseReceiptText(text)
        val parsed = core.parseReceiptItems(text, draft.amount)
        val items = parsed.items
        if (!draft.hasUsefulData && items.isEmpty()) {
            ReceiptRead.NothingFound
        } else {
            val account = draft.sourceText?.let { core.matchReceiptAccount(it) }
            // Mã giao dịch được ghi vào ghi chú khi nhập, nên tìm theo ghi chú là biết đã nhập chưa
            val imported = draft.transactionRef?.let { ref ->
                core.listTransactions(TransactionFilter(search = ref, limit = 1u)).isNotEmpty()
            } ?: false
            ReceiptRead.Found(draft.toPrefill(account).withItems(items, parsed.store), draft.transactionRef, imported)
        }
    }
}
