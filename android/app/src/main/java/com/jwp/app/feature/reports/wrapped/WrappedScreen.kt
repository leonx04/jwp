package com.jwp.app.feature.reports.wrapped

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.reports.common.AmountColumn
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import java.time.DayOfWeek
import java.time.format.TextStyle
import uniffi.jwp_core.Wrapped

/** Tổng kết kỳ ("Wrapped"): vài điểm nổi bật về cách bạn tiêu tiền trong kỳ đã chọn. */
@Composable
fun WrappedScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "wrapped") { WrappedViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.wrapped_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "periods") {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WrappedPeriod.entries.forEach { option ->
                        JwpChip(
                            text = stringResource(option.labelRes),
                            selected = period == option,
                            onClick = { viewModel.select(option) },
                        )
                    }
                }
            }
            when (val current = state) {
                WrappedUiState.Loading -> item(key = "loading") { LoadingState() }
                is WrappedUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is WrappedUiState.Ready -> ready(current)
            }
        }
    }
}

private fun LazyListScope.ready(state: WrappedUiState.Ready) {
    val w = state.wrapped
    if (w.transactionCount == 0L) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.report_empty)) }
        return
    }
    item(key = "hero") { HeroCard(w) }
    w.topCategory?.let { top ->
        item(key = "top-category") {
            val category = top.categoryId?.let(state.lookups.categories::get)
            Highlight(
                label = stringResource(R.string.wrapped_top_category),
                title = category?.displayName() ?: stringResource(R.string.stats_no_category),
                amount = top.amount,
                caption = stringResource(R.string.wrapped_times, top.count.toInt()),
            )
        }
    }
    w.biggestExpense?.let { tx ->
        item(key = "biggest-expense") {
            val category = tx.categoryId?.let(state.lookups.categories::get)
            Highlight(
                label = stringResource(R.string.wrapped_biggest_expense),
                title = tx.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.stats_no_category) },
                amount = tx.amount,
                caption = LocalDateFormatter.current.dateTime(tx.occurredAt),
            )
        }
    }
    w.biggestDay?.let { day ->
        item(key = "biggest-day") {
            val date = parseIso(day.date)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
            Highlight(label = stringResource(R.string.wrapped_biggest_day), title = date, amount = day.amount)
        }
    }
    w.busiestWeekday?.let { busy ->
        item(key = "weekday") {
            val name = DayOfWeek.of(busy.weekday.toInt() + 1).getDisplayName(TextStyle.FULL, androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
            Highlight(label = stringResource(R.string.wrapped_busiest_weekday), title = name, amount = busy.amount)
        }
    }
    w.topTitle?.let { top ->
        item(key = "top-title") {
            Highlight(
                label = stringResource(R.string.wrapped_top_title),
                title = top.title,
                amount = top.amount,
                caption = stringResource(R.string.wrapped_times, top.count.toInt()),
            )
        }
    }
    if (w.longestNoSpendStreak > 0) {
        item(key = "streak") {
            Highlight(
                label = stringResource(R.string.wrapped_streak),
                title = stringResource(R.string.wrapped_days, w.longestNoSpendStreak.toInt()),
            )
        }
    }
}

@Composable
private fun HeroCard(w: Wrapped) {
    val colors = JwpTheme.colors
    ReportCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AmountColumn(R.string.flow_income, w.income, colors.income, Modifier.weight(1f))
            AmountColumn(R.string.flow_expense, w.expense, colors.expense, Modifier.weight(1f))
            AmountColumn(R.string.stats_balance, w.net, colors.text, Modifier.weight(1f))
        }
        w.savingsRate?.let { rate ->
            JwpText(
                text = stringResource(R.string.report_savings_rate, rate.toInt()),
                style = JwpTheme.type.bodyMedium,
                color = if (rate >= 0) colors.income else colors.expense,
            )
        }
        JwpText(
            text = stringResource(R.string.wrapped_summary_line, w.transactionCount.toInt(), w.spendDays.toInt()),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            JwpText(text = stringResource(R.string.report_daily_average), style = JwpTheme.type.caption, color = colors.textMuted)
            MoneyText(amount = w.dailyAverage, style = JwpTheme.type.caption, color = colors.text)
        }
    }
}

/** Một điểm nổi bật: nhãn nhỏ, tiêu đề lớn, số tiền và chú thích (nếu có). */
@Composable
private fun Highlight(label: String, title: String, amount: Long? = null, caption: String? = null) {
    val colors = JwpTheme.colors
    ReportCard {
        JwpText(text = label, style = JwpTheme.type.caption, color = colors.textMuted)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            JwpText(text = title, style = JwpTheme.type.title, maxLines = 2)
            if (amount != null) MoneyText(amount = amount, style = JwpTheme.type.bodyStrong, color = colors.expense)
            if (caption != null) JwpText(text = caption, style = JwpTheme.type.caption, color = colors.textMuted)
        }
    }
}
