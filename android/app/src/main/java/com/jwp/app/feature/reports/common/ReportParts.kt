package com.jwp.app.feature.reports.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.feature.lookup.category.displayColorOrNull
import com.jwp.app.feature.lookup.category.displayName
import com.jwp.app.feature.lookup.data.Lookups
import com.jwp.app.ui.components.card.JwpCard
import com.jwp.app.ui.components.chart.palette.chartColor
import com.jwp.app.ui.components.money.MoneyText
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import uniffi.jwp_core.CategoryTotal

/** Tiêu đề một nhóm nội dung của màn báo cáo. */
@Composable
fun ReportHeading(text: String) {
    JwpText(text = text, style = JwpTheme.type.heading, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}

/** Thẻ nền chung của các màn báo cáo. */
@Composable
fun ReportCard(content: @Composable () -> Unit) {
    JwpCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

/** Một dòng "nhãn … giá trị". */
@Composable
fun StatRow(label: String, value: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        JwpText(text = label, color = JwpTheme.colors.textMuted, modifier = Modifier.weight(1f))
        value()
    }
}

/** Một cột "nhãn nhỏ trên, số tiền dưới". */
@Composable
fun AmountColumn(labelRes: Int, amount: Long, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        JwpText(text = stringResource(labelRes), style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        MoneyText(amount = amount, style = JwpTheme.type.bodyStrong, color = color, compact = true)
    }
}

/** Dòng chú giải: chấm màu, tên, tỉ lệ (nếu có) và số tiền. */
@Composable
fun LegendRow(color: Color, name: String, amount: Long, percent: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(12.dp).background(color, CircleShape))
        JwpText(text = name, maxLines = 1, modifier = Modifier.weight(1f))
        if (percent != null) JwpText(text = "$percent%", style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        MoneyText(amount = amount, style = JwpTheme.type.bodyMedium, color = JwpTheme.colors.text)
    }
}

/** Danh sách danh mục chi kèm tỉ lệ trên tổng chi. */
@Composable
fun CategoryLegend(items: List<CategoryTotal>, lookups: Lookups, total: Long) {
    items.forEachIndexed { index, share ->
        val category = share.categoryId?.let(lookups.categories::get)
        val percent = if (total > 0) (share.amount * PERCENT / total).toInt() else 0
        LegendRow(
            color = category?.displayColorOrNull() ?: chartColor(index),
            name = category?.displayName() ?: stringResource(R.string.stats_no_category),
            amount = share.amount,
            percent = percent,
        )
    }
}

private const val PERCENT = 100
