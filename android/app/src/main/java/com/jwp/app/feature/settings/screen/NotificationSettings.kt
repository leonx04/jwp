package com.jwp.app.feature.settings.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.settings.notifications.NotificationPrefs
import com.jwp.app.ui.components.timefield.TimeField

/** Nhóm thông báo: công tắc tổng, rồi nhóm thanh toán, báo cáo, giờ yên lặng. */
@Composable
internal fun NotificationSettings(n: NotificationPrefs, onChange: (NotificationPrefs) -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_notifications)) {
        SwitchRow(
            title = stringResource(R.string.settings_notify_enabled),
            hint = stringResource(R.string.settings_notify_enabled_hint),
            checked = n.enabled,
            onCheckedChange = { onChange(n.copy(enabled = it)) },
        )
        if (n.enabled) {
            SubHeading(stringResource(R.string.settings_notify_group_pay))
            SwitchRow(
                title = stringResource(R.string.settings_notify_payments),
                hint = stringResource(R.string.settings_notify_payments_hint),
                checked = n.payments,
                onCheckedChange = { onChange(n.copy(payments = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.settings_notify_income),
                hint = stringResource(R.string.settings_notify_income_hint),
                checked = n.income,
                onCheckedChange = { onChange(n.copy(income = it)) },
            )
            SwitchRow(
                title = stringResource(R.string.settings_notify_overdue),
                hint = stringResource(R.string.settings_notify_overdue_hint),
                checked = n.overdue,
                onCheckedChange = { onChange(n.copy(overdue = it)) },
            )
            SubHeading(stringResource(R.string.settings_notify_group_report))
            SwitchRow(
                title = stringResource(R.string.settings_notify_morning),
                hint = stringResource(R.string.settings_notify_morning_hint),
                checked = n.morning,
                onCheckedChange = { onChange(n.copy(morning = it)) },
            )
            if (n.morning) {
                TimeField(
                    label = stringResource(R.string.settings_notify_morning_time),
                    value = n.morningTime,
                    onChange = { onChange(n.copy(morningTime = it)) },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            SwitchRow(
                title = stringResource(R.string.settings_notify_reconcile),
                hint = stringResource(R.string.settings_notify_reconcile_hint),
                checked = n.reconcile,
                onCheckedChange = { onChange(n.copy(reconcile = it)) },
            )
            SubHeading(stringResource(R.string.settings_notify_group_quiet))
            SwitchRow(
                title = stringResource(R.string.settings_notify_quiet),
                hint = stringResource(R.string.settings_notify_quiet_hint),
                checked = n.quiet,
                onCheckedChange = { onChange(n.copy(quiet = it)) },
            )
            if (n.quiet) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TimeField(
                        label = stringResource(R.string.settings_notify_quiet_start),
                        value = n.quietStart,
                        onChange = { onChange(n.copy(quietStart = it)) },
                        modifier = Modifier.weight(1f),
                    )
                    TimeField(
                        label = stringResource(R.string.settings_notify_quiet_end),
                        value = n.quietEnd,
                        onChange = { onChange(n.copy(quietEnd = it)) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
