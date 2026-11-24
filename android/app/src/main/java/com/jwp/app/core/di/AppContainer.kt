package com.jwp.app.core.di

import android.content.Context
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.notice.NoticeCenter
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.jwp_core.JwpCore

/** Tên file dữ liệu SQLite trong thư mục riêng của app. */
private const val DATABASE_FILE_NAME = "jwp.db"

/** Các đối tượng sống suốt vòng đời app. Tạo một lần ở [com.jwp.app.JwpApplication]. */
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val changes = DataChanges()

    /** Thông báo ngắn trên màn hình (vd cảnh báo ngân sách sau khi lưu khoản chi). */
    val notices = NoticeCenter()

    val gateway = CoreGateway(
        core = scope.async(Dispatchers.IO) {
            JwpCore.open(File(context.filesDir, DATABASE_FILE_NAME).absolutePath)
        },
        changes = changes,
    )

    init {
        // Các kỳ "tự ghi" đã đến hạn trong lúc app đóng được ghi ngay khi mở app
        scope.launch { runCatching { gateway.mutate { it.autoPostDueSchedules() } } }
    }
}
