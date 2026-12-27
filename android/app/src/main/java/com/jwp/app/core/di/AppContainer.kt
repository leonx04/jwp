package com.jwp.app.core.di

import android.content.Context
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.data.DataChanges
import com.jwp.app.core.images.AttachmentStore
import com.jwp.app.core.launch.LaunchRequests
import com.jwp.app.core.notice.NoticeCenter
import java.io.File
import com.jwp.app.feature.widget.TodayWidgetProvider
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import uniffi.jwp_core.JwpCore

/** Chờ dữ liệu yên một nhịp rồi mới vẽ lại widget, để lưu liên tiếp nhiều khoản không vẽ lại từng lần. */
private const val WIDGET_DEBOUNCE_MS = 1_500L

/** Tên file dữ liệu SQLite trong thư mục riêng của app. */
private const val DATABASE_FILE_NAME = "jwp.db"

/** Các đối tượng sống suốt vòng đời app. Tạo một lần ở [com.jwp.app.JwpApplication]. */
@OptIn(FlowPreview::class)
class AppContainer(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val changes = DataChanges()

    /** Thông báo ngắn trên màn hình (vd cảnh báo ngân sách sau khi lưu khoản chi). */
    val launchRequests = LaunchRequests()
    val notices = NoticeCenter()

    /** Ảnh đính kèm giao dịch (file nằm trong thư mục riêng của app). */
    val attachments = AttachmentStore(context.applicationContext)

    val gateway = CoreGateway(
        core = scope.async(Dispatchers.IO) {
            JwpCore.open(File(context.filesDir, DATABASE_FILE_NAME).absolutePath)
        },
        changes = changes,
    )

    init {
        // Widget màn hình chính cập nhật ngay khi dữ liệu đổi (gộp các thay đổi dồn dập trong WIDGET_DEBOUNCE_MS)
        scope.launch {
            changes.version.debounce(WIDGET_DEBOUNCE_MS).collect {
                runCatching { TodayWidgetProvider.refresh(context) }
            }
        }
        // Dọn ảnh đính kèm mồ côi (giao dịch đã xoá)
        scope.launch { runCatching { attachments.sweep(gateway.query { it.listAttachmentFiles() }.toSet()) } }
        // Các kỳ "tự ghi" đã đến hạn trong lúc app đóng được ghi ngay khi mở app
        scope.launch { runCatching { gateway.mutate { it.autoPostDueSchedules() } } }
    }
}
