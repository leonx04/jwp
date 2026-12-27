package com.jwp.app.feature.debts.split

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.attempt
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.Person
import uniffi.jwp_core.SplitBillInput
import uniffi.jwp_core.SplitBillResult
import uniffi.jwp_core.parseAmount

/** Số người khác tối đa trong một hoá đơn (khớp với lõi). */
private const val MAX_PEOPLE = 20

/** Trạng thái form chia hoá đơn. */
@Immutable
data class SplitBillState(
    val totalText: String = "",
    val title: String = "",
    val accountId: Long? = null,
    val whenMs: Long = System.currentTimeMillis(),
    /** Những người khác cùng chia (không gồm mình), theo thứ tự thêm. */
    val people: List<String> = emptyList(),
    val nameDraft: String = "",
    val knownPeople: List<Person> = emptyList(),
    val accounts: List<Account> = emptyList(),
    /** Phần mỗi người do lõi tính; `null` khi chưa đủ dữ liệu. */
    val preview: SplitBillResult? = null,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    val canAddPerson: Boolean
        get() = nameDraft.isNotBlank() && people.size < MAX_PEOPLE &&
            people.none { it.equals(nameDraft.trim(), ignoreCase = true) }

    val canSave: Boolean
        get() = !saving && accountId != null && people.isNotEmpty() && preview != null
}

class SplitBillViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(SplitBillState())
    val state: StateFlow<SplitBillState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            attempt {
                val (people, accounts) = gateway.query { it.listPeople() to it.listAccounts(includeArchived = false) }
                _state.update { it.copy(knownPeople = people, accounts = accounts, accountId = accounts.firstOrNull()?.id) }
            }.onFailure { e -> _state.update { it.copy(errorRes = e.errorMessageRes()) } }
        }
    }

    fun setTotal(value: String) = change { it.copy(totalText = value) }
    fun setTitle(value: String) = _state.update { it.copy(title = value) }
    fun setAccount(id: Long?) = _state.update { it.copy(accountId = id) }
    fun setWhen(value: Long) = _state.update { it.copy(whenMs = value) }
    fun setNameDraft(value: String) = _state.update { it.copy(nameDraft = value, errorRes = null) }

    fun addPerson(name: String = _state.value.nameDraft) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        change { s ->
            if (s.people.size >= MAX_PEOPLE || s.people.any { it.equals(clean, ignoreCase = true) }) {
                s.copy(nameDraft = "")
            } else {
                s.copy(people = s.people + clean, nameDraft = "")
            }
        }
    }

    fun removePerson(name: String) = change { it.copy(people = it.people - name) }

    /** Đổi dữ liệu rồi hỏi lõi lại phần mỗi người (lõi là nơi duy nhất biết cách chia). */
    private fun change(update: (SplitBillState) -> SplitBillState) {
        _state.update { update(it).copy(errorRes = null) }
        refreshPreview()
    }

    private fun refreshPreview() {
        val s = _state.value
        viewModelScope.launch {
            val preview = runCatching {
                val total = parseAmount(s.totalText)
                gateway.query { it.previewSplit(total, s.people.size.toUInt()) }
            }.getOrNull()
            _state.update { if (it.totalText == s.totalText && it.people == s.people) it.copy(preview = preview) else it }
        }
    }

    fun save() {
        val s = _state.value
        val account = s.accountId ?: return
        if (!s.canSave) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            attempt {
                gateway.mutate { core ->
                    core.splitBill(
                        SplitBillInput(
                            title = s.title,
                            total = parseAmount(s.totalText),
                            accountId = account,
                            categoryId = null,
                            occurredAt = s.whenMs,
                            people = s.people,
                            dueDate = null,
                        ),
                    )
                }
                _state.update { it.copy(saving = false, done = true) }
            }.onFailure { e ->
                val res = if (e is AppException.InvalidInput) R.string.tx_invalid_amount else e.errorMessageRes()
                _state.update { it.copy(saving = false, errorRes = res) }
            }
        }
    }
}
