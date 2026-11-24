package com.jwp.app.feature.fuel.stats

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.feature.reports.common.StatRow
import com.jwp.app.feature.reports.wrapped.WrappedPeriod
import com.jwp.app.ui.components.button.JwpChip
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
import java.util.Locale
import uniffi.jwp_core.FuelStats

/** Một lít = ngần này phần nghìn lít (đơn vị lõi Rust lưu). */
private const val MILLI = 1000.0

/** Màn thống kê đổ xăng theo kỳ đã chọn. */
@Composable
fun FuelStatsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "fuel-stats") { FuelStatsViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.fuel_stats_title), onBack = onBack) {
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
                FuelStatsUiState.Loading -> item(key = "loading") { LoadingState() }
                is FuelStatsUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is FuelStatsUiState.Ready -> item(key = "stats") { StatsCard(current.stats) }
            }
        }
    }
}

@Composable
private fun StatsCard(stats: FuelStats) {
    if (stats.fills == 0u) {
        EmptyState(title = stringResource(R.string.fuel_stats_empty))
        return
    }
    val colors = JwpTheme.colors
    ReportCard {
        StatRow(stringResource(R.string.fuel_stats_fills)) { JwpText(text = stats.fills.toString(), style = JwpTheme.type.bodyStrong) }
        StatRow(stringResource(R.string.fuel_stats_total)) {
            MoneyText(amount = stats.totalAmount, style = JwpTheme.type.bodyStrong, color = colors.expense)
        }
        if (stats.totalMilliLiters > 0) {
            StatRow(stringResource(R.string.fuel_stats_liters)) {
                JwpText(text = liters(stats.totalMilliLiters), style = JwpTheme.type.bodyStrong)
            }
        }
        stats.averagePrice?.let { price ->
            StatRow(stringResource(R.string.fuel_stats_avg_price)) {
                MoneyText(amount = price, style = JwpTheme.type.bodyStrong, color = colors.text)
            }
        }
        stats.distanceKm?.let { km ->
            StatRow(stringResource(R.string.fuel_stats_distance)) {
                JwpText(text = stringResource(R.string.fuel_stats_km, km), style = JwpTheme.type.bodyStrong)
            }
        }
        stats.costPer100km?.let { cost ->
            StatRow(stringResource(R.string.fuel_stats_cost_100)) {
                MoneyText(amount = cost, style = JwpTheme.type.bodyStrong, color = colors.text)
            }
        }
        stats.milliLitersPer100km?.let { milli ->
            StatRow(stringResource(R.string.fuel_stats_liters_100)) {
                JwpText(text = liters(milli), style = JwpTheme.type.bodyStrong)
            }
        }
    }
}

private fun liters(milli: Long): String = String.format(Locale.getDefault(), "%.2f l", milli / MILLI)
