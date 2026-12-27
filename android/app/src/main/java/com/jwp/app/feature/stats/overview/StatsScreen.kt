package com.jwp.app.feature.stats.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.jwp.app.ui.components.button.JwpChip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.feature.budgets.progress.BudgetProgressCard
import com.jwp.app.feature.lookup.category.displayColorOrNull
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.chart.bars.MonthBar
import com.jwp.app.ui.components.chart.bars.MonthBarsChart
import com.jwp.app.ui.components.chart.donut.DonutChart
import com.jwp.app.ui.components.chart.donut.DonutSlice
import com.jwp.app.ui.components.chart.palette.chartColor
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.Transaction

/** Màn Phân tích: tổng thu chi của tháng, chi theo danh mục, xu hướng, khoản lớn, ngân sách. */
/** Lối vào các màn báo cáo từ tab Phân tích. */
private class ReportLinks(val onReport: () -> Unit, val onFlow: () -> Unit, val onWrapped: () -> Unit, val onAsk: () -> Unit, val onItems: () -> Unit)

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    onOpenBudgets: () -> Unit,
    onOpenBudget: (Long) -> Unit,
    onOpenReport: () -> Unit,
    onOpenFlow: () -> Unit,
    onOpenWrapped: () -> Unit,
    onOpenAsk: () -> Unit,
    onOpenItems: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        when (val current = state) {
            StatsUiState.Loading -> item(key = "loading") { LoadingState() }
            is StatsUiState.Failure -> item(key = "error") {
                ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
            }
            is StatsUiState.Ready -> ready(current, viewModel, onOpenBudgets, onOpenBudget, ReportLinks(onOpenReport, onOpenFlow, onOpenWrapped, onOpenAsk, onOpenItems))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.ready(
    state: StatsUiState.Ready,
    viewModel: StatsViewModel,
    onOpenBudgets: () -> Unit,
    onOpenBudget: (Long) -> Unit,
    links: ReportLinks,
) {
    item(key = "month", contentType = "month") {
        MonthSwitcher(
            label = stringResource(R.string.stats_month, state.month, state.year),
            canGoNext = state.canGoNext,
            onPrevious = viewModel::previousMonth,
            onNext = viewModel::nextMonth,
        )
    }
    item(key = "summary", contentType = "summary") { SummaryCard(state) }
    // Sức khoẻ tính theo hiện tại nên chỉ hiện ở tháng này
    if (state.monthsBack == 0) item(key = "health", contentType = "health") { HealthCard(state.health) }
    item(key = "reports", contentType = "reports") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpChip(text = stringResource(R.string.report_title), selected = false, onClick = links.onReport)
            JwpChip(text = stringResource(R.string.flow_chart_title), selected = false, onClick = links.onFlow)
            JwpChip(text = stringResource(R.string.wrapped_title), selected = false, onClick = links.onWrapped)
            JwpChip(text = stringResource(R.string.ask_title), selected = false, onClick = links.onAsk)
            JwpChip(text = stringResource(R.string.items_open), selected = false, onClick = links.onItems)
        }
    }

    item(key = "categories-head", contentType = "head") { SectionTitle(R.string.stats_by_category) }
    item(key = "categories", contentType = "categories") { CategoriesCard(state) }

    item(key = "series-head", contentType = "head") { SectionTitle(R.string.stats_last_months) }
    item(key = "series", contentType = "series") { SeriesCard(state) }

    if (state.topExpenses.isNotEmpty()) {
        item(key = "top-head", contentType = "head") { SectionTitle(R.string.stats_top_expenses) }
        item(key = "top", contentType = "top") { TopExpensesCard(state) }
    }

    item(key = "budgets-head", contentType = "head") {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            JwpText(text = stringResource(R.string.budgets_title), style = JwpTheme.type.heading)
            JwpTextButton(text = stringResource(R.string.budgets_manage), onClick = onOpenBudgets)
        }
    }
    if (state.budgets.isEmpty()) {
        item(key = "budgets-empty") { EmptyState(title = stringResource(R.string.budgets_empty)) }
    }
    items(count = state.budgets.size, key = { "budget-${state.budgets[it].budget.id}" }) { index ->
        val progress = state.budgets[index]
        BudgetProgressCard(progress, onClick = { onOpenBudget(progress.budget.id) })
    }
}

@Composable
private fun SectionTitle(titleRes: Int) {
    JwpText(
        text = stringResource(titleRes),
        style = JwpTheme.type.heading,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun SummaryCard(state: StatsUiState.Ready) {
    val colors = JwpTheme.colors
    JwpCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AmountColumn(R.string.flow_income, state.income, colors.income, Modifier.weight(1f))
                AmountColumn(R.string.flow_expense, state.expense, colors.expense, Modifier.weight(1f))
                AmountColumn(R.string.stats_balance, state.income - state.expense, colors.text, Modifier.weight(1f))
            }
            state.expenseChangePercent?.let { percent ->
                val up = percent > 0
                JwpText(
                    text = stringResource(
                        if (up) R.string.stats_vs_prev_up else R.string.stats_vs_prev_down,
                        kotlin.math.abs(percent),
                    ),
                    style = JwpTheme.type.caption,
                    color = if (up) colors.expense else colors.income,
                )
            }
        }
    }
}

@Composable
private fun AmountColumn(labelRes: Int, amount: Long, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        JwpText(text = stringResource(labelRes), style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        MoneyText(amount = amount, style = JwpTheme.type.bodyStrong, color = color, compact = true)
    }
}

@Composable
private fun CategoriesCard(state: StatsUiState.Ready) {
    val colors = JwpTheme.colors
    if (state.categories.isEmpty()) {
        EmptyState(title = stringResource(R.string.stats_empty))
        return
    }
    val shown = state.categories.mapIndexed { index, share ->
        val category = share.categoryId?.let(state.lookups.categories::get)
        share to (category?.displayColorOrNull() ?: chartColor(index))
    }
    JwpCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                DonutChart(
                    slices = shown.map { (share, color) -> DonutSlice(share.amount, color) },
                    trackColor = colors.surfaceAlt,
                )
                MoneyText(amount = state.expense, style = JwpTheme.type.bodyStrong, color = colors.text, compact = true)
            }
            shown.forEach { (share, color) ->
                val category = share.categoryId?.let(state.lookups.categories::get)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(12.dp).background(color, CircleShape))
                    JwpText(
                        text = category?.displayName() ?: stringResource(R.string.stats_no_category),
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    val percent = if (state.expense > 0) share.amount * 100 / state.expense else 0
                    JwpText(text = "$percent%", style = JwpTheme.type.caption, color = colors.textMuted)
                    MoneyText(amount = share.amount, style = JwpTheme.type.bodyMedium, color = colors.text)
                }
            }
        }
    }
}

@Composable
private fun SeriesCard(state: StatsUiState.Ready) {
    val colors = JwpTheme.colors
    JwpCard {
        Box(Modifier.padding(16.dp)) {
            MonthBarsChart(
                bars = state.series.map { MonthBar(label = "${it.month}", income = it.income, expense = it.expense) },
                incomeColor = colors.income,
                expenseColor = colors.expense,
            )
        }
    }
}

@Composable
private fun TopExpensesCard(state: StatsUiState.Ready) {
    JwpCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            state.topExpenses.forEach { tx -> TopExpenseRow(tx, state) }
        }
    }
}

@Composable
private fun TopExpenseRow(tx: Transaction, state: StatsUiState.Ready) {
    val colors = JwpTheme.colors
    val category = tx.categoryId?.let(state.lookups.categories::get)
    val label = tx.title.ifBlank { category?.displayName().orEmpty() }
        .ifBlank { stringResource(R.string.stats_no_category) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        JwpText(text = label, maxLines = 1, modifier = Modifier.weight(1f))
        MoneyText(amount = tx.amount, style = JwpTheme.type.bodyStrong, color = colors.expense)
    }
}
