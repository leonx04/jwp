package com.jwp.app.feature.debts.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.toIso
import com.jwp.app.core.time.todayVn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.Account
import uniffi.jwp_core.AppException
import uniffi.jwp_core.DebtDirection
import uniffi.jwp_core.DebtInput
import uniffi.jwp_core.Person
import uniffi.jwp_core.parseAmount

/** Số ngày mặc định từ hôm nay đến hạn trả khi người dùng bật "đặt hạn trả". */
private const val DEFAULT_DUE_DAYS = 30L

/** Trạng thái form thêm khoản nợ. */
@Immutable
data class DebtFormState(
    val direction: DebtDirection = DebtDirection.LENT,
    val personName: String = "",
    val amountText: String = "",
    val title: String = "",
    val whenMs: Long = System.currentTimeMillis(),
    /** Có đặt hạn trả hay không. */
    val hasDue: Boolean = false,
    val dueDate: String = todayVn().plusDays(DEFAULT_DUE_DAYS).toIso(),
    val accountId: Long? = null,
    val people: List<Person> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
)

class DebtFormViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(DebtFormState())
    val state: StateFlow<DebtFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val (people, accounts) = gateway.query { it.listPeople() to it.listAccounts(includeArchived = false) }
                _state.update { it.copy(people = people, accounts = accounts, loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, errorRes = e.errorMessageRes()) }
            }
        }
    }

    fun setDirection(value: DebtDirection) = _state.update { it.copy(direction = value) }
    fun setPerson(value: String) = _state.update { it.copy(personName = value, errorRes = null) }
    fun setAmount(value: String) = _state.update { it.copy(amountText = value, errorRes = null) }
    fun setTitle(value: String) = _state.update { it.copy(title = value) }
    fun setWhen(value: Long) = _state.update { it.copy(whenMs = value) }
    fun setHasDue(value: Boolean) = _state.update { it.copy(hasDue = value) }
    fun setDueDate(value: String) = _state.update { it.copy(dueDate = value) }
    fun setAccount(id: Long?) = _state.update { it.copy(accountId = id) }

    fun save() {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    core.createDebt(
                        DebtInput(
                            personName = s.personName,
                            direction = s.direction,
                            amount = parseAmount(s.amountText),
                            title = s.title,
                            occurredAt = s.whenMs,
                            dueDate = if (s.hasDue) s.dueDate else null,
                            note = null,
                            accountId = s.accountId,
                        ),
                    )
                }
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
}
