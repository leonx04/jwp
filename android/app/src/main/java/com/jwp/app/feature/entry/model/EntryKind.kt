package com.jwp.app.feature.entry.model

import androidx.annotation.StringRes
import com.jwp.app.R

/** Loại khoản nhập: chi, thu hoặc chuyển tiền giữa hai ví. */
enum class EntryKind(@StringRes val labelRes: Int) {
    EXPENSE(R.string.flow_expense),
    INCOME(R.string.flow_income),
    TRANSFER(R.string.flow_transfer),
}
