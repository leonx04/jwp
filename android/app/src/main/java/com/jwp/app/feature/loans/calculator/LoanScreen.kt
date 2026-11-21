package com.jwp.app.feature.loans.calculator

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.parseIso
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.datefield.DateField
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import uniffi.jwp_core.DayCount
import uniffi.jwp_core.LoanMethod
import uniffi.jwp_core.LoanPeriod

private fun LoanMethod.labelRes(): Int = when (this) {
    LoanMethod.ANNUITY -> R.string.method_annuity
    LoanMethod.EQUAL_PRINCIPAL -> R.string.method_equal_principal
    LoanMethod.FLAT -> R.string.method_flat
    LoanMethod.INTEREST_ONLY -> R.string.method_interest_only
}

private fun DayCount.labelRes(): Int = when (this) {
    DayCount.MONTHLY -> R.string.daycount_monthly
    DayCount.ACTUAL365 -> R.string.daycount_actual
}

/** Máy tính khoản vay: nhập điều kiện, xem tổng lãi và lịch trả từng kỳ. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoanScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "loan") { LoanViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    OverlayScaffold(title = stringResource(R.string.loan_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(Dimens.Gap)) {
                    JwpTextField(
                        label = stringResource(R.string.loan_principal),
                        value = state.principalText,
                        onValueChange = viewModel::setPrincipal,
                        placeholder = stringResource(R.string.tx_amount_hint),
                        isAmount = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JwpTextField(
                            label = stringResource(R.string.loan_rate),
                            value = state.rateText,
                            onValueChange = viewModel::setRate,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        JwpTextField(
                            label = stringResource(R.string.loan_months),
                            value = state.monthsText,
                            onValueChange = viewModel::setMonths,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    JwpText(text = stringResource(R.string.loan_method), style = JwpTheme.type.caption, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LoanMethod.entries.forEach { method ->
                            JwpChip(
                                text = stringResource(method.labelRes()),
                                selected = state.method == method,
                                onClick = { viewModel.setMethod(method) },
                            )
                        }
                    }
                    DateField(
                        label = stringResource(R.string.loan_start),
                        isoDate = state.startDate,
                        onChange = viewModel::setStart,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        JwpTextField(
                            label = stringResource(R.string.loan_grace),
                            value = state.graceText,
                            onValueChange = viewModel::setGrace,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        JwpTextField(
                            label = stringResource(R.string.loan_fee),
                            value = state.feeText,
                            onValueChange = viewModel::setFee,
                            isAmount = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    JwpText(text = stringResource(R.string.loan_daycount), style = JwpTheme.type.caption, color = colors.textMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DayCount.entries.forEach { option ->
                            JwpChip(
                                text = stringResource(option.labelRes()),
                                selected = state.dayCount == option,
                                onClick = { viewModel.setDayCount(option) },
                            )
                        }
                    }
                    state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
                    JwpButton(
                        text = stringResource(R.string.loan_calculate),
                        onClick = viewModel::calculate,
                        enabled = !state.calculating && state.principalText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            val schedule = state.schedule
            if (schedule != null) {
                item(key = "summary") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        JwpText(
                            text = stringResource(R.string.loan_total_interest, moneyString(schedule.totalInterest)),
                            style = JwpTheme.type.bodyStrong,
                        )
                        JwpText(text = stringResource(R.string.loan_total_paid, moneyString(schedule.totalPaid)))
                        schedule.periods.firstOrNull()?.let { first ->
                            JwpText(
                                text = stringResource(R.string.loan_first_payment, moneyString(first.total)),
                                style = JwpTheme.type.caption,
                                color = colors.textMuted,
                            )
                        }
                    }
                }
                items(schedule.periods, key = { "p-${it.period}" }, contentType = { "period" }) { period ->
                    PeriodRow(period)
                }
            }
        }
    }
}

@Composable
private fun PeriodRow(period: LoanPeriod) {
    val colors = JwpTheme.colors
    val date = parseIso(period.dueDate)?.let { LocalDateFormatter.current.day(it) }.orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusMedium))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            JwpText(
                text = stringResource(R.string.loan_period_row, period.period.toInt(), date),
                style = JwpTheme.type.bodyMedium,
                maxLines = 1,
            )
            JwpText(
                text = moneyString(period.principal) + " + " + moneyString(period.interest),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(amount = period.total, style = JwpTheme.type.bodyStrong, color = colors.text)
    }
}
