package com.jwp.app.feature.accounts.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.Account
import uniffi.jwp_core.AccountKind

/** Trạng thái form tạo / sửa ví. */
@Immutable
data class AccountFormState(
    /** Đang sửa ví có sẵn (chưa có thì là tạo mới). */
    val editing: Boolean = false,
    val name: String = "",
    val kind: AccountKind = AccountKind.CASH,
    /** Số dư ban đầu người dùng gõ (cho phép `-`, `k`, `tr`...); trống nghĩa là 0. */
    val balanceText: String = "",
    val includeInTotal: Boolean = true,
    /** Màu `#rrggbb`; `null` dùng màu chủ đạo. */
    val color: String? = null,
    /** Khoá biểu tượng; `null` dùng biểu tượng mặc định theo loại ví. */
    val icon: String? = null,
    // Chỉ hiện khi loại ví là thẻ tín dụng / trả sau
    val limitText: String = "",
    val statementDayText: String = "",
    val dueDayText: String = "",
    val paymentAccountId: Long? = null,
    /** Các ví khác để chọn làm ví thanh toán. */
    val otherAccounts: List<Account> = emptyList(),
    val archived: Boolean = false,
    val loading: Boolean = true,
    val saving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** `true` sau khi lưu xong; màn hình đóng form. */
    val done: Boolean = false,
) {
    val isCredit: Boolean get() = kind == AccountKind.CREDIT
}
