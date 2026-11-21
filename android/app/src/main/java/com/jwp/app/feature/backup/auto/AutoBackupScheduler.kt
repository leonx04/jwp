package com.jwp.app.feature.backup.auto

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

private const val WORK_NAME = "auto-backup"

/** Chu kỳ sao lưu tự động (giờ). */
private const val EVERY_HOURS = 24L

/** Bật sao lưu tự động hằng ngày (đã bật rồi thì giữ nguyên lịch). Chỉ chạy khi máy không báo pin yếu. */
fun enableAutoBackup(context: Context) {
    val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(EVERY_HOURS, TimeUnit.HOURS)
        .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
        .build()
    WorkManager.getInstance(context)
        .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
}

/** Tắt sao lưu tự động. */
fun disableAutoBackup(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
}
