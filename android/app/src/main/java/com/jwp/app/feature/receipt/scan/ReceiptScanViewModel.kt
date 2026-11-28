package com.jwp.app.feature.receipt.scan

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.receipt.ocr.ReceiptRecognizer
import com.jwp.app.feature.receipt.ocr.mergeRows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Flow
import uniffi.jwp_core.LineItem
import uniffi.jwp_core.ReceiptDraft
import uniffi.jwp_core.TransactionFilter

private const val TAG = "ReceiptScan"

/** Trạng thái quét biên lai. */
@Immutable
data class ReceiptScanState(
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Mã giao dịch trên biên lai đã có trong sổ: hỏi lại trước khi nhập (chống nhập trùng). */
    val duplicateRef: String? = null,
    /** Kết quả chờ người dùng xác nhận khi nghi trùng. */
    val pending: EntryPrefill? = null,
)

/** Dựng gợi ý điền form từ bản nháp biên lai. Thuần (không đụng DB) nên test được. */
fun ReceiptDraft.toPrefill(accountId: Long?): EntryPrefill {
    val title = counterparty ?: content.orEmpty()
    val noteParts = buildList {
        // Nội dung chuyển khoản vào ghi chú khi đã dùng tên người nhận làm tiêu đề
        if (counterparty != null) content?.let(::add)
        transactionRef?.let { add("#$it") }
    }
    return EntryPrefill(
        kind = if (kind == Flow.INCOME) EntryKind.INCOME else EntryKind.EXPENSE,
        amount = amount,
        title = title,
        note = noteParts.joinToString(" · "),
        accountId = accountId,
        occurredAt = occurredAt,
    )
}

/** Có đọc được điều gì dùng được không (số tiền, hoặc ít nhất tên / nội dung). */
val ReceiptDraft.hasUsefulData: Boolean get() = amount != null || counterparty != null || content != null

/** Kết quả đọc một ảnh. */
private data class ScanResult(val draft: ReceiptDraft, val accountId: Long?, val duplicate: Boolean, val items: List<LineItem>)

/**
 * Hoá đơn mua hàng: kèm các món. Không đọc được tên nơi bán thì lấy dòng đầu của hoá đơn (thường là tên cửa
 * hàng) làm tiêu đề; không đọc được tổng thì dùng tổng các món.
 */
fun EntryPrefill.withItems(items: List<LineItem>, text: String): EntryPrefill {
    if (items.isEmpty()) return this
    val heading = text.lineSequence().map(String::trim).firstOrNull { line -> line.count(Char::isLetter) >= MIN_HEADING_LETTERS }
    return copy(
        items = items,
        title = title.ifBlank { heading.orEmpty().take(MAX_HEADING) },
        amount = amount ?: items.sumOf { it.amount },
    )
}

private const val MIN_HEADING_LETTERS = 3
private const val MAX_HEADING = 60

class ReceiptScanViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(ReceiptScanState())
    val state: StateFlow<ReceiptScanState> = _state.asStateFlow()

    /** Đọc ảnh, hiểu chữ, rồi gọi `onResult` với dữ liệu điền sẵn (hoặc hỏi lại nếu nghi trùng). */
    fun scan(context: Context, uri: Uri, onResult: (EntryPrefill) -> Unit) {
        if (_state.value.working) return
        _state.update { ReceiptScanState(working = true) }
        viewModelScope.launch {
            try {
                val text = mergeRows(ReceiptRecognizer.recognize(context.applicationContext, uri))
                if (text.isBlank()) {
                    _state.update { ReceiptScanState(errorRes = R.string.receipt_no_text) }
                    return@launch
                }
                val (draft, accountId, duplicate, items) = gateway.query { core ->
                    val draft = core.parseReceiptText(text)
                    val items = core.parseReceiptItems(text, draft.amount).items
                    val account = draft.sourceText?.let { core.matchReceiptAccount(it) }
                    // Mã giao dịch được ghi vào ghi chú khi nhập, nên tìm theo ghi chú là biết đã nhập chưa
                    val duplicate = draft.transactionRef?.let { ref ->
                        core.listTransactions(TransactionFilter(search = ref, limit = 1u)).isNotEmpty()
                    } ?: false
                    ScanResult(draft, account, duplicate, items)
                }
                if (!draft.hasUsefulData && items.isEmpty()) {
                    _state.update { ReceiptScanState(errorRes = R.string.receipt_nothing_found) }
                    return@launch
                }
                val prefill = draft.toPrefill(accountId).withItems(items, text)
                if (duplicate) {
                    _state.update { ReceiptScanState(duplicateRef = draft.transactionRef, pending = prefill) }
                } else {
                    _state.update { ReceiptScanState() }
                    onResult(prefill)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Quét biên lai thất bại", e)
                _state.update { ReceiptScanState(errorRes = R.string.receipt_failed) }
            }
        }
    }

    /** Vẫn nhập dù nghi trùng. */
    fun confirmDuplicate(onResult: (EntryPrefill) -> Unit) {
        val pending = _state.value.pending ?: return
        _state.update { ReceiptScanState() }
        onResult(pending)
    }

    fun clear() = _state.update { ReceiptScanState() }
}
