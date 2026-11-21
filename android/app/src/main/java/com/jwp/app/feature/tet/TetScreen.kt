package com.jwp.app.feature.tet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.money.moneyString
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.components.textfield.JwpTextField
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

/** Màn Quỹ Tết: ngày Tết, Tết trước chi thêm bao nhiêu, mỗi tháng cần để dành bao nhiêu. */
@Composable
fun TetScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "tet") { TetViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = JwpTheme.colors

    OverlayScaffold(title = stringResource(R.string.tet_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "form") {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    state.lastExtra?.let { extra ->
                        JwpText(
                            text = stringResource(R.string.tet_last_extra, moneyString(extra.extra)),
                            style = JwpTheme.type.caption,
                            color = colors.textMuted,
                        )
                    }
                    Field(R.string.tet_expected_spend, state.expectedSpendText, viewModel::setExpectedSpend)
                    Field(R.string.tet_bonus, state.bonusText, viewModel::setBonus)
                    JwpChip(
                        text = stringResource(R.string.tet_count_bonus),
                        selected = state.countBonus,
                        onClick = { viewModel.setCountBonus(!state.countBonus) },
                    )
                    Field(R.string.tet_saved, state.savedText, viewModel::setSaved)
                    state.errorRes?.let { JwpText(text = stringResource(it), color = colors.expense) }
                    JwpButton(
                        text = stringResource(R.string.tet_calculate),
                        onClick = viewModel::calculate,
                        enabled = !state.working && state.expectedSpendText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            state.plan?.let { plan ->
                item(key = "plan") {
                    val formatter = LocalDateFormatter.current
                    val tet = parseIso(plan.tetDate)?.let { formatter.day(it) }.orEmpty()
                    val deadline = parseIso(plan.deadline)?.let { formatter.day(it) }.orEmpty()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        JwpText(text = stringResource(R.string.tet_date, tet, plan.daysToTet.toInt()), style = JwpTheme.type.caption)
                        if (plan.covered) {
                            JwpText(text = stringResource(R.string.tet_covered), style = JwpTheme.type.bodyStrong, color = colors.income)
                        } else {
                            JwpText(
                                text = stringResource(R.string.tet_per_month, moneyString(plan.perMonth)),
                                style = JwpTheme.type.heading,
                            )
                            JwpText(
                                text = stringResource(R.string.tet_remaining, moneyString(plan.remaining), plan.monthsLeft.toInt(), deadline),
                                style = JwpTheme.type.caption,
                                color = colors.textMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(labelRes: Int, value: String, onChange: (String) -> Unit) {
    JwpTextField(
        label = stringResource(labelRes),
        value = value,
        onValueChange = onChange,
        placeholder = stringResource(R.string.tx_amount_hint),
        isAmount = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
    )
}
