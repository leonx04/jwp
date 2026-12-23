package com.jwp.app.feature.plan.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.form.ChoiceField
import com.jwp.app.ui.components.form.CollapsibleSection
import com.jwp.app.ui.components.form.FieldLabel
import com.jwp.app.ui.components.form.SummaryLine
import com.jwp.app.ui.components.form.SwitchRow
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.timefield.TimeField
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.segmented.SegmentOption
import com.jwp.app.ui.components.segmented.SegmentedControl
import com.jwp.app.ui.components.sheet.JwpSheet
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.EndType
import uniffi.jwp_core.Flow
import uniffi.jwp_core.Frequency
import uniffi.jwp_core.WeekendRule

private const val WEEKDAY_COUNT = 7

/**
 * Form tạo / sửa / xoá lịch định kỳ. Phần cơ bản (loại, số tiền, tên, tần suất, ví, danh mục) luôn hiện;
 * tuỳ chọn kỹ thuật gập trong "Tuỳ chọn khác". Nút Lưu dính đáy, ngay trên là câu tóm tắt.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduleFormSheet(scheduleId: Long?, prefill: SchedulePrefill?, onClose: () -> Unit) {
    val viewModel = appViewModel(key = "schedule-form-${scheduleId ?: 0}-${prefill?.title.orEmpty()}") {
        ScheduleFormViewModel(it.gateway, scheduleId, prefill)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val colors = JwpTheme.colors
    val ready = state.loading || state.accounts.isNotEmpty()
    JwpSheet(
        title = stringResource(if (state.editing) R.string.schedule_edit else R.string.schedule_new),
        onClose = onClose,
        bottomBar = if (!ready) null else ({
            ScheduleSummary(state)
            state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
            JwpButton(
                text = stringResource(if (state.saving) R.string.state_saving else R.string.action_save),
                onClick = viewModel::save,
                enabled = !state.saving && state.amountText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
        }),
    ) {
        if (!ready) {
            JwpText(text = stringResource(R.string.tx_need_account), color = colors.textMuted)
            return@JwpSheet
        }

        SegmentedControl(
            options = listOf(EntryKind.EXPENSE, EntryKind.INCOME).map { kind ->
                SegmentOption(
                    value = if (kind == EntryKind.EXPENSE) Flow.EXPENSE else Flow.INCOME,
                    label = stringResource(kind.labelRes),
                    accent = if (kind == EntryKind.EXPENSE) colors.expense else colors.income,
                )
            },
            selected = state.flow,
            onSelect = viewModel::setFlow,
        )
        JwpTextField(
            label = stringResource(R.string.schedule_amount),
            value = state.amountText,
            onValueChange = viewModel::setAmount,
            placeholder = stringResource(R.string.tx_amount_hint),
            isAmount = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        JwpTextField(
            label = stringResource(R.string.field_title),
            value = state.title,
            onValueChange = viewModel::setTitle,
        )

        FieldLabel(stringResource(R.string.schedule_frequency))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Frequency.entries.forEach { frequency ->
                JwpChip(
                    text = stringResource(frequency.labelRes()),
                    selected = state.frequency == frequency,
                    onClick = { viewModel.setFrequency(frequency) },
                )
            }
        }
        if (state.frequency == Frequency.WEEKLY) {
            FieldLabel(stringResource(R.string.schedule_weekdays))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..WEEKDAY_COUNT).forEach { day ->
                    JwpChip(
                        text = stringResource(weekdayLabelRes(day)),
                        selected = day in state.weekdays,
                        onClick = { viewModel.toggleWeekday(day) },
                    )
                }
            }
        }
        DateField(
            label = stringResource(if (state.frequency == Frequency.ONCE) R.string.schedule_on_date else R.string.schedule_start),
            isoDate = state.startDate,
            onChange = viewModel::setStartDate,
        )

        ChoiceField(
            label = stringResource(R.string.field_account),
            selectedText = state.accounts.firstOrNull { it.id == state.effectiveAccountId }?.name.orEmpty(),
            options = state.accounts.map { it.id to it.name },
            selected = state.effectiveAccountId,
            onSelect = viewModel::setAccount,
        )
        val noCategory = stringResource(R.string.tx_no_category)
        ChoiceField(
            label = stringResource(R.string.field_category),
            selectedText = state.categoriesForFlow.firstOrNull { it.id == state.effectiveCategoryId }?.displayName() ?: noCategory,
            options = listOf<Pair<Long?, String>>(null to noCategory) + state.categoriesForFlow.map { it.id to it.displayName() },
            selected = state.effectiveCategoryId,
            onSelect = viewModel::setCategory,
        )

        CollapsibleSection(stringResource(R.string.schedule_more)) {
            SwitchRow(
                title = stringResource(R.string.schedule_estimate),
                checked = state.isEstimate,
                onChange = viewModel::setEstimate,
            )
            SwitchRow(
                title = stringResource(R.string.schedule_auto_post),
                checked = state.autoPost,
                onChange = viewModel::setAutoPost,
                hint = if (state.isEstimate) stringResource(R.string.schedule_auto_post_estimate) else null,
            )
            if (state.frequency != Frequency.ONCE) {
                JwpTextField(
                    label = stringResource(R.string.schedule_interval),
                    value = state.intervalText,
                    onValueChange = viewModel::setInterval,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            if (state.frequency == Frequency.MONTHLY) {
                JwpTextField(
                    label = stringResource(R.string.schedule_month_day),
                    value = state.monthDayText,
                    onValueChange = viewModel::setMonthDay,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            if (state.frequency != Frequency.ONCE) {
                FieldLabel(stringResource(R.string.schedule_weekend))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekendRule.entries.forEach { rule ->
                        JwpChip(
                            text = stringResource(rule.labelRes()),
                            selected = state.weekendRule == rule,
                            onClick = { viewModel.setWeekendRule(rule) },
                        )
                    }
                }
                FieldLabel(stringResource(R.string.schedule_end))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EndType.entries.forEach { type ->
                        JwpChip(
                            text = stringResource(type.labelRes()),
                            selected = state.endType == type,
                            onClick = { viewModel.setEndType(type) },
                        )
                    }
                }
                when (state.endType) {
                    EndType.UNTIL -> DateField(
                        label = stringResource(R.string.schedule_end_date),
                        isoDate = state.endDate,
                        onChange = viewModel::setEndDate,
                    )
                    EndType.COUNT -> JwpTextField(
                        label = stringResource(R.string.schedule_end_count),
                        value = state.endCountText,
                        onValueChange = viewModel::setEndCount,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    EndType.NEVER -> Unit
                }
            }
            JwpTextField(
                label = stringResource(R.string.schedule_remind_days),
                value = state.remindDaysText,
                onValueChange = viewModel::setRemindDays,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            TimeField(
                label = stringResource(R.string.schedule_remind_time),
                value = state.remindTime,
                onChange = viewModel::setRemindTime,
            )
            if (state.editing) {
                SwitchRow(
                    title = stringResource(R.string.schedule_active),
                    checked = state.active,
                    onChange = viewModel::setActive,
                )
            }
        }

        if (state.editing) {
            JwpText(text = stringResource(R.string.schedule_delete_hint), style = JwpTheme.type.caption, color = colors.textMuted)
            JwpButton(
                text = stringResource(
                    if (state.confirmingDelete) R.string.action_confirm_delete else R.string.action_delete,
                ),
                onClick = viewModel::delete,
                kind = ButtonKind.DANGER,
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Câu tóm tắt cấu hình: người dùng thấy ngay mình vừa đặt lịch thế nào. */
@Composable
private fun ScheduleSummary(state: ScheduleFormState) {
    val start = parseIso(state.startDate)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    val freq = stringResource(state.frequency.labelRes())
    val remind = stringResource(R.string.schedule_summary_remind, state.remindDaysText.ifBlank { "0" }, state.remindTime)
    val head = stringResource(
        if (state.frequency == Frequency.ONCE) R.string.schedule_summary_once else R.string.schedule_summary_repeat,
        freq,
        start,
    )
    val auto = if (state.autoPost) stringResource(R.string.schedule_summary_auto) else ""
    SummaryLine("$head · $remind$auto")
}
