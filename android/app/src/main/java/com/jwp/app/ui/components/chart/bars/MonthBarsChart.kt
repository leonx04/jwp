package com.jwp.app.ui.components.chart.bars

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

/** Một cột đôi (thu và chi) của một tháng. */
@Immutable
data class MonthBar(val label: String, val income: Long, val expense: Long)

private val CHART_HEIGHT = 120.dp
private val BAR_WIDTH = 10.dp
private val BAR_GAP = 4.dp

/** Biểu đồ cột thu / chi theo tháng; chiều cao theo giá trị lớn nhất trong chuỗi. */
@Composable
fun MonthBarsChart(
    bars: List<MonthBar>,
    incomeColor: Color,
    expenseColor: Color,
    modifier: Modifier = Modifier,
) {
    val peak = bars.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
    val labelColor = JwpTheme.colors.textMuted
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(CHART_HEIGHT)) {
            if (bars.isEmpty()) return@Canvas
            val slot = size.width / bars.size
            val barWidth = BAR_WIDTH.toPx()
            val gap = BAR_GAP.toPx()
            val radius = CornerRadius(barWidth / 3f)
            bars.forEachIndexed { index, bar ->
                val center = slot * index + slot / 2f
                val left = center - barWidth - gap / 2f
                listOf(bar.income to incomeColor, bar.expense to expenseColor).forEachIndexed { i, (value, color) ->
                    val h = (value.toFloat() / peak * size.height).coerceAtLeast(if (value > 0) 3f else 0f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left + i * (barWidth + gap), size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = radius,
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            bars.forEach { bar ->
                JwpText(
                    text = bar.label,
                    style = JwpTheme.type.label,
                    color = labelColor,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
