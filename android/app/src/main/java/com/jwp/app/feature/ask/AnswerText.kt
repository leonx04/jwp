package com.jwp.app.feature.ask

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jwp.app.R
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.ui.components.money.moneyString
import uniffi.jwp_core.Answer
import uniffi.jwp_core.AskKind
import uniffi.jwp_core.AskPeriod

/** Nhãn của khoảng thời gian trong câu trả lời ("Tháng này", "Tháng 10/2026"...). */
@Composable
fun periodLabel(period: AskPeriod): String = when (period) {
    AskPeriod.Today -> stringResource(R.string.ask_period_today)
    AskPeriod.Yesterday -> stringResource(R.string.ask_period_yesterday)
    AskPeriod.ThisWeek -> stringResource(R.string.ask_period_this_week)
    AskPeriod.LastWeek -> stringResource(R.string.ask_period_last_week)
    AskPeriod.ThisMonth -> stringResource(R.string.ask_period_this_month)
    AskPeriod.LastMonth -> stringResource(R.string.ask_period_last_month)
    AskPeriod.Last7Days -> stringResource(R.string.ask_period_last_7)
    AskPeriod.Last30Days -> stringResource(R.string.ask_period_last_30)
    AskPeriod.ThisYear -> stringResource(R.string.ask_period_this_year)
    AskPeriod.LastYear -> stringResource(R.string.ask_period_last_year)
    AskPeriod.AllTime -> stringResource(R.string.ask_period_all)
    is AskPeriod.SpecificMonth -> stringResource(R.string.stats_month, period.month.toInt(), period.year)
}

/**
 * Dựng câu trả lời từ dữ liệu có cấu trúc, theo ngôn ngữ đang dùng. Phần "cho <danh mục>", "bằng ví <ví>",
 * "cho “từ khoá”" chỉ thêm khi câu hỏi có nhắc tới.
 */
@Composable
fun answerSentence(answer: Answer, lookups: Lookups): String {
    val period = periodLabel(answer.period)
    val amount = answer.amount?.let { moneyString(it) }.orEmpty()
    val category = answer.categoryId?.let(lookups.categories::get)?.displayName()
    val account = answer.accountId?.let(lookups.accounts::get)?.name
    val detail = buildString {
        if (category != null) append(stringResource(R.string.ask_for_category, category))
        if (account != null && answer.kind != AskKind.BALANCE) append(stringResource(R.string.ask_for_wallet, account))
        answer.keyword?.let { append(stringResource(R.string.ask_for_keyword, it)) }
        if (answer.count > 0 && (answer.kind == AskKind.SPENT || answer.kind == AskKind.EARNED)) {
            append(stringResource(R.string.ask_count, answer.count.toInt()))
        }
    }
    return when (answer.kind) {
        AskKind.SPENT -> stringResource(R.string.ask_a_spent, period, amount, detail)
        AskKind.EARNED -> stringResource(R.string.ask_a_earned, period, amount, detail)
        AskKind.BIGGEST_EXPENSE -> {
            val top = answer.biggest
            if (top == null) {
                stringResource(R.string.ask_a_biggest_none, period.lowercase())
            } else {
                val title = top.title.ifBlank {
                    top.categoryId?.let(lookups.categories::get)?.displayName().orEmpty()
                }.ifBlank { stringResource(R.string.stats_no_category) }
                stringResource(R.string.ask_a_biggest, period.lowercase(), amount, title)
            }
        }
        AskKind.BALANCE -> if (account != null) {
            stringResource(R.string.ask_a_balance_wallet, account, amount)
        } else {
            stringResource(R.string.ask_a_balance_total, amount)
        }
        AskKind.SAFE_TO_SPEND -> if ((answer.amount ?: 0) >= 0) {
            stringResource(R.string.ask_a_safe, amount)
        } else {
            stringResource(R.string.ask_a_safe_over, moneyString(-(answer.amount ?: 0)))
        }
        AskKind.OWED_TO_ME -> stringResource(R.string.ask_a_owed, amount)
        AskKind.I_OWE -> stringResource(R.string.ask_a_iowe, amount)
        AskKind.NOT_UNDERSTOOD -> stringResource(R.string.ask_a_unknown)
    }
}
