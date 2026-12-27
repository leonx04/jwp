package com.jwp.app.feature.transactions.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.timeline.TimelineItem
import com.jwp.app.feature.timeline.TimelineSwipe
import com.jwp.app.feature.timeline.timelineSection
import com.jwp.app.feature.transactions.list.filter.FilterActions
import com.jwp.app.feature.transactions.list.filter.FilterPanel
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import java.time.YearMonth

/**
 * Danh sách giao dịch: chọn tháng, tìm kiếm, lọc nhanh theo loại, bộ lọc nâng cao thu gọn được,
 * dải tổng thu / chi của kỳ rồi đến danh sách theo ngày.
 */
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onOpenItem: (TimelineItem) -> Unit,
    onDuplicate: (TimelineItem) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val search by viewModel.search.collectAsStateWithLifecycle()
    val advanced by viewModel.advanced.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    var panelOpen by rememberSaveable { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val ready = state as? TransactionsUiState.Ready

    LazyColumn(
        contentPadding = rememberContentPadding(),
        verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
    ) {
        item(key = "period", contentType = "period") {
            val label = when (val p = period) {
                TimelinePeriod.All -> stringResource(R.string.tx_period_all)
                is TimelinePeriod.Month -> stringResource(R.string.stats_month, p.month.monthValue, p.month.year)
            }
            MonthSwitcher(
                label = label,
                canGoNext = period.canGoNext(YearMonth.now()),
                onPrevious = viewModel::previousMonth,
                onNext = viewModel::nextMonth,
                onLabelClick = viewModel::togglePeriodAll,
            )
        }
        if (ready != null) {
            item(key = "summary", contentType = "summary") { PeriodSummary(ready.income, ready.expense) }
        }
        if (searchOpen || search.isNotEmpty()) item(key = "search", contentType = "search") {
            JwpTextField(
                label = stringResource(R.string.tx_search_hint),
                value = search,
                onValueChange = viewModel::setSearch,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        item(key = "filters", contentType = "filters") {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimelineFilter.entries.forEach { option ->
                    JwpChip(
                        text = stringResource(option.labelRes),
                        selected = filter == option,
                        onClick = { viewModel.setFilter(option) },
                    )
                }
                JwpChip(
                    text = stringResource(R.string.tx_search_chip),
                    selected = searchOpen || search.isNotEmpty(),
                    onClick = { searchOpen = !searchOpen },
                )
                val count = advanced.activeCount
                JwpChip(
                    text = if (count > 0) stringResource(R.string.tx_filter_button_count, count) else stringResource(R.string.tx_filter_button),
                    selected = panelOpen || count > 0,
                    onClick = { panelOpen = !panelOpen },
                )
            }
        }
        if (ready != null) {
            item(key = "panel", contentType = "panel") {
                AnimatedVisibility(visible = panelOpen) {
                    FilterPanel(
                        filter = advanced,
                        lookups = ready.lookups,
                        tags = ready.tags,
                        actions = FilterActions(
                            onAccount = { viewModel.setAccount(it) },
                            onCategory = { viewModel.setCategory(it) },
                            onTag = { viewModel.setTag(it) },
                            onMinAmount = viewModel::setMinAmount,
                            onMaxAmount = viewModel::setMaxAmount,
                            onClear = viewModel::clearAdvanced,
                        ),
                    )
                }
            }
        }
        content(state, viewModel, onOpenItem, TimelineSwipe(onDuplicate, viewModel::delete))
    }
}

/** Dải tổng thu / chi / chênh lệch của khoảng thời gian đang xem. */
@Composable
private fun PeriodSummary(income: Long, expense: Long) {
    val colors = JwpTheme.colors
    JwpCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SummaryColumn(R.string.flow_income, income, colors.income, Modifier.weight(1f))
            SummaryColumn(R.string.flow_expense, expense, colors.expense, Modifier.weight(1f))
            SummaryColumn(R.string.stats_balance, income - expense, colors.text, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SummaryColumn(labelRes: Int, amount: Long, color: Color, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        JwpText(text = stringResource(labelRes), style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        MoneyText(amount = amount, style = JwpTheme.type.bodyStrong, color = color, compact = true)
    }
}

private fun LazyListScope.content(
    state: TransactionsUiState,
    viewModel: TransactionsViewModel,
    onOpenItem: (TimelineItem) -> Unit,
    swipe: TimelineSwipe,
) {
    when (state) {
        TransactionsUiState.Loading -> item(key = "loading") { LoadingState() }
        is TransactionsUiState.Failure -> item(key = "error") {
            ErrorState(messageRes = state.messageRes, onRetry = viewModel::retry)
        }
        is TransactionsUiState.Ready -> {
            if (state.groups.isEmpty()) {
                item(key = "empty") { EmptyState(title = stringResource(R.string.tx_empty)) }
            } else {
                timelineSection(groups = state.groups, lookups = state.lookups, onClick = onOpenItem, swipe = swipe)
                if (state.canLoadMore) {
                    item(key = "more") {
                        JwpButton(
                            text = stringResource(R.string.tx_load_more),
                            onClick = viewModel::loadMore,
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
