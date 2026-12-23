package com.jwp.app.feature.receipt.batch

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.notice.Notice
import com.jwp.app.core.notice.NoticeCenter
import com.jwp.app.feature.budgets.list.DEFAULT_CYCLE_START_DAY
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import com.jwp.app.feature.receipt.read.ReceiptRead
import com.jwp.app.feature.receipt.read.readReceipt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.JwpCore
import uniffi.jwp_core.parseAmount

private const val TAG = "BatchScan"

@Immutable
data class BatchScanState(
    val rows: List<BatchRow> = emptyList(),
    val accounts: List<Account> = emptyList(),
    /** Ví dùng cho ảnh không nhận ra nguồn tiền. */
    val defaultAccountId: Long? = null,
    val reading: Boolean = false,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
) {
    val readCount: Int get() = rows.count { it.status != BatchStatus.READING }
    val savedCount: Int get() = rows.count { it.status == BatchStatus.SAVED }

    /** Các dòng sẽ được lưu khi bấm nút: đã chọn và đủ dữ liệu. */
    val savable: List<BatchRow>
        get() = rows.filter {
            it.status == BatchStatus.READY && it.selected && it.toInput(defaultAccountId, null, 0L, ::parseAmount) != null
        }
}

class BatchScanViewModel(
    private val gateway: CoreGateway,
    private val notices: NoticeCenter,
) : ViewModel() {

    private val _state = MutableStateFlow(BatchScanState())
    val state: StateFlow<BatchScanState> = _state.asStateFlow()

    private var started = false

    /** Đọc lần lượt từng ảnh (một lúc một ảnh cho nhẹ máy). Gọi lại không đọc lại. */
    fun start(context: Context, uris: List<String>) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        _state.update { it.copy(rows = List(uris.size) { index -> BatchRow(index) }, reading = true) }
        viewModelScope.launch {
            val accounts = runCatching { gateway.query { it.listAccounts(includeArchived = false) } }.getOrDefault(emptyList())
            _state.update { it.copy(accounts = accounts, defaultAccountId = accounts.firstOrNull()?.id) }
            uris.forEachIndexed { index, uri ->
                val row = read(appContext, index, Uri.parse(uri))
                _state.update { current -> current.copy(rows = markDuplicates(current.rows.map { if (it.index == index) row else it })) }
            }
            _state.update { it.copy(reading = false) }
        }
    }

    private suspend fun read(context: Context, index: Int, uri: Uri): BatchRow = try {
        when (val result = readReceipt(context, uri, gateway)) {
            // Ảnh không đọc được vẫn thành một dòng trống để người dùng tự nhập số tiền
            ReceiptRead.NoText, ReceiptRead.NothingFound -> manualRow(index)
            is ReceiptRead.Found -> {
                val prefill = result.prefill
                BatchRow(
                    index = index,
                    status = BatchStatus.READY,
                    prefill = prefill,
                    amountText = prefill.amount?.toString().orEmpty(),
                    title = prefill.title,
                    kind = prefill.kind,
                    accountId = prefill.accountId,
                    transactionRef = result.transactionRef,
                    duplicate = DuplicateReason.IN_BOOK.takeIf { result.alreadyImported },
                    selected = !result.alreadyImported && prefill.amount != null,
                )
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Không đọc được ảnh trong lô", e)
        manualRow(index)
    }

    private fun manualRow(index: Int) =
        BatchRow(index = index, status = BatchStatus.READY, prefill = EntryPrefill(kind = EntryKind.EXPENSE), unread = true)

    private fun edit(index: Int, change: (BatchRow) -> BatchRow) = _state.update { current ->
        current.copy(errorRes = null, rows = current.rows.map { if (it.index == index && it.status == BatchStatus.READY) change(it) else it })
    }

    fun setSelected(index: Int, selected: Boolean) = edit(index) { it.copy(selected = selected) }

    fun setAmount(index: Int, text: String) = edit(index) { it.copy(amountText = text) }

    fun setTitle(index: Int, title: String) = edit(index) { it.copy(title = title) }

    fun setKind(index: Int, kind: EntryKind) = edit(index) { it.copy(kind = kind) }

    fun setAccount(index: Int, accountId: Long) = edit(index) { it.copy(accountId = accountId) }

    fun setDefaultAccount(accountId: Long) = _state.update { it.copy(defaultAccountId = accountId) }

    /** Lưu từng khoản đã chọn. Khoản nào lưu xong đánh dấu ngay, nên bấm lại không bao giờ ghi trùng. */
    fun saveSelected() {
        val current = _state.value
        if (current.saving || current.reading) return
        val pending = current.savable
        if (pending.isEmpty()) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            val expenses = mutableListOf<Long>()
            for (row in pending) {
                try {
                    val saved = gateway.mutate { core -> write(core, row, current.defaultAccountId) }
                    saved?.let(expenses::add)
                    _state.update { state ->
                        state.copy(rows = state.rows.map { if (it.index == row.index) it.copy(status = BatchStatus.SAVED, selected = false) else it })
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(errorRes = e.errorMessageRes()) }
                    break
                }
            }
            postBudgetAlerts(expenses)
            _state.update { it.copy(saving = false) }
        }
    }

    /** Ghi một dòng; trả về id nếu là khoản chi. Danh mục đoán theo lịch sử từ tiêu đề. */
    private fun write(core: JwpCore, row: BatchRow, fallbackAccount: Long?): Long? {
        val draft = row.toInput(fallbackAccount, null, System.currentTimeMillis(), ::parseAmount) ?: return null
        val category = core.suggestCategory(draft.title, draft.kind)?.categoryId
        val saved = core.createTransaction(draft.copy(categoryId = category))
        val items = row.prefill?.items.orEmpty()
        if (items.isNotEmpty() && row.kind == EntryKind.EXPENSE) core.setTransactionItems(saved.id, items)
        return saved.id.takeIf { row.kind == EntryKind.EXPENSE }
    }

    private suspend fun postBudgetAlerts(transactionIds: List<Long>) {
        val alerts = runCatching {
            gateway.query { core -> transactionIds.flatMap { core.budgetAlertsForTransaction(it, DEFAULT_CYCLE_START_DAY) } }
        }.getOrDefault(emptyList())
        if (alerts.isNotEmpty()) notices.post(Notice.BudgetAlerts(alerts.distinct()))
    }
}
