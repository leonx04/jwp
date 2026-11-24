package com.jwp.app.feature.plan.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.daysFromToday
import com.jwp.app.core.time.parseIso
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.feature.plan.schedule.SchedulePrefill
import com.jwp.app.feature.reminders.permission.AskNotificationPermissionOnce
import com.jwp.app.feature.plan.schedule.labelRes
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpTextButton
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneySign
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.state.EmptyState
import com.jwp.app.ui.components.state.ErrorState
import com.jwp.app.ui.components.state.LoadingState
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.CreditStatus
import uniffi.jwp_core.Flow
import uniffi.jwp_core.ItemState
import uniffi.jwp_core.RecurringSuggestion
import uniffi.jwp_core.Schedule
import uniffi.jwp_core.ScheduledItem

/** Màn Kế hoạch: dòng tiền, các kỳ sắp tới / quá hạn, lịch định kỳ, gợi ý từ lịch sử. */
@Composable
fun PlanScreen(
    onBack: () -> Unit,
    onOpenItem: (scheduleId: Long, dueDate: String) -> Unit,
    onOpenSchedule: (Long) -> Unit,
    onAddSchedule: (SchedulePrefill?) -> Unit,
) {
    val viewModel = appViewModel(key = "plan") { PlanViewModel(it.gateway, it.changes) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    AskNotificationPermissionOnce()

    OverlayScaffold(title = stringResource(R.string.plan_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            when (val current = state) {
                PlanUiState.Loading -> item(key = "loading") { LoadingState() }
                is PlanUiState.Failure -> item(key = "error") {
                    ErrorState(messageRes = current.messageRes, onRetry = viewModel::retry)
                }
                is PlanUiState.Ready -> ready(current, onOpenItem, onOpenSchedule, onAddSchedule)
            }
        }
    }
}

private fun LazyListScope.ready(
    state: PlanUiState.Ready,
    onOpenItem: (Long, String) -> Unit,
    onOpenSchedule: (Long) -> Unit,
    onAddSchedule: (SchedulePrefill?) -> Unit,
) {
    item(key = "forecast", contentType = "forecast") { ForecastCard(state) }

    if (state.overdue.isNotEmpty()) {
        item(key = "overdue-head", contentType = "head") { Heading(R.string.plan_overdue, danger = true) }
        items(state.overdue, key = { "o-${it.scheduleId}-${it.dueDate}" }, contentType = { "item" }) { item ->
            ItemRow(item, state.lookups) { onOpenItem(item.scheduleId, item.dueDate) }
        }
    }

    item(key = "upcoming-head", contentType = "head") { Heading(R.string.plan_upcoming) }
    if (state.upcoming.isEmpty()) {
        item(key = "upcoming-empty") { EmptyState(title = stringResource(R.string.plan_no_upcoming)) }
    }
    items(state.upcoming, key = { "u-${it.scheduleId}-${it.dueDate}" }, contentType = { "item" }) { item ->
        ItemRow(item, state.lookups) { onOpenItem(item.scheduleId, item.dueDate) }
    }

    if (state.recent.isNotEmpty()) {
        item(key = "recent-head", contentType = "head") { Heading(R.string.plan_recent) }
        items(state.recent, key = { "r-${it.scheduleId}-${it.dueDate}" }, contentType = { "recent" }) { item ->
            DoneRow(item, state.lookups) { onOpenItem(item.scheduleId, item.dueDate) }
        }
    }

    if (state.credits.isNotEmpty()) {
        item(key = "credit-head", contentType = "head") { Heading(R.string.plan_credit) }
        items(state.credits, key = { "cr-${it.accountId}" }, contentType = { "credit" }) { credit -> CreditRow(credit) }
    }

    if (state.suggestions.isNotEmpty()) {
        item(key = "suggest-head", contentType = "head") { Heading(R.string.plan_suggestions) }
        items(state.suggestions, key = { "s-${it.title}-${it.accountId}-${it.flow}" }, contentType = { "suggestion" }) { s ->
            SuggestionRow(s) {
                onAddSchedule(
                    SchedulePrefill(
                        title = s.title,
                        flow = s.flow,
                        amount = s.amount,
                        accountId = s.accountId,
                        categoryId = s.categoryId,
                        dayOfMonth = s.dayOfMonth.toInt(),
                    ),
                )
            }
        }
    }

    item(key = "schedules-head", contentType = "head") { Heading(R.string.plan_schedules) }
    if (state.schedules.isEmpty()) {
        item(key = "schedules-empty") { EmptyState(title = stringResource(R.string.plan_no_schedules)) }
    }
    items(state.schedules, key = { "sc-${it.id}" }, contentType = { "schedule" }) { schedule ->
        ScheduleRow(schedule) { onOpenSchedule(schedule.id) }
    }
    item(key = "add") {
        JwpButton(
            text = stringResource(R.string.plan_add),
            onClick = { onAddSchedule(null) },
            kind = ButtonKind.TONAL,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Heading(titleRes: Int, danger: Boolean = false) {
    JwpText(
        text = stringResource(titleRes),
        style = JwpTheme.type.heading,
        color = if (danger) JwpTheme.colors.expense else JwpTheme.colors.text,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

@Composable
private fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    val base = modifier
        .fillMaxWidth()
        .background(JwpTheme.colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
    Row(
        modifier = (if (onClick != null) base.clickable(role = Role.Button, onClick = onClick) else base)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun ForecastCard(state: PlanUiState.Ready) {
    val colors = JwpTheme.colors
    val forecast = state.forecast
    val negative = forecast.firstNegativeDate?.let(::parseIso)
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        JwpText(text = stringResource(R.string.plan_forecast), style = JwpTheme.type.caption, color = colors.textMuted)
        if (negative != null) {
            JwpText(
                text = stringResource(R.string.plan_forecast_negative, LocalDateFormatter.current.day(negative)),
                style = JwpTheme.type.bodyStrong,
                color = colors.expense,
            )
        } else {
            JwpText(
                text = stringResource(R.string.plan_forecast_ok, moneyString(forecast.lowestBalance)),
                style = JwpTheme.type.bodyStrong,
            )
        }
    }
}

@Composable
private fun ItemRow(item: ScheduledItem, lookups: Lookups, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val category = item.categoryId?.let(lookups.categories::get)
    val title = item.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
    val date = parseIso(item.date)
    val days = date?.let(::daysFromToday) ?: 0L
    val whenText = when {
        days == 0L -> stringResource(R.string.item_due_today)
        days > 0 -> stringResource(R.string.item_days_left, days.toInt())
        else -> stringResource(R.string.item_days_overdue, (-days).toInt())
    }
    val dateText = date?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    val estimate = if (item.isEstimate) " · " + stringResource(R.string.item_estimate_badge) else ""
    val isIncome = item.flow == Flow.INCOME
    Card(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(
                text = "$whenText · $dateText$estimate",
                style = JwpTheme.type.caption,
                color = if (days < 0) colors.expense else colors.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(
            amount = item.amount,
            sign = if (isIncome) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = if (isIncome) colors.income else colors.expense,
        )
    }
}

/** Kỳ sao kê của thẻ / ví trả sau: còn phải trả bao nhiêu, hạn nào. */
@Composable
private fun CreditRow(credit: CreditStatus) {
    val colors = JwpTheme.colors
    val days = credit.daysToDue
    val whenText = when {
        days == null -> ""
        days == 0L -> stringResource(R.string.item_due_today)
        days > 0 -> stringResource(R.string.item_days_left, days.toInt())
        else -> stringResource(R.string.item_days_overdue, (-days).toInt())
    }
    val dateText = credit.dueDate?.let(::parseIso)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    Card(onClick = {}) {
        Column(Modifier.weight(1f)) {
            JwpText(text = credit.accountName, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(
                text = listOf(whenText, dateText).filter { it.isNotEmpty() }.joinToString(" · "),
                style = JwpTheme.type.caption,
                color = if ((days ?: 0L) < 0) colors.expense else colors.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(amount = credit.remainingDue, sign = MoneySign.MINUS, style = JwpTheme.type.bodyStrong, color = colors.expense)
    }
}

/** Một kỳ đã trả / bỏ qua: tên, ngày, trạng thái; chạm để mở và hoàn tác. */
@Composable
private fun DoneRow(item: ScheduledItem, lookups: Lookups, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val category = item.categoryId?.let(lookups.categories::get)
    val title = item.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
    val dateText = parseIso(item.date)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    val status = stringResource(if (item.state == ItemState.PAID) R.string.item_state_paid else R.string.item_state_skipped)
    Card(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            JwpText(text = title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(text = "$status · $dateText", style = JwpTheme.type.caption, color = colors.textMuted, maxLines = 1)
        }
        MoneyText(
            amount = item.amount,
            sign = if (item.flow == Flow.INCOME) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = colors.textMuted,
        )
    }
}

@Composable
private fun SuggestionRow(suggestion: RecurringSuggestion, onCreate: () -> Unit) {
    Card {
        Column(Modifier.weight(1f)) {
            JwpText(text = suggestion.title, style = JwpTheme.type.bodyMedium, maxLines = 1)
            JwpText(
                text = stringResource(R.string.plan_suggestion_row, moneyString(suggestion.amount), suggestion.occurrences.toInt()),
                style = JwpTheme.type.caption,
                color = JwpTheme.colors.textMuted,
                maxLines = 1,
            )
        }
        JwpTextButton(text = stringResource(R.string.plan_suggestion_create), onClick = onCreate)
    }
}

@Composable
private fun ScheduleRow(schedule: Schedule, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val isIncome = schedule.flow == Flow.INCOME
    Card(onClick = onClick) {
        Column(Modifier.weight(1f)) {
            JwpText(
                text = schedule.title.ifBlank { stringResource(R.string.tx_uncategorized) },
                style = JwpTheme.type.bodyMedium,
                color = if (schedule.active) colors.text else colors.textMuted,
                maxLines = 1,
            )
            JwpText(
                text = stringResource(schedule.frequency.labelRes()) +
                    if (!schedule.active) " · " + stringResource(R.string.schedule_pause) else "",
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
        MoneyText(
            amount = schedule.amount,
            sign = if (isIncome) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = if (isIncome) colors.income else colors.expense,
        )
    }
}
