package com.jwp.app.feature.onboarding

import androidx.annotation.StringRes
import com.jwp.app.R
import uniffi.jwp_core.AccountInput
import uniffi.jwp_core.AccountKind

/** Ví gợi ý khi mới dùng app. `iconKey` là khoá trong bảng biểu tượng. */
enum class StarterWallet(@StringRes val nameRes: Int, val kind: AccountKind, val iconKey: String) {
    CASH(R.string.onboarding_wallet_cash, AccountKind.CASH, "cash"),
    BANK(R.string.onboarding_wallet_bank, AccountKind.BANK, "bank"),
    EWALLET(R.string.onboarding_wallet_ewallet, AccountKind.EWALLET, "wallet"),
}

/** Một ví người dùng đã chọn kèm số dư hiện tại họ gõ (chuỗi, đọc bằng lõi Rust). */
data class StarterChoice(val wallet: StarterWallet, val name: String, val balanceText: String)

/**
 * Dựng dữ liệu tạo ví từ lựa chọn. Tên rỗng bị bỏ; số dư trống là 0. Thuần để test được:
 * `parse` là hàm đọc số tiền (lõi Rust ở bản thật) nên test không cần thư viện native.
 */
fun buildStarterAccounts(choices: List<StarterChoice>, parse: (String) -> Long): List<AccountInput> =
    choices
        .filter { it.name.isNotBlank() }
        .map { choice ->
            AccountInput(
                name = choice.name.trim(),
                kind = choice.wallet.kind,
                initialBalance = choice.balanceText.trim().ifEmpty { null }?.let(parse) ?: 0L,
                color = null,
                includeInTotal = true,
                creditLimit = null,
                statementDay = null,
                dueDay = null,
                paymentAccountId = null,
                icon = choice.wallet.iconKey,
            )
        }
