package com.jwp.app.feature.entry.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow
import uniffi.jwp_core.parseAmount
import uniffi.jwp_core.Transaction
import uniffi.jwp_core.TransactionInput
import uniffi.jwp_core.Transfer
import uniffi.jwp_core.TransferInput
import uniffi.jwp_core.TransferPair

/** Số cặp ví hay chuyển gợi ý trong form. */
private const val PAIR_SUGGESTIONS = 4u

/** Dữ liệu cần tải để dựng form: danh sách chọn và (khi sửa) bản ghi đang sửa. */
private class EntryData(
    val accounts: List<Account>,
    val categories: List<Category>,
    val pairs: List<TransferPair>,
    val transaction: Transaction?,
    val transfer: Transfer?,
)

class EntryFormViewModel(
    private val gateway: CoreGateway,
    private val request: EntryRequest,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<EntryFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private fun initialState(): EntryFormState = when (request) {
        is EntryRequest.New -> EntryFormState(kind = request.kind, accountId = request.accountId)
        is EntryRequest.EditTransaction -> EntryFormState(kind = EntryKind.EXPENSE, editing = true)
        is EntryRequest.EditTransfer -> EntryFormState(kind = EntryKind.TRANSFER, editing = true)
    }

    private suspend fun load() {
        try {
            val data = gateway.query { core ->
                val transaction = (request as? EntryRequest.EditTransaction)?.let { core.getTransaction(it.id) }
                val transfer = (request as? EntryRequest.EditTransfer)?.let { core.getTransfer(it.id) }
                val accounts = core.listAccounts(includeArchived = false).toMutableList()
                // Sửa bản ghi của ví đã lưu trữ: vẫn phải hiện được ví đó
                val needed = listOfNotNull(
                    transaction?.accountId,
                    transfer?.fromAccountId,
                    transfer?.toAccountId,
                )
                needed.filter { id -> accounts.none { it.id == id } }
                    .forEach { accounts += core.getAccount(it) }
                EntryData(
                    accounts = accounts,
                    categories = core.listCategories(includeArchived = false),
                    pairs = core.frequentTransferPairs(PAIR_SUGGESTIONS),
                    transaction = transaction,
                    transfer = transfer,
                )
            }
            _state.update { it.fillFrom(data) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
        }
    }

    private fun EntryFormState.fillFrom(data: EntryData): EntryFormState {
        val base = copy(
            accounts = data.accounts,
            categories = data.categories,
            frequentPairs = data.pairs,
            loading = false,
        )
        data.transaction?.let { tx ->
            return base.copy(
                kind = if (tx.kind == Flow.INCOME) EntryKind.INCOME else EntryKind.EXPENSE,
                amountText = tx.amount.toString(),
                title = tx.title,
                note = tx.note.orEmpty(),
                whenMs = tx.occurredAt,
                accountId = tx.accountId,
                categoryId = tx.categoryId,
            )
        }
        data.transfer?.let { tf ->
            return base.copy(
                kind = EntryKind.TRANSFER,
                amountText = tf.amount.toString(),
                feeText = if (tf.fee > 0) tf.fee.toString() else "",
                title = tf.title,
                note = tf.note.orEmpty(),
                whenMs = tf.occurredAt,
                accountId = tf.fromAccountId,
                toAccountId = tf.toAccountId,
            )
        }
        return base
    }

    // ---- Chỉnh sửa trường ----

    fun setKind(value: EntryKind) = _state.update { it.copy(kind = value, errorRes = null) }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    fun setTitle(value: String) = _state.update { it.copy(title = value) }

    fun setNote(value: String) = _state.update { it.copy(note = value) }

    fun setWhen(value: Long) = _state.update { it.copy(whenMs = value) }

    fun setAccount(id: Long) = _state.update { it.copy(accountId = id) }

    fun setToAccount(id: Long) = _state.update { it.copy(toAccountId = id) }

    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id) }

    fun setFee(value: String) = _state.update { it.copy(feeText = value, errorRes = null) }

    /** Đổi chiều chuyển: ví nguồn thành ví nhận và ngược lại. */
    fun swapAccounts() = _state.update {
        val from = it.effectiveAccountId
        val to = it.effectiveToAccountId
        it.copy(accountId = to, toAccountId = from)
    }

    fun applyPair(pair: TransferPair) =
        _state.update { it.copy(accountId = pair.fromAccountId, toAccountId = pair.toAccountId) }

    // ---- Lưu / xoá ----

    fun save() {
        val current = _state.value
        if (current.saving || current.effectiveAccountId == null) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core -> write(core, current) }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(saving = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    /** Ghi xuống lõi Rust (chạy ở luồng IO). Số tiền và phí được Rust đọc từ chuỗi người dùng gõ. */
    private fun write(core: uniffi.jwp_core.JwpCore, s: EntryFormState) {
        val accountId = s.effectiveAccountId ?: return
        val amount = parseAmount(s.amountText)
        val note = s.note.trim().ifEmpty { null }
        if (s.isTransfer) {
            val to = s.effectiveToAccountId ?: throw AppException.InvalidInput("missing destination")
            val fee = s.feeText.trim().ifEmpty { null }?.let(::parseAmount) ?: 0L
            val input = TransferInput(
                fromAccountId = accountId,
                toAccountId = to,
                amount = amount,
                fee = fee,
                title = s.title.trim(),
                note = note,
                occurredAt = s.whenMs,
            )
            when (request) {
                is EntryRequest.EditTransfer -> core.updateTransfer(request.id, input)
                else -> core.createTransfer(input)
            }
        } else {
            val flow = s.flow ?: return
            val input = TransactionInput(
                accountId = accountId,
                categoryId = s.effectiveCategoryId,
                kind = flow,
                amount = amount,
                title = s.title.trim(),
                note = note,
                occurredAt = s.whenMs,
            )
            when (request) {
                is EntryRequest.EditTransaction -> core.updateTransaction(request.id, input)
                else -> core.createTransaction(input)
            }
        }
    }

    /** Lần bấm đầu chỉ hỏi lại; lần hai mới xoá (chống bấm nhầm). */
    fun delete() {
        val current = _state.value
        if (!current.editing || current.saving) return
        if (!current.confirmingDelete) {
            _state.update { it.copy(confirmingDelete = true) }
            return
        }
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    when (request) {
                        is EntryRequest.EditTransaction -> core.deleteTransaction(request.id)
                        is EntryRequest.EditTransfer -> core.deleteTransfer(request.id)
                        is EntryRequest.New -> Unit
                    }
                }
                _state.update { it.copy(saving = false, done = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
