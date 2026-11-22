package com.jwp.app.feature.backup.screen

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import uniffi.jwp_core.ImportReport
import uniffi.jwp_core.IvyReport
import uniffi.jwp_core.SnapshotPreview

/** Khoảng thời gian khi xuất CSV. */
enum class CsvRange { MONTH, THREE_MONTHS, YEAR, ALL }

/** File sao lưu đã đọc, đang chờ người dùng xác nhận khôi phục. */
@Immutable
data class PendingRestore(val text: String, val preview: SnapshotPreview)

/** Thông báo kết quả của thao tác gần nhất. */
sealed interface BackupMessage {
    data object BackupSaved : BackupMessage

    data object ProfileSaved : BackupMessage

    data class ProfileImported(val applied: Int, val skipped: Int) : BackupMessage

    data object CsvSaved : BackupMessage

    data class Restored(val rows: Int) : BackupMessage

    data class Imported(val report: ImportReport) : BackupMessage

    data class IvyImported(val report: IvyReport) : BackupMessage

    data object InvalidFile : BackupMessage

    data class Failure(@StringRes val messageRes: Int) : BackupMessage
}

/** Trạng thái màn Sao lưu và dữ liệu. */
@Immutable
data class BackupState(
    /** Thư mục tự sao lưu (dạng chữ để hiển thị), `null` nếu chưa bật. */
    val autoFolder: String? = null,
    /** Lần sao lưu gần nhất, UTC ms. */
    val lastBackupAt: Long? = null,
    val pendingRestore: PendingRestore? = null,
    val message: BackupMessage? = null,
    val working: Boolean = false,
)
