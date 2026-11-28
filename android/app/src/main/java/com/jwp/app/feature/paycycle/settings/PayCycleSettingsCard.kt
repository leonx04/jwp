package com.jwp.app.feature.paycycle.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.paycycle.overview.parsePayDay
import com.jwp.app.feature.reports.common.ReportCard
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.CycleOverview

private val LIMIT_CHOICES = listOf(30, 40, 50, 60, 70)

/** Đặt ngày nhận lương (hoặc để app tự suy ra) và ngưỡng cảnh báo khoản bắt buộc. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PayCycleSettingsCard(overview: CycleOverview, onPayDay: (Int?) -> Unit, onLimit: (Int) -> Unit) {
    val colors = JwpTheme.colors
    var editing by remember { mutableStateOf(false) }
    var text by remember(overview.payDay) { mutableStateOf(overview.payDay.toString()) }
    ReportCard {
        JwpText(
            text = stringResource(
                if (overview.payDayInferred) R.string.cycle_pay_day_auto else R.string.cycle_pay_day_set,
                overview.payDay.toInt(),
            ),
            style = JwpTheme.type.bodyMedium,
        )
        if (editing) {
            JwpTextField(
                label = stringResource(R.string.cycle_pay_day_field),
                value = text,
                onValueChange = { text = it },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JwpButton(
                text = stringResource(if (editing) R.string.cycle_pay_day_save else R.string.cycle_pay_day_change),
                onClick = {
                    if (editing) parsePayDay(text)?.let(onPayDay)
                    editing = !editing
                },
                kind = ButtonKind.TONAL,
                enabled = !editing || parsePayDay(text) != null,
            )
            if (!overview.payDayInferred) {
                JwpButton(
                    text = stringResource(R.string.cycle_pay_day_use_auto),
                    onClick = {
                        editing = false
                        onPayDay(null)
                    },
                    kind = ButtonKind.TONAL,
                )
            }
        }
        JwpText(text = stringResource(R.string.cycle_limit_label), style = JwpTheme.type.caption, color = colors.textMuted, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LIMIT_CHOICES.forEach { percent ->
                JwpChip(
                    text = "$percent%",
                    selected = overview.limitPercent.toInt() == percent,
                    onClick = { onLimit(percent) },
                )
            }
        }
    }
}
