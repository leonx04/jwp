package com.jwp.app.feature.entry.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import android.net.Uri
import com.jwp.app.core.error.attempt
import com.jwp.app.core.images.AttachmentStore
import com.jwp.app.core.notice.Notice
import com.jwp.app.core.time.isoDateAtTimeOf
import com.jwp.app.core.notice.NoticeCenter
import com.jwp.app.feature.budgets.list.DEFAULT_CYCLE_START_DAY
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.items.editor.ItemDraft
import com.jwp.app.feature.items.editor.hasInvalidLine
import com.jwp.app.feature.items.editor.toDrafts
import com.jwp.app.feature.items.editor.toLines
import com.jwp.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.Attachment
import uniffi.jwp_core.AppException
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow
import uniffi.jwp_core.FuelInput
import uniffi.jwp_core.FuelLog
import uniffi.jwp_core.LastFuel
import uniffi.jwp_core.LineItem
import uniffi.jwp_core.Tag
import uniffi.jwp_core.TitleSuggestion
import uniffi.jwp_core.parseAmount
import uniffi.jwp_core.Transaction
import uniffi.jwp_core.TransactionInput
import uniffi.jwp_core.Transfer
import uniffi.jwp_core.TransferInput
import uniffi.jwp_core.TransferPair

/** Dữ liệu sau khi ghi: id giao dịch (thu / chi) và id khoản chi (để kiểm tra ngân sách). */
private class Written(val transactionId: Long? = null, val expenseId: Long? = null)

/** Số cặp ví hay chuyển gợi ý trong form. */
private const val PAIR_SUGGESTIONS = 4u

/** Số gợi ý tiêu đề tối đa và độ trễ chờ người dùng gõ xong. */
private const val TITLE_SUGGESTIONS = 5u
private const val SUGGEST_DEBOUNCE_MS = 200L

/** Những gì app đoán được từ tiêu đề đang gõ. */
private class TitleHints(
    val titles: List<TitleSuggestion> = emptyList(),
    val tagIds: List<Long> = emptyList(),
    val categoryId: Long? = null,
)

/** Dữ liệu cần tải để dựng form: danh sách chọn và (khi sửa) bản ghi đang sửa. */
private class EntryData(
    val accounts: List<Account>,
    val categories: List<Category>,
    val pairs: List<TransferPair>,
    val tags: List<Tag>,
    val tagIds: Set<Long>,
    val lastFuel: LastFuel?,
    val fuelLog: FuelLog?,
    val items: List<LineItem>,
    val attachments: List<Attachment>,
    val transaction: Transaction?,
    val transfer: Transfer?,
)

class EntryFormViewModel(
    private val gateway: CoreGateway,
    private val request: EntryRequest,
    private val notices: NoticeCenter,
    private val attachmentStore: AttachmentStore,
) : ViewModel() {

    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<EntryFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private fun initialState(): EntryFormState = when (request) {
        is EntryRequest.New -> request.prefill?.let { prefill ->
            EntryFormState(
                kind = prefill.kind,
                accountId = prefill.accountId ?: request.accountId,
                categoryId = prefill.categoryId,
                categoryPicked = prefill.categoryId != null,
                toAccountId = prefill.toAccountId,
                amountText = prefill.amount?.toString().orEmpty(),
                title = prefill.title,
                note = prefill.note,
                whenMs = prefill.occurredAt ?: System.currentTimeMillis(),
                items = prefill.items.toDrafts(),
            )
        } ?: EntryFormState(kind = request.kind, accountId = request.accountId)
        is EntryRequest.EditTransaction -> EntryFormState(kind = EntryKind.EXPENSE, editing = true)
        is EntryRequest.EditTransfer -> EntryFormState(kind = EntryKind.TRANSFER, editing = true)
    }

    private suspend fun load() {
        attempt {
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
                    tags = core.listTags(),
                    tagIds = transaction?.let { core.transactionTagIds(it.id).toSet() }.orEmpty(),
                    lastFuel = core.lastFuelPrice((request as? EntryRequest.EditTransaction)?.id),
                    fuelLog = transaction?.let { core.getFuelLog(it.id) },
                    items = transaction?.let { core.transactionItems(it.id) }.orEmpty(),
                    attachments = transaction?.let { core.listAttachments(it.id) }.orEmpty(),
                    transaction = transaction,
                    transfer = transfer,
                )
            }
            _state.update { it.fillFrom(data) }
            // Form được điền sẵn (quét biên lai...): đề xuất danh mục ngay từ tiêu đề đó
            if (request is EntryRequest.New && _state.value.title.isNotBlank()) refreshSuggestions(_state.value.title)
        }.onFailure { e ->
            _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
        }
    }

    private fun EntryFormState.fillFrom(data: EntryData): EntryFormState {
        val base = copy(
            accounts = data.accounts,
            categories = data.categories,
            frequentPairs = data.pairs,
            tags = data.tags,
            tagIds = data.tagIds,
            attachments = data.attachments,
            lastFuel = data.lastFuel,
            fuelPriceText = data.fuelLog?.pricePerLiter?.toString().orEmpty(),
            fuelOdometerText = data.fuelLog?.odometerKm?.toString().orEmpty(),
            loading = false,
        )
        data.transaction?.let { tx ->
            return base.copy(
                items = data.items.toDrafts(),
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

    fun setKind(value: EntryKind) {
        _state.update { it.copy(kind = value, errorRes = null) }
        refreshSuggestions(_state.value.title)
    }

    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }

    private var suggestJob: Job? = null

    fun setTitle(value: String) {
        _state.update { it.copy(title = value) }
        refreshSuggestions(value)
    }

    /** Gợi ý tiêu đề cũ khi tạo giao dịch mới; chờ một nhịp để không gọi DB theo từng phím. */
    private fun refreshSuggestions(prefix: String) {
        suggestJob?.cancel()
        val current = _state.value
        if (current.editing || current.isTransfer) {
            _state.update { it.copy(suggestions = emptyList(), suggestedTagIds = emptyList()) }
            return
        }
        val flow = current.flow
        suggestJob = viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            val hints = try {
                gateway.query { core ->
                    TitleHints(
                        titles = core.suggestTitles(prefix.trim(), flow, TITLE_SUGGESTIONS),
                        tagIds = core.suggestTags(prefix.trim()).map { it.id },
                        categoryId = flow?.let { core.suggestCategory(prefix.trim(), it)?.categoryId },
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TitleHints()
            }
            // Bỏ gợi ý trùng đúng chữ đã gõ (không còn gì để gợi ý thêm)
            _state.update { s ->
                s.copy(suggestions = hints.titles.filter { it.title != s.title.trim() }, suggestedTagIds = hints.tagIds)
                    .withAutoCategory(hints.categoryId)
            }
        }
    }

    /** Chọn một gợi ý: điền tiêu đề, và số tiền / ví / danh mục nếu người dùng chưa chọn. */
    fun applySuggestion(item: TitleSuggestion) = _state.update {
        val accountOk = it.accounts.any { account -> account.id == item.accountId }
        it.copy(
            title = item.title,
            suggestions = emptyList(),
            amountText = it.amountText.ifBlank { item.amount.toString() },
            accountId = if (accountOk && it.accountId == null) item.accountId else it.accountId,
            categoryId = if (it.categoryPicked) it.categoryId else item.categoryId ?: it.categoryId,
            autoCategory = !it.categoryPicked && item.categoryId != null,
        )
    }

    // ---- Chi tiết mua hàng ----

    fun addItem() = _state.update {
        // Đã có dòng trống thì dùng luôn, không chất thêm
        if (it.items.any { item -> item.isBlank }) it
        else it.copy(items = it.items + ItemDraft(key = (it.items.maxOfOrNull { item -> item.key } ?: -1L) + 1))
    }

    fun changeItem(item: ItemDraft) = _state.update {
        it.copy(items = it.items.map { old -> if (old.key == item.key) item else old }, errorRes = null)
    }

    fun removeItem(key: Long) = _state.update { it.copy(items = it.items.filterNot { item -> item.key == key }, errorRes = null) }

    fun setFuelPrice(value: String) = _state.update { it.copy(fuelPriceText = value, errorRes = null) }

    fun setFuelOdometer(value: String) = _state.update { it.copy(fuelOdometerText = value, errorRes = null) }

    fun toggleTag(id: Long) = _state.update {
        it.copy(tagIds = if (id in it.tagIds) it.tagIds - id else it.tagIds + id)
    }

    fun setQuickText(value: String) = _state.update { it.copy(quickText = value) }

    /** Hiểu câu nhập nhanh và điền sẵn vào form (số tiền, tiêu đề, thu/chi, ngày, ví). */
    fun applyQuickText() {
        val text = _state.value.quickText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val parsed = try {
                gateway.query { it.parseQuickEntrySmart(text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@launch
            }
            _state.update {
                it.copy(
                    quickText = "",
                    amountText = parsed.amount?.toString() ?: it.amountText,
                    title = parsed.title.ifEmpty { it.title },
                    kind = if (it.isTransfer) it.kind else parsed.kind.toEntryKind(),
                    whenMs = parsed.date?.let { date -> isoDateAtTimeOf(date, it.whenMs) } ?: it.whenMs,
                    accountId = parsed.accountId?.takeIf { id -> !it.isTransfer && it.accounts.any { a -> a.id == id } } ?: it.accountId,
                    errorRes = null,
                )
            }
            refreshSuggestions(_state.value.title)
        }
    }

    fun setNote(value: String) = _state.update { it.copy(note = value) }

    fun setWhen(value: Long) = _state.update { it.copy(whenMs = value) }

    fun setAccount(id: Long) = _state.update { it.copy(accountId = id) }

    fun setToAccount(id: Long) = _state.update { it.copy(toAccountId = id) }

    fun setCategory(id: Long?) = _state.update { it.copy(categoryId = id, categoryPicked = true, autoCategory = false) }

    // ---- Ảnh đính kèm ----

    /** Thêm ảnh vừa chọn (chưa sao chép, chỉ giữ địa chỉ đến khi lưu); quá số ảnh cho phép thì bỏ phần dư. */
    fun addPhotos(uris: List<String>) = _state.update { s ->
        val room = (MAX_PHOTOS - s.photoCount).coerceAtLeast(0)
        s.copy(newPhotos = (s.newPhotos + uris.filter { it !in s.newPhotos }.take(room)))
    }

    fun removeNewPhoto(uri: String) = _state.update { it.copy(newPhotos = it.newPhotos - uri) }

    /** Đánh dấu bỏ / giữ lại một ảnh đã lưu; chỉ thật sự xoá khi bấm Lưu. */
    fun toggleRemoveAttachment(id: Long) = _state.update {
        it.copy(removedAttachmentIds = if (id in it.removedAttachmentIds) it.removedAttachmentIds - id else it.removedAttachmentIds + id)
    }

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
        if (current.flow == Flow.EXPENSE && current.items.hasInvalidLine(::parseAmount)) {
            _state.update { it.copy(errorRes = R.string.items_invalid) }
            return
        }
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                val written = gateway.mutate { core -> write(core, current) }
                written.transactionId?.let { applyAttachments(it, current) }
                written.expenseId?.let { postBudgetAlerts(it) }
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

    /**
     * Áp việc thêm / bỏ ảnh sau khi khoản đã lưu. Khoản đã lưu rồi nên lỗi ở một ảnh không làm hỏng việc lưu:
     * ảnh đó bị bỏ qua và các ảnh còn lại vẫn được xử lý.
     */
    private suspend fun applyAttachments(transactionId: Long, s: EntryFormState) {
        for (id in s.removedAttachmentIds) {
            runCatching { gateway.mutate { it.removeAttachment(id) } }.onSuccess { attachmentStore.delete(it) }
        }
        for (uri in s.newPhotos) {
            runCatching {
                val name = attachmentStore.import(Uri.parse(uri))
                try {
                    gateway.mutate { it.addAttachment(transactionId, name) }
                } catch (e: Exception) {
                    attachmentStore.delete(name)
                    throw e
                }
            }
        }
    }

    /** Báo nếu khoản chi vừa lưu làm ngân sách nào vượt qua mức mới. Lỗi ở bước này không làm hỏng việc lưu. */
    private suspend fun postBudgetAlerts(transactionId: Long) {
        val alerts = runCatching {
            gateway.query { it.budgetAlertsForTransaction(transactionId, DEFAULT_CYCLE_START_DAY) }
        }.getOrDefault(emptyList())
        if (alerts.isNotEmpty()) notices.post(Notice.BudgetAlerts(alerts))
    }

    /**
     * Ghi xuống lõi Rust (chạy ở luồng IO). Số tiền và phí được Rust đọc từ chuỗi người dùng gõ.
     * Trả về id khoản chi vừa lưu (để kiểm tra ngân sách); chuyển tiền và thu nhập thì trả `null`.
     */
    private fun write(core: uniffi.jwp_core.JwpCore, s: EntryFormState): Written {
        val accountId = s.effectiveAccountId ?: return Written()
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
            return Written()
        } else {
            val flow = s.flow ?: return Written()
            val input = TransactionInput(
                accountId = accountId,
                categoryId = s.effectiveCategoryId,
                kind = flow,
                amount = amount,
                title = s.title.trim(),
                note = note,
                occurredAt = s.whenMs,
            )
            val saved = when (request) {
                is EntryRequest.EditTransaction -> core.updateTransaction(request.id, input)
                else -> core.createTransaction(input)
            }
            core.setTransactionTags(saved.id, s.tagIds.toList())
            // Chỉ khoản chi mới có chi tiết mua hàng; đổi sang thu thì bỏ các món cũ
            core.setTransactionItems(saved.id, if (flow == Flow.EXPENSE) s.items.toLines(::parseAmount) else emptyList())
            val price = s.fuelPriceText.trim().takeIf { it.isNotEmpty() }?.let(::parseAmount)
            if (s.isFuel && price != null) {
                core.setFuelLog(
                    saved.id,
                    FuelInput(
                        pricePerLiter = price,
                        milliLiters = null,
                        odometerKm = s.fuelOdometerText.trim().takeIf { it.isNotEmpty() }?.toLongOrNull(),
                    ),
                )
            } else {
                core.clearFuelLog(saved.id)
            }
            return Written(transactionId = saved.id, expenseId = if (flow == Flow.EXPENSE) saved.id else null)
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
            attempt {
                gateway.mutate { core ->
                    when (request) {
                        is EntryRequest.EditTransaction -> core.deleteTransaction(request.id)
                        is EntryRequest.EditTransfer -> core.deleteTransfer(request.id)
                        is EntryRequest.New -> Unit
                    }
                }
                _state.update { it.copy(saving = false, done = true) }
            }.onFailure { e ->
                _state.update { it.copy(saving = false, confirmingDelete = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}

private fun Flow.toEntryKind(): EntryKind = if (this == Flow.INCOME) EntryKind.INCOME else EntryKind.EXPENSE
