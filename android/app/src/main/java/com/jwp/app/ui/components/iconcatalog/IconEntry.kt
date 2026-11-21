package com.jwp.app.ui.components.iconcatalog

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import com.jwp.app.R

/** Nhóm biểu tượng trong bảng chọn. */
enum class IconGroup(@StringRes val labelRes: Int) {
    FOOD(R.string.icon_group_food),
    TRANSPORT(R.string.icon_group_transport),
    HOME(R.string.icon_group_home),
    SHOPPING(R.string.icon_group_shopping),
    HEALTH(R.string.icon_group_health),
    FUN(R.string.icon_group_fun),
    WORK(R.string.icon_group_work),
    MONEY(R.string.icon_group_money),
    OTHER(R.string.icon_group_other),
}

/**
 * Một biểu tượng chọn được. `key` là chữ lưu trong DB (không đổi sau khi phát hành);
 * `keywords` là từ khoá không dấu (tiếng Việt và tiếng Anh) để tìm.
 */
class IconEntry(
    val key: String,
    val group: IconGroup,
    val vector: ImageVector,
    val keywords: String,
)
