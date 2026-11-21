package com.jwp.app.feature.backup.auto

/** Khoá cài đặt của sao lưu tự động (bảng `app_settings`). Không đổi giá trị đã phát hành. */
object AutoBackupKeys {
    /** Thư mục (tree URI) đã được cấp quyền ghi; rỗng hoặc thiếu = tắt. */
    const val FOLDER = "auto_backup_folder"

    /** Thời điểm sao lưu gần nhất (UTC ms), cả sao lưu tay lẫn tự động. */
    const val LAST_BACKUP_AT = "last_backup_at"
}

/** Số file sao lưu tự động giữ lại trong thư mục; bản cũ hơn bị xoá. */
const val AUTO_BACKUP_KEEP = 7

/** Tiền tố tên file sao lưu; chỉ file có tiền tố này mới bị dọn, file khác của người dùng không bị đụng. */
const val BACKUP_FILE_PREFIX = "jwp-backup-"
