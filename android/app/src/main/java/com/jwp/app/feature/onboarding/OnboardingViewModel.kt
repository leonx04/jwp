package com.jwp.app.feature.onboarding

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.R
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AppException
import uniffi.jwp_core.parseAmountSigned

/** Khoá cài đặt: đã qua màn chào mừng. */
internal const val ONBOARDED_KEY = "onboarded"

private const val ONBOARDED_VALUE = "1"

/** Cổng quyết định có hiện màn chào mừng không: chỉ với người chưa có ví nào và chưa từng qua màn này. */
data class OnboardingGate(val loaded: Boolean = false, val needed: Boolean = false)

class OnboardingGateViewModel(private val gateway: CoreGateway) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingGate())
    val state: StateFlow<OnboardingGate> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val needed = runCatching {
                gateway.query { core ->
                    val done = core.getSetting(ONBOARDED_KEY) == ONBOARDED_VALUE
                    val hasAccounts = core.listAccounts(includeArchived = true).isNotEmpty()
                    !done && !hasAccounts
                }
            }.getOrDefault(false)
            _state.value = OnboardingGate(loaded = true, needed = needed)
            // Người dùng cũ đã có ví: ghi nhớ để không bao giờ hỏi lại, kể cả khi sau này họ xoá hết ví
            if (!needed) runCatching { gateway.mutate(notify = false) { it.setSetting(ONBOARDED_KEY, ONBOARDED_VALUE) } }
        }
    }

    fun finish() {
        _state.update { it.copy(needed = false) }
        viewModelScope.launch {
            runCatching { gateway.mutate(notify = false) { it.setSetting(ONBOARDED_KEY, ONBOARDED_VALUE) } }
        }
    }
}

enum class OnboardingStep { WELCOME, WALLETS }

@Immutable
data class OnboardingState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val selected: Set<StarterWallet> = setOf(StarterWallet.CASH),
    val balances: Map<StarterWallet, String> = emptyMap(),
    val working: Boolean = false,
    @StringRes val errorRes: Int? = null,
)

class OnboardingViewModel(private val gateway: CoreGateway) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingState())
    val state: StateFlow<OnboardingState> = _state.asStateFlow()

    fun next() = _state.update { it.copy(step = OnboardingStep.WALLETS) }

    fun toggle(wallet: StarterWallet) = _state.update {
        it.copy(selected = if (wallet in it.selected) it.selected - wallet else it.selected + wallet, errorRes = null)
    }

    fun setBalance(wallet: StarterWallet, value: String) =
        _state.update { it.copy(balances = it.balances + (wallet to value), errorRes = null) }

    /** Tạo các ví đã chọn (tên lấy từ `names`, vì tên mặc định phụ thuộc ngôn ngữ) rồi gọi `onDone`. */
    fun create(names: Map<StarterWallet, String>, onDone: () -> Unit) {
        val s = _state.value
        if (s.working) return
        val choices = StarterWallet.entries
            .filter { it in s.selected }
            .map { StarterChoice(it, names[it].orEmpty(), s.balances[it].orEmpty()) }
        _state.update { it.copy(working = true, errorRes = null) }
        viewModelScope.launch {
            try {
                gateway.mutate { core ->
                    // Lõi Rust đọc số tiền gõ tay ("1.500.000", "2tr5"); lỗi thì ném InvalidInput và không ví nào được tạo
                    val inputs = buildStarterAccounts(choices, ::parseAmountSigned)
                    inputs.forEach(core::createAccount)
                }
                _state.update { it.copy(working = false) }
                onDone()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                _state.update { it.copy(working = false, errorRes = R.string.tx_invalid_amount) }
            } catch (e: Exception) {
                _state.update { it.copy(working = false, errorRes = e.errorMessageRes()) }
            }
        }
    }
}
