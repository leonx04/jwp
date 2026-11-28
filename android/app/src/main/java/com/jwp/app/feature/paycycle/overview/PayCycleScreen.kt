package com.jwp.app.feature.paycycle.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.paycycle.format.isoRangeLabel
import com.jwp.app.feature.paycycle.settings.PayCycleSettingsCard
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.feature.reports.common.ReportHeading
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.monthswitcher.MonthSwitcher
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.CycleOverview
import uniffi.jwp_core.EnvelopeSuggestion
import uniffi.jwp_core.Obligation
import uniffi.jwp_core.ObligationSource

/** Việc màn Kỳ lương nhờ khung app làm. */
class PayCycleActions(
    val onAddEnvelope: (EnvelopeSuggestion?) -> Unit,
    val onEditEnvelope: (Long) -> Unit,
    val onOpenDebt: (Long) -> Unit,
    val onOpenPlan: () -> Unit,
)

/**
 * Kỳ lương: phép trừ từ lương đến tiền còn tiêu tự do, các khoản bắt buộc và phong bì của kỳ, nghĩa vụ vài kỳ
 * tới, và cài đặt ngày lương.
 */
@Composable
fun PayCycleScreen(onBack: () -> Unit, actions: PayCycleActions) {
    val viewModel = appViewModel(key = "pay-cycle") { PayCycleViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    OverlayScaffold(title = stringResource(R.string.cycle_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                PayCycleUiState.Loading -> item(key = "loading") { LoadingState() }
                is PayCycleUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is PayCycleUiState.Ready -> ready(current, viewModel, actions)
            }
        }
    }
}

private fun LazyListScope.ready(state: PayCycleUiState.Ready, viewModel: PayCycleViewModel, actions: PayCycleActions) {
    val overview = state.overview
    item(key = "switcher") {
        MonthSwitcher(
            label = isoRangeLabel(overview.cycle.startDate, overview.cycle.lastDate),
            canGoNext = true,
            onPrevious = viewModel::previous,
            onNext = viewModel::next,
        )
    }
    item(key = "summary") { CycleSummaryCard(overview) }

    val (envelopes, bills) = overview.obligations.partition { it.source == ObligationSource.ENVELOPE }
    item(key = "bills-head") { ReportHeading(stringResource(R.string.cycle_bills)) }
    if (bills.isEmpty()) {
        item(key = "bills-empty") { Muted(stringResource(R.string.cycle_bills_empty)) }
    }
    itemsIndexed(bills, key = { index, item -> "bill-$index-${item.source}-${item.refId}" }) { _, item ->
        ObligationRow(item, onClick = billClick(item, actions))
    }

    item(key = "envelopes-head") { ReportHeading(stringResource(R.string.cycle_envelopes)) }
    if (envelopes.isEmpty()) {
        item(key = "envelopes-empty") { Muted(stringResource(R.string.cycle_envelopes_empty)) }
    }
    itemsIndexed(envelopes, key = { _, item -> "envelope-${item.refId}" }) { _, item ->
        ObligationRow(item, onClick = { actions.onEditEnvelope(item.refId) })
    }
    itemsIndexed(state.suggestions, key = { _, item -> "suggest-${item.categoryId}" }) { _, suggestion ->
        JwpButton(
            text = stringResource(R.string.cycle_envelope_suggest, suggestion.name, moneyString(suggestion.amount)),
            onClick = { actions.onAddEnvelope(suggestion) },
            kind = ButtonKind.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item(key = "envelope-add") {
        JwpButton(
            text = stringResource(R.string.cycle_envelope_add),
            onClick = { actions.onAddEnvelope(null) },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    if (state.outlook.isNotEmpty()) {
        item(key = "outlook-head") { ReportHeading(stringResource(R.string.cycle_outlook)) }
        item(key = "outlook") { OutlookCard(state.outlook) }
    }
    item(key = "settings-head") { ReportHeading(stringResource(R.string.cycle_settings)) }
    item(key = "settings") { PayCycleSettingsCard(overview, onPayDay = viewModel::setPayDay, onLimit = viewModel::setLimit) }
    item(key = "note") { Muted(stringResource(R.string.cycle_note)) }
}

/** Chạm khoản nợ / kỳ góp mở chi tiết nợ; khoản từ lịch mở Kế hoạch. */
private fun billClick(item: Obligation, actions: PayCycleActions): (() -> Unit)? = when (item.source) {
    ObligationSource.SCHEDULE -> actions.onOpenPlan
    ObligationSource.INSTALLMENT, ObligationSource.DEBT_DUE -> ({ actions.onOpenDebt(item.refId) })
    ObligationSource.STATEMENT, ObligationSource.ENVELOPE -> null
}

@Composable
private fun OutlookCard(outlook: List<CycleOverview>) {
    val colors = JwpTheme.colors
    ReportCard {
        outlook.forEach { next ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                JwpText(
                    text = isoRangeLabel(next.cycle.startDate, next.cycle.lastDate),
                    style = JwpTheme.type.body,
                    modifier = Modifier.weight(1f),
                )
                val percent = next.committedPercent?.toInt()
                JwpText(
                    text = moneyString(next.committed) + (percent?.let { " · $it%" } ?: ""),
                    style = JwpTheme.type.bodyMedium,
                    color = if (next.overLimit) colors.expense else colors.text,
                )
            }
        }
    }
}

@Composable
private fun Muted(text: String) {
    JwpText(text = text, style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
}
