package com.jwp.app.ui.theme.typography

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import com.jwp.app.R

/** Be Vietnam Pro: phông thiết kế riêng cho tiếng Việt, đóng gói sẵn trong app. */
val BeVietnamPro = FontFamily(
    Font(R.font.be_vietnam_pro_regular, FontWeight.Normal),
    Font(R.font.be_vietnam_pro_medium, FontWeight.Medium),
    Font(R.font.be_vietnam_pro_semibold, FontWeight.SemiBold),
    Font(R.font.be_vietnam_pro_bold, FontWeight.Bold),
)

private fun style(size: TextUnit, weight: FontWeight, spacing: TextUnit = 0.em) = TextStyle(
    fontFamily = BeVietnamPro,
    fontSize = size,
    fontWeight = weight,
    letterSpacing = spacing,
)

@Immutable
data class JwpTypography(
    /** Số tiền lớn nhất màn hình (tổng số dư). */
    val hero: TextStyle = style(36.sp, FontWeight.SemiBold, (-0.04).em),
    val title: TextStyle = style(26.sp, FontWeight.Bold, (-0.02).em),
    val heading: TextStyle = style(17.sp, FontWeight.SemiBold, (-0.01).em),
    val body: TextStyle = style(15.sp, FontWeight.Normal),
    val bodyMedium: TextStyle = style(15.sp, FontWeight.Medium),
    val bodyStrong: TextStyle = style(15.sp, FontWeight.SemiBold),
    val caption: TextStyle = style(13.sp, FontWeight.Normal),
    val label: TextStyle = style(11.sp, FontWeight.Medium),
    /** Ô nhập số tiền. */
    val amountInput: TextStyle = style(28.sp, FontWeight.SemiBold, (-0.02).em),
)
