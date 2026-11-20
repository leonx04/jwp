package com.jwp.app.feature.transactions.list

import androidx.annotation.StringRes
import com.jwp.app.R

/** Bộ lọc nhanh của danh sách giao dịch. */
enum class TimelineFilter(@StringRes val labelRes: Int) {
    ALL(R.string.flow_all),
    INCOME(R.string.flow_income),
    EXPENSE(R.string.flow_expense),
    TRANSFER(R.string.flow_transfer),
}

/** Số dòng tải mỗi lần ở danh sách giao dịch. */
const val PAGE_SIZE = 50
