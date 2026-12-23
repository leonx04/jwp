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
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.ui.components.form.ListRow
import com.jwp.app.ui.components.form.SectionHeader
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

/** Một khoản phải trả / nhận: kỳ của lịch hoặc kỳ sao kê của thẻ trả sau. Cùng một dòng, cùng một cách chạm. */
private sealed interface Due {
    val date: String
    val key: String
    val amount: Long

    data class Scheduled(val item: ScheduledItem) : Due {
        override val date get() = item.date
        override val key get() = "s-${item.scheduleId}-${item.date}"
        override val amount get() = item.amount
    }

    data class Credit(val credit: CreditStatus) : Due {
        override val date get() = credit.dueDate.orEmpty()
        override val key get() = "c-${credit.accountId}"
        override val amount get() = credit.remainingDue
    }
}

/** Số ngày của nhóm "Tuần này". */
private const val WEEK_DAYS = 7L

internal fun LazyListScope.planReady(
    state: PlanUiState.Ready,
    onOpenItem: (Long, String) -> Unit,
    onOpenCredit: (Long) -> Unit,
    onOpenSchedule: (Long) -> Unit,
    onAddSchedule: (SchedulePrefill?) -> Unit,
) {
    val all = (state.overdue + state.upcoming).map<ScheduledItem, Due> { Due.Scheduled(it) } +
        state.credits.map { Due.Credit(it) }
    val sorted = all.sortedBy { it.date }
    val late = sorted.filter { (parseIso(it.date)?.let(::daysFromToday) ?: 0L) < 0 }
    val week = sorted.filter { (parseIso(it.date)?.let(::daysFromToday) ?: 0L) in 0..WEEK_DAYS }
    val later = sorted.filter { (parseIso(it.date)?.let(::daysFromToday) ?: 0L) > WEEK_DAYS }
    val open: (Due) -> Unit = {
        when (it) {
            is Due.Scheduled -> onOpenItem(it.item.scheduleId, it.item.date)
            is Due.Credit -> onOpenCredit(it.credit.accountId)
        }
    }

    item(key = "summary", contentType = "summary") { DueSummary(state, sorted) }

    dueGroup("late", R.string.plan_overdue, late, state, danger = true, onOpen = open)
    dueGroup("week", R.string.plan_this_week, week, state, onOpen = open)
    dueGroup("later", R.string.plan_later, later, state, onOpen = open)
    if (sorted.isEmpty()) {
        item(key = "upcoming-empty") { EmptyState(title = stringResource(R.string.plan_no_upcoming)) }
    }

    if (state.recent.isNotEmpty()) {
        item(key = "recent", contentType = "collapsible") {
            CollapsibleSection(stringResource(R.string.plan_recent_count, state.recent.size)) {
                state.recent.forEach { item -> DoneRow(item, state.lookups) { onOpenItem(item.scheduleId, item.dueDate) } }
            }
        }
    }

    if (state.suggestions.isNotEmpty()) {
        item(key = "suggestions", contentType = "collapsible") {
            CollapsibleSection(stringResource(R.string.plan_suggestions_count, state.suggestions.size)) {
                state.suggestions.forEach { s ->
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
        }
    }

    item(key = "schedules-head", contentType = "head") {
        SectionHeader(stringResource(R.string.plan_schedules)) {
            JwpTextButton(text = stringResource(R.string.plan_add), onClick = { onAddSchedule(null) })
        }
    }
    if (state.schedules.isEmpty()) {
        item(key = "schedules-empty") { EmptyState(title = stringResource(R.string.plan_no_schedules)) }
    }
    items(state.schedules, key = { "sc-${it.id}" }, contentType = { "schedule" }) { schedule ->
        ScheduleRow(schedule) { onOpenSchedule(schedule.id) }
    }
}

private fun LazyListScope.dueGroup(
    id: String,
    titleRes: Int,
    list: List<Due>,
    state: PlanUiState.Ready,
    danger: Boolean = false,
    onOpen: (Due) -> Unit,
) {
    if (list.isEmpty()) return
    item(key = "$id-head", contentType = "head") { SectionHeader(stringResource(titleRes), danger = danger) }
    items(list, key = { "$id-${it.key}" }, contentType = { "due" }) { due -> DueRow(due, state.lookups) { onOpen(due) } }
}

/** Tổng cần trả trong tầm nhìn và cảnh báo âm tiền (chỉ hiện đỏ khi có nguy cơ). */
@Composable
private fun DueSummary(state: PlanUiState.Ready, dues: List<Due>) {
    val colors = JwpTheme.colors
    val negative = state.forecast.firstNegativeDate?.let(::parseIso)
    val total = dues.sumOf { due ->
        when (due) {
            is Due.Scheduled -> if (due.item.flow == Flow.INCOME) 0L else due.amount
            is Due.Credit -> due.amount
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        JwpText(
            text = stringResource(R.string.plan_total_due, PLAN_HORIZON_DAYS),
            style = JwpTheme.type.caption,
            color = colors.textMuted,
        )
        MoneyText(amount = total, style = JwpTheme.type.title, color = colors.expense)
        if (negative != null) {
            JwpText(
                text = stringResource(R.string.plan_forecast_negative, LocalDateFormatter.current.day(negative)),
                style = JwpTheme.type.bodyStrong,
                color = colors.expense,
            )
        }
    }
}

/** Một khoản phải trả: lịch hoặc sao kê trả sau. */
@Composable
private fun DueRow(due: Due, lookups: Lookups, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val date = parseIso(due.date)
    val days = date?.let(::daysFromToday) ?: 0L
    val whenText = when {
        days == 0L -> stringResource(R.string.item_due_today)
        days > 0 -> stringResource(R.string.item_days_left, days.toInt())
        else -> stringResource(R.string.item_days_overdue, (-days).toInt())
    }
    val dateText = date?.let { shortDayLabel(it) }.orEmpty()
    when (due) {
        is Due.Scheduled -> {
            val item = due.item
            val category = item.categoryId?.let(lookups.categories::get)
            val title = item.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
            val tag = if (item.isEstimate) " · " + stringResource(R.string.item_estimate_badge) else ""
            val isIncome = item.flow == Flow.INCOME
            ListRow(title = title, subtitle = "$whenText · $dateText$tag", subtitleDanger = days < 0, onClick = onClick) {
                MoneyText(
                    amount = item.amount,
                    sign = if (isIncome) MoneySign.PLUS else MoneySign.MINUS,
                    style = JwpTheme.type.bodyStrong,
                    color = if (isIncome) colors.income else colors.expense,
                )
            }
        }
        is Due.Credit -> ListRow(
            title = stringResource(R.string.plan_credit_row, due.credit.accountName),
            subtitle = "$whenText · $dateText",
            subtitleDanger = days < 0,
            onClick = onClick,
        ) {
            MoneyText(amount = due.amount, sign = MoneySign.MINUS, style = JwpTheme.type.bodyStrong, color = colors.expense)
        }
    }
}

/** Một kỳ đã trả / bỏ qua: tên, ngày, trạng thái; chạm để mở và hoàn tác. */
@Composable
private fun DoneRow(item: ScheduledItem, lookups: Lookups, onClick: () -> Unit) {
    val category = item.categoryId?.let(lookups.categories::get)
    val title = item.title.ifBlank { category?.displayName().orEmpty() }.ifBlank { stringResource(R.string.tx_uncategorized) }
    val dateText = parseIso(item.date)?.let { shortDayLabel(it) }.orEmpty()
    val status = stringResource(if (item.state == ItemState.PAID) R.string.item_state_paid else R.string.item_state_skipped)
    ListRow(title = title, subtitle = "$status · $dateText", onClick = onClick) {
        MoneyText(
            amount = item.amount,
            sign = if (item.flow == Flow.INCOME) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = JwpTheme.colors.textMuted,
        )
    }
}

@Composable
private fun SuggestionRow(suggestion: RecurringSuggestion, onCreate: () -> Unit) {
    ListRow(
        title = suggestion.title,
        subtitle = stringResource(R.string.plan_suggestion_row, moneyString(suggestion.amount), suggestion.occurrences.toInt()),
    ) {
        JwpTextButton(text = stringResource(R.string.plan_suggestion_create), onClick = onCreate)
    }
}

@Composable
private fun ScheduleRow(schedule: Schedule, onClick: () -> Unit) {
    val colors = JwpTheme.colors
    val isIncome = schedule.flow == Flow.INCOME
    ListRow(
        title = schedule.title.ifBlank { stringResource(R.string.tx_uncategorized) },
        subtitle = stringResource(schedule.frequency.labelRes()) +
            if (!schedule.active) " · " + stringResource(R.string.schedule_pause) else "",
        onClick = onClick,
    ) {
        MoneyText(
            amount = schedule.amount,
            sign = if (isIncome) MoneySign.PLUS else MoneySign.MINUS,
            style = JwpTheme.type.bodyStrong,
            color = if (isIncome) colors.income else colors.expense,
        )
    }
}

/** "CN 20/12": thứ + ngày/tháng, đủ ngắn để không bị cắt trong dòng phụ của danh sách. */
@Composable
internal fun shortDayLabel(date: java.time.LocalDate): String =
    stringResource(com.jwp.app.feature.plan.schedule.weekdayLabelRes(date.dayOfWeek.value)) + " " +
        "%02d/%02d".format(date.dayOfMonth, date.monthValue)
