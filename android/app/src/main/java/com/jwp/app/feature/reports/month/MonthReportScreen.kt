package com.jwp.app.feature.reports.month

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.feature.paycycle.format.cycleRangeLabel
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import java.time.YearMonth
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.reports.common.AmountColumn
import com.jwp.app.feature.reports.common.CategoryLegend
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.feature.reports.common.ReportHeading
import com.jwp.app.feature.reports.common.StatRow
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.MonthReport
import uniffi.jwp_core.Transaction

/** Báo cáo tháng: thu / chi, tỉ lệ tiết kiệm, so với tháng trước, thói quen chi tiêu và các khoản lớn. */
@Composable
fun MonthReportScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "month-report") { MonthReportViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.report_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                MonthReportUiState.Loading -> item(key = "loading") { LoadingState() }
                is MonthReportUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is MonthReportUiState.Ready -> ready(current, viewModel)
            }
        }
    }
}

private fun LazyListScope.ready(state: MonthReportUiState.Ready, viewModel: MonthReportViewModel) {
    val report = state.report
    item(key = "mode") {
        SegmentedControl(
            options = listOf(
                SegmentOption(false, stringResource(R.string.report_by_month)),
                SegmentOption(true, stringResource(R.string.report_by_cycle)),
            ),
            selected = state.byPayCycle,
            onSelect = viewModel::setByPayCycle,
        )
    }
    item(key = "month") {
        MonthSwitcher(
            label = if (state.byPayCycle) {
                cycleRangeLabel(YearMonth.of(report.year, report.month.toInt()), state.payDay)
            } else {
                stringResource(R.string.stats_month, report.month.toInt(), report.year)
            },
            canGoNext = state.canGoNext,
            onPrevious = viewModel::previousMonth,
            onNext = viewModel::nextMonth,
        )
    }
    if (report.transactionCount == 0L) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.report_empty)) }
        return
    }
    item(key = "summary") { SummaryCard(report) }
    item(key = "habits") { HabitsCard(report) }
    if (report.topCategories.isNotEmpty()) {
        item(key = "categories-head") { ReportHeading(stringResource(R.string.report_top_categories)) }
        item(key = "categories") {
            ReportCard { CategoryLegend(report.topCategories, state.lookups, report.expense) }
        }
    }
    if (report.bigExpenses.isNotEmpty()) {
        item(key = "big-head") { ReportHeading(stringResource(R.string.report_big_expenses)) }
        item(key = "big") {
            ReportCard { report.bigExpenses.forEach { BigExpenseRow(it, state) } }
        }
    }
}

@Composable
private fun SummaryCard(report: MonthReport) {
    val colors = JwpTheme.colors
    ReportCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AmountColumn(R.string.flow_income, report.income, colors.income, Modifier.weight(1f))
            AmountColumn(R.string.flow_expense, report.expense, colors.expense, Modifier.weight(1f))
            AmountColumn(R.string.stats_balance, report.balance, colors.text, Modifier.weight(1f))
        }
        report.savingsRate?.let { rate ->
            JwpText(
                text = stringResource(R.string.report_savings_rate, rate.toInt()),
                style = JwpTheme.type.bodyMedium,
                color = if (rate >= 0) colors.income else colors.expense,
            )
        }
        report.expenseChangePercent?.let { percent ->
            val up = percent > 0
            JwpText(
                text = stringResource(
                    if (up) R.string.stats_vs_prev_up else R.string.stats_vs_prev_down,
                    kotlin.math.abs(percent).toInt(),
                ),
                style = JwpTheme.type.caption,
                color = if (up) colors.expense else colors.income,
            )
        }
    }
}

@Composable
private fun HabitsCard(report: MonthReport) {
    val colors = JwpTheme.colors
    ReportCard {
        StatRow(stringResource(R.string.report_daily_average)) {
            MoneyText(amount = report.dailyAverage, style = JwpTheme.type.bodyStrong, color = colors.text)
        }
        StatRow(stringResource(R.string.report_spend_days)) {
            JwpText(text = report.spendDays.toString(), style = JwpTheme.type.bodyStrong)
        }
        StatRow(stringResource(R.string.report_tx_count)) {
            JwpText(text = report.transactionCount.toString(), style = JwpTheme.type.bodyStrong)
        }
        report.biggestDay?.let { day ->
            val date = parseIso(day.date)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
            StatRow(stringResource(R.string.report_biggest_day, date)) {
                MoneyText(amount = day.amount, style = JwpTheme.type.bodyStrong, color = colors.expense)
            }
        }
    }
}

@Composable
private fun BigExpenseRow(tx: Transaction, state: MonthReportUiState.Ready) {
    val category = tx.categoryId?.let(state.lookups.categories::get)
    val label = tx.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.stats_no_category) }
    StatRow(label) { MoneyText(amount = tx.amount, style = JwpTheme.type.bodyStrong, color = JwpTheme.colors.expense) }
}
