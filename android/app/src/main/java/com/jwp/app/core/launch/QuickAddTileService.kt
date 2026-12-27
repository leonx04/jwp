package com.jwp.app.core.launch

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.TileService

/** Ô "Ghi nhanh" trong Cài đặt nhanh: chạm là mở form chi trống (màn hình khoá thì phải mở khoá trước). */
class QuickAddTileService : TileService() {
    override fun onClick() {
        val intent = addExpenseIntent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            startActivityAndCollapse(pending)
        } else {
            // Bản PendingIntent chỉ có từ Android 14; máy 13 vẫn phải dùng bản Intent
            @Suppress("DEPRECATION")
            @SuppressLint("StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
