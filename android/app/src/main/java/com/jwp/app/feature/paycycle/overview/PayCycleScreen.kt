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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.ui.components.form.SectionHeader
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

internal fun LazyListScope.cycleReady(state: PayCycleUiState.Ready, viewModel: PayCycleViewModel, actions: PayCycleActions) {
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
    // Ngày lương và hạn mức quyết định mọi con số bên dưới nên nằm ngay dưới tổng kết, gập sẵn
    item(key = "settings") {
        CollapsibleSection(stringResource(R.string.cycle_settings)) {
            Muted(stringResource(R.string.cycle_note))
            PayCycleSettingsCard(overview, onPayDay = viewModel::setPayDay, onLimit = viewModel::setLimit)
        }
    }

    // Kỳ tới nằm ngay dưới tổng kết: đây là chỗ người dùng xem "tháng sau phải chi bao nhiêu"
    if (state.outlook.isNotEmpty()) {
        item(key = "outlook-head") { SectionHeader(stringResource(R.string.cycle_outlook)) }
        item(key = "outlook") { OutlookCard(state.outlook) }
    }

    val (envelopes, bills) = overview.obligations.partition { it.source == ObligationSource.ENVELOPE }
    item(key = "bills-head") { SectionHeader(stringResource(R.string.cycle_bills)) }
    if (bills.isEmpty()) {
        item(key = "bills-empty") { Muted(stringResource(R.string.cycle_bills_empty)) }
    }
    // Việc còn phải làm lên trước (đã theo thứ tự hạn); khoản đã trả gập lại ở cuối để danh sách không dài
    val (done, todo) = bills.partition { it.paidAmount >= it.amount }
    itemsIndexed(todo, key = { index, item -> "bill-$index-${item.source}-${item.refId}" }) { _, item ->
        ObligationRow(item, onClick = billClick(item, actions))
    }
    if (done.isNotEmpty()) {
        item(key = "bills-done") {
            CollapsibleSection(stringResource(R.string.cycle_bills_done, done.size)) {
                done.forEach { ObligationRow(it, onClick = billClick(it, actions)) }
            }
        }
    }

    item(key = "envelopes-head") {
        SectionHeader(stringResource(R.string.cycle_envelopes)) {
            JwpTextButton(text = stringResource(R.string.cycle_envelope_add), onClick = { actions.onAddEnvelope(null) })
        }
    }
    if (envelopes.isEmpty()) {
        item(key = "envelopes-empty") { Muted(stringResource(R.string.cycle_envelopes_empty)) }
    }
    itemsIndexed(envelopes, key = { _, item -> "envelope-${item.refId}" }) { _, item ->
        ObligationRow(item, onClick = { actions.onEditEnvelope(item.refId) })
    }
    if (state.suggestions.isNotEmpty()) {
        item(key = "envelope-suggest") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.suggestions.forEach { suggestion ->
                    JwpChip(
                        text = stringResource(R.string.cycle_envelope_suggest, suggestion.name, moneyString(suggestion.amount)),
                        selected = false,
                        onClick = { actions.onAddEnvelope(suggestion) },
                    )
                }
            }
        }
    }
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
            val percent = next.committedPercent?.toInt()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    JwpText(text = isoRangeLabel(next.cycle.startDate, next.cycle.lastDate), style = JwpTheme.type.body)
                    percent?.let {
                        JwpText(
                            text = stringResource(if (next.overLimit) R.string.cycle_outlook_over else R.string.cycle_outlook_percent, it),
                            style = JwpTheme.type.caption,
                            color = if (next.overLimit) colors.expense else colors.textMuted,
                        )
                    }
                    // Kỳ sau còn bao nhiêu để tiêu: thu dự kiến trừ khoản bắt buộc
                    if (next.incomeBase > 0) {
                        val free = next.incomeBase - next.committed
                        JwpText(
                            text = stringResource(R.string.cycle_outlook_free, moneyString(next.incomeBase), moneyString(free)),
                            style = JwpTheme.type.caption,
                            color = if (free < 0) colors.expense else colors.textMuted,
                        )
                    }
                }
                JwpText(
                    text = moneyString(next.committed),
                    style = JwpTheme.type.bodyStrong,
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
