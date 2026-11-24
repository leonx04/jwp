package com.jwp.app.feature.reports.flow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.lookup.category.displayColorOrNull
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.reports.common.LegendRow
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.feature.reports.common.ReportHeading
import com.jwp.app.ui.components.chart.palette.chartColor
import com.jwp.app.ui.components.chart.sankey.SankeyChart
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.SankeyNodeKind

/** Màn "Dòng chảy đồng lương": biểu đồ Sankey nguồn thu → tổng → nơi tiêu, kèm chú giải. */
@Composable
fun SalaryFlowScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "salary-flow") { SalaryFlowViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.flow_chart_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                SalaryFlowUiState.Loading -> item(key = "loading") { LoadingState() }
                is SalaryFlowUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is SalaryFlowUiState.Ready -> ready(current, viewModel)
            }
        }
    }
}

private fun LazyListScope.ready(state: SalaryFlowUiState.Ready, viewModel: SalaryFlowViewModel) {
    item(key = "month") {
        MonthSwitcher(
            label = stringResource(R.string.stats_month, state.month, state.year),
            canGoNext = state.canGoNext,
            onPrevious = viewModel::previousMonth,
            onNext = viewModel::nextMonth,
        )
    }
    if (state.sankey.nodes.isEmpty()) {
        item(key = "empty") { EmptyState(title = stringResource(R.string.report_empty)) }
        return
    }
    item(key = "chart") {
        val colors = nodeColors(state)
        ReportCard { SankeyChart(sankey = state.sankey, colors = colors, modifier = Modifier) }
    }
    item(key = "legend-head") { ReportHeading(stringResource(R.string.flow_chart_legend)) }
    item(key = "legend") {
        val colors = nodeColors(state)
        ReportCard {
            state.sankey.nodes.forEachIndexed { index, node ->
                if (node.kind == SankeyNodeKind.TOTAL) return@forEachIndexed
                val percent = if (state.sankey.total > 0) (node.amount * PERCENT / state.sankey.total).toInt() else 0
                LegendRow(color = colors[index], name = nodeName(state, index), amount = node.amount, percent = percent)
            }
        }
    }
}

private const val PERCENT = 100

/** Màu từng nút: thu = xanh, chi theo màu danh mục, còn lại = màu chủ đạo, chi vượt thu = đỏ. */
@Composable
private fun nodeColors(state: SalaryFlowUiState.Ready): List<Color> {
    val theme = JwpTheme.colors
    return state.sankey.nodes.mapIndexed { index, node ->
        val category = node.categoryId?.let(state.lookups.categories::get)
        when (node.kind) {
            SankeyNodeKind.INCOME -> category?.displayColorOrNull() ?: theme.income
            SankeyNodeKind.EXPENSE -> category?.displayColorOrNull() ?: chartColor(index)
            SankeyNodeKind.TOTAL -> theme.textMuted
            SankeyNodeKind.SAVINGS -> theme.accent
            SankeyNodeKind.DEFICIT -> theme.expense
            SankeyNodeKind.OTHER -> theme.textMuted
        }
    }
}

@Composable
private fun nodeName(state: SalaryFlowUiState.Ready, index: Int): String {
    val node = state.sankey.nodes[index]
    val category = node.categoryId?.let(state.lookups.categories::get)
    return when (node.kind) {
        SankeyNodeKind.INCOME, SankeyNodeKind.EXPENSE -> category?.displayName() ?: stringResource(R.string.stats_no_category)
        SankeyNodeKind.SAVINGS -> stringResource(R.string.flow_chart_savings)
        SankeyNodeKind.DEFICIT -> stringResource(R.string.flow_chart_deficit)
        SankeyNodeKind.OTHER -> stringResource(R.string.flow_chart_other)
        SankeyNodeKind.TOTAL -> ""
    }
}
