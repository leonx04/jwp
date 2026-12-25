package com.jwp.app.feature.settings.screen

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.core.di.appViewModel
import com.jwp.app.feature.security.lock.LockRepository
import com.jwp.app.feature.security.lock.LockViewModel
import com.jwp.app.feature.security.settings.SecuritySettings
import com.jwp.app.feature.settings.language.AppLanguage
import com.jwp.app.feature.settings.language.AppLanguages
import com.jwp.app.feature.settings.preferences.Preferences
import com.jwp.app.feature.settings.currency.CurrencyOption
import com.jwp.app.ui.components.colorpicker.ColorSwatches
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.R
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.timefield.TimeField
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.mode.ThemeMode

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
    ThemeMode.AMOLED -> R.string.theme_amoled
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: PreferencesViewModel,
    bottomInset: androidx.compose.ui.unit.Dp,
    onOpenCategories: () -> Unit,
    onOpenTags: () -> Unit,
    onOpenLoan: () -> Unit,
    onOpenDataCheck: () -> Unit,
    onOpenCategorize: () -> Unit,
    onOpenCheckup: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenSalary: () -> Unit,
    onOpenTet: () -> Unit,
    onOpenFuelStats: () -> Unit,
    onOpenAsk: () -> Unit,
) {
    val preferences by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var language by remember { mutableStateOf(AppLanguages.current(context)) }

    LazyColumn(
        contentPadding = rememberContentPadding(bottomInset),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "data") {
            SettingsGroup(title = stringResource(R.string.settings_data)) {
                NavigationRow(
                    title = stringResource(R.string.categories_title),
                    hint = stringResource(R.string.categories_hint),
                    onClick = onOpenCategories,
                )
                NavigationRow(
                    title = stringResource(R.string.tags_title),
                    hint = stringResource(R.string.tags_hint),
                    onClick = onOpenTags,
                )
                NavigationRow(
                    title = stringResource(R.string.categorize_title),
                    hint = stringResource(R.string.categorize_settings_hint),
                    onClick = onOpenCategorize,
                )
                NavigationRow(
                    title = stringResource(R.string.checkup_title),
                    hint = stringResource(R.string.checkup_settings_hint),
                    onClick = onOpenCheckup,
                )
                NavigationRow(
                    title = stringResource(R.string.datacheck_title),
                    hint = stringResource(R.string.datacheck_hint),
                    onClick = onOpenDataCheck,
                )
                NavigationRow(
                    title = stringResource(R.string.backup_title),
                    hint = stringResource(R.string.backup_hint),
                    onClick = onOpenBackup,
                )
            }
        }
        item(key = "tools") {
            SettingsGroup(title = stringResource(R.string.tools_group)) {
                NavigationRow(
                    title = stringResource(R.string.loan_title),
                    hint = stringResource(R.string.loan_hint),
                    onClick = onOpenLoan,
                )
                NavigationRow(
                    title = stringResource(R.string.salary_title),
                    hint = stringResource(R.string.salary_hint),
                    onClick = onOpenSalary,
                )
                NavigationRow(
                    title = stringResource(R.string.tet_title),
                    hint = stringResource(R.string.tet_hint),
                    onClick = onOpenTet,
                )
                NavigationRow(
                    title = stringResource(R.string.ask_title),
                    hint = stringResource(R.string.ask_hint),
                    onClick = onOpenAsk,
                )
                NavigationRow(
                    title = stringResource(R.string.fuel_stats_title),
                    hint = stringResource(R.string.fuel_stats_hint),
                    onClick = onOpenFuelStats,
                )
            }
        }
        item(key = "theme") {
            SettingsGroup(title = stringResource(R.string.settings_theme)) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        JwpChip(
                            text = stringResource(mode.labelRes()),
                            selected = preferences.theme == mode,
                            onClick = { viewModel.setTheme(mode) },
                        )
                    }
                }
            }
        }
        item(key = "accent") {
            SettingsGroup(title = stringResource(R.string.settings_accent)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    JwpChip(
                        text = stringResource(R.string.settings_accent_default),
                        selected = preferences.accent == null,
                        onClick = { viewModel.setAccent(null) },
                    )
                    ColorSwatches(selected = preferences.accent, onSelect = { viewModel.setAccent(it) })
                }
            }
        }
        item(key = "language") {
            SettingsGroup(title = stringResource(R.string.settings_language)) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppLanguage.entries.forEach { option ->
                        JwpChip(
                            text = stringResource(option.labelRes),
                            selected = language == option,
                            onClick = {
                                language = option
                                AppLanguages.apply(context, option)
                            },
                        )
                    }
                }
            }
        }
        item(key = "currency") {
            SettingsGroup(title = stringResource(R.string.settings_currency)) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CurrencyOption.entries.forEach { option ->
                        JwpChip(
                            text = stringResource(option.labelRes),
                            selected = preferences.currency == option,
                            onClick = { viewModel.setCurrency(option) },
                        )
                    }
                }
                JwpText(
                    text = stringResource(R.string.settings_currency_hint),
                    style = JwpTheme.type.caption,
                    color = JwpTheme.colors.textMuted,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                )
            }
        }
        item(key = "notifications") {
            NotificationSettings(preferences.notifications, viewModel::setNotifications)
        }
        item(key = "privacy") {
            SettingsGroup(title = stringResource(R.string.settings_privacy)) {
                SwitchRow(
                    title = stringResource(R.string.settings_hide_balance),
                    hint = stringResource(R.string.settings_hide_balance_hint),
                    checked = preferences.hideBalance,
                    onCheckedChange = viewModel::setHideBalance,
                )
            }
        }
        item(key = "security") {
            val lockViewModel = appViewModel { LockViewModel(LockRepository(it.gateway)) }
            val lock by lockViewModel.state.collectAsStateWithLifecycle()
            SettingsGroup(title = stringResource(R.string.lock_group)) {
                SecuritySettings(
                    state = lock,
                    viewModel = lockViewModel,
                    switchRow = { title, hint, checked, onChange -> SwitchRow(title, hint, checked, onChange) },
                )
            }
        }
        item(key = "about") {
            JwpText(
                text = stringResource(R.string.settings_about),
                style = JwpTheme.type.caption,
                color = JwpTheme.colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}
