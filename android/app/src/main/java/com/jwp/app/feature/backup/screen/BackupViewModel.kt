package com.jwp.app.feature.backup.screen

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwp.app.core.data.CoreGateway
import com.jwp.app.core.error.errorMessageRes
import com.jwp.app.core.time.monthRange
import com.jwp.app.core.time.monthRangeBack
import com.jwp.app.feature.backup.auto.AutoBackupKeys
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import uniffi.jwp_core.AppException

/** Số tháng của lựa chọn "3 tháng gần đây" (tính cả tháng này). */
private const val RECENT_MONTHS = 3

class BackupViewModel(private val gateway: CoreGateway) : ViewModel() {

    private val _state = MutableStateFlow(BackupState())
    val state: StateFlow<BackupState> = _state.asStateFlow()

    init {
        viewModelScope.launch { refreshSettings() }
    }

    private suspend fun refreshSettings() {
        runCatching {
            gateway.query { core ->
                core.getSetting(AutoBackupKeys.FOLDER) to core.getSetting(AutoBackupKeys.LAST_BACKUP_AT)
            }
        }.onSuccess { (folder, last) ->
            _state.update { it.copy(autoFolder = folder?.takeIf { f -> f.isNotEmpty() }, lastBackupAt = last?.toLongOrNull()) }
        }
    }

    /** Dựng nội dung file sao lưu và ghi nhớ thời điểm sao lưu. */
    suspend fun buildBackup(): String {
        val now = System.currentTimeMillis()
        return gateway.mutate(notify = false) { core ->
            val json = core.exportBackup()
            core.setSetting(AutoBackupKeys.LAST_BACKUP_AT, now.toString())
            json
        }.also { _state.update { it.copy(lastBackupAt = now) } }
    }

    /** Dựng CSV giao dịch trong khoảng đã chọn. `labels` dịch tên danh mục mặc định. */
    suspend fun buildCsv(range: CsvRange, labels: Map<String, String>): String {
        val now = System.currentTimeMillis()
        val (from, to) = when (range) {
            CsvRange.MONTH -> monthRange(now).let { it.fromMs to it.toMs }
            CsvRange.THREE_MONTHS -> monthRangeBack(now, RECENT_MONTHS - 1).fromMs to monthRange(now).toMs
            CsvRange.YEAR -> {
                val zone = ZoneId.systemDefault()
                val year = Instant.ofEpochMilli(now).atZone(zone).year
                java.time.LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli() to
                    java.time.LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
            }
            CsvRange.ALL -> 0L to Long.MAX_VALUE / 2
        }
        return gateway.query { it.exportTransactionsCsv(from, to, labels) }
    }

    fun show(message: BackupMessage) = _state.update { it.copy(message = message, working = false) }

    fun failed(error: Throwable) = show(BackupMessage.Failure(error.errorMessageRes()))

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Đọc xong file sao lưu: xem trước, chờ xác nhận. */
    fun loadRestoreFile(text: String) {
        viewModelScope.launch {
            try {
                val preview = gateway.query { it.previewBackup(text) }
                _state.update { it.copy(pendingRestore = PendingRestore(text, preview), message = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                show(BackupMessage.InvalidFile)
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    fun cancelRestore() = _state.update { it.copy(pendingRestore = null) }

    /** Khôi phục: thay thế toàn bộ dữ liệu bằng nội dung file đã xem trước. */
    fun confirmRestore() {
        val pending = _state.value.pendingRestore ?: return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                val report = gateway.mutate { it.restoreBackup(pending.text) }
                _state.update { it.copy(pendingRestore = null) }
                show(BackupMessage.Restored(report.restoredRows.toInt()))
                refreshSettings()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(pendingRestore = null) }
                if (e is AppException.InvalidInput) show(BackupMessage.InvalidFile) else failed(e)
            }
        }
    }

    /** Dựng file hồ sơ cài đặt (giao diện, tiền tệ, thông báo; không có dữ liệu tài chính hay PIN). */
    suspend fun buildProfile(): String = gateway.query { it.exportSettingsProfile() }

    /** Nhập hồ sơ cài đặt; `onApplied` để màn khác (giao diện) đọc lại giá trị mới. */
    fun importProfile(text: String, onApplied: () -> Unit) {
        viewModelScope.launch {
            try {
                val report = gateway.mutate(notify = false) { it.importSettingsProfile(text) }
                onApplied()
                show(BackupMessage.ProfileImported(report.applied.toInt(), report.skipped.toInt()))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                show(BackupMessage.InvalidFile)
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    /** Nhập file sao lưu của app JWP cũ. */
    fun importOldApp(text: String) {
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                val report = gateway.mutate { it.importJwpBackup(text) }
                show(BackupMessage.Imported(report))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                show(BackupMessage.InvalidFile)
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    /** Nhập file sao lưu của Ivy Wallet (đã giải nén và giải mã thành chữ). */
    fun importIvy(text: String) {
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                val report = gateway.mutate { it.importIvyBackup(text) }
                show(BackupMessage.IvyImported(report))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AppException.InvalidInput) {
                show(BackupMessage.InvalidFile)
            } catch (e: Exception) {
                failed(e)
            }
        }
    }

    /** Lưu thư mục tự sao lưu (`null` = tắt). */
    fun setAutoFolder(folder: String?) {
        _state.update { it.copy(autoFolder = folder) }
        viewModelScope.launch {
            runCatching {
                gateway.mutate(notify = false) { it.setSetting(AutoBackupKeys.FOLDER, folder.orEmpty()) }
            }
        }
    }
}
