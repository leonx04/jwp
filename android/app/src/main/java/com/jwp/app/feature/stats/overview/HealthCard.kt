package com.jwp.app.feature.stats.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.HealthSnapshot

/** Từ tháng này trở lên coi là quỹ dự phòng vững / tạm ổn (theo phần mười của tháng). */
private const val RUNWAY_GOOD_TENTHS = 60L
private const val RUNWAY_OK_TENTHS = 30L

/** Tỉ lệ tiết kiệm (%) coi là tốt / tạm ổn. */
private const val SAVINGS_GOOD = 20L
private const val SAVINGS_OK = 10L

private enum class Level { GOOD, OK, LOW }

private fun levelOf(value: Long, good: Long, ok: Long) = when {
    value >= good -> Level.GOOD
    value >= ok -> Level.OK
    else -> Level.LOW
}

/**
 * Thẻ "Sức khoẻ tài chính": tỉ lệ tiết kiệm và số tháng chi mà số dư hiện có đủ trang trải, tính trên các tháng
 * đã trọn vẹn gần đây. Chưa có tháng nào để tính thì không hiện.
 */
@Composable
fun HealthCard(health: HealthSnapshot) {
    if (health.monthsUsed == 0u) return
    val colors = JwpTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    fun color(level: Level): Color = when (level) {
        Level.GOOD -> colors.income
        Level.OK -> colors.text
        Level.LOW -> colors.expense
    }
    JwpCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            JwpText(text = stringResource(R.string.health_title), style = JwpTheme.type.caption, color = colors.textMuted)
            health.savingsRate?.let { rate ->
                JwpText(
                    text = stringResource(R.string.health_savings, rate),
                    style = JwpTheme.type.bodyStrong,
                    color = color(levelOf(rate, SAVINGS_GOOD, SAVINGS_OK)),
                )
                if (rate < 0) {
                    JwpText(text = stringResource(R.string.health_overspend), style = JwpTheme.type.caption, color = colors.expense)
                }
            }
            health.runwayTenths?.let { tenths ->
                val level = levelOf(tenths, RUNWAY_GOOD_TENTHS, RUNWAY_OK_TENTHS)
                JwpText(
                    text = stringResource(R.string.health_runway, String.format(locale, "%.1f", tenths / 10.0)),
                    style = JwpTheme.type.bodyStrong,
                    color = color(level),
                )
                JwpText(
                    text = stringResource(
                        when (level) {
                            Level.GOOD -> R.string.health_runway_good
                            Level.OK -> R.string.health_runway_ok
                            Level.LOW -> R.string.health_runway_low
                        },
                    ),
                    style = JwpTheme.type.caption,
                    color = colors.textMuted,
                )
            }
            JwpText(
                text = stringResource(R.string.health_basis, health.monthsUsed.toInt()),
                style = JwpTheme.type.caption,
                color = colors.textMuted,
            )
        }
    }
}
