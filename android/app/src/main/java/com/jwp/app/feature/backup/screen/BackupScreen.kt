package com.jwp.app.feature.backup.screen

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jwp.app.R
import com.jwp.app.feature.backup.files.shareTextFile
import com.jwp.app.feature.settings.preferences.PreferencesRepository
import com.jwp.app.feature.settings.preferences.PreferencesViewModel
import com.jwp.app.core.di.appViewModel
import com.jwp.app.core.time.todayVn
import com.jwp.app.feature.backup.auto.disableAutoBackup
import com.jwp.app.feature.backup.auto.enableAutoBackup
import com.jwp.app.feature.backup.files.IvyFileReader
import com.jwp.app.feature.backup.files.readBytes
import com.jwp.app.feature.backup.files.readText
import com.jwp.app.feature.backup.files.writeText
import com.jwp.app.feature.lookup.category.defaultCategoryLabels
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.button.JwpChip
import com.jwp.app.ui.components.formatters.LocalDateFormatter
import com.jwp.app.ui.components.layout.OVERLAY_BOTTOM_INSET
import com.jwp.app.ui.components.layout.rememberContentPadding
import com.jwp.app.ui.components.overlay.OverlayScaffold
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens
import kotlinx.coroutines.launch

private fun CsvRange.labelRes(): Int = when (this) {
    CsvRange.MONTH -> R.string.backup_csv_month
    CsvRange.THREE_MONTHS -> R.string.backup_csv_3months
    CsvRange.YEAR -> R.string.backup_csv_year
    CsvRange.ALL -> R.string.backup_csv_all
}

/** Màn Sao lưu và dữ liệu: sao lưu, khôi phục, xuất CSV, nhập từ app cũ, tự động sao lưu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupScreen(onBack: () -> Unit) {
    val viewModel = appViewModel(key = "backup") { BackupViewModel(it.gateway) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val csvChooserTitle = stringResource(R.string.backup_csv_share)
    val scope = rememberCoroutineScope()
    var csvRange by remember { mutableStateOf(CsvRange.MONTH) }

    // Hộp chọn file của hệ thống; mọi thao tác file chạy ở luồng IO trong các hàm đọc/ghi.
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.writeText(uri, viewModel.buildBackup()) }
                .onSuccess { viewModel.show(BackupMessage.BackupSaved) }
                .onFailure(viewModel::failed)
        }
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                context.contentResolver.writeText(uri, viewModel.buildCsv(csvRange, context.defaultCategoryLabels()))
            }.onSuccess { viewModel.show(BackupMessage.CsvSaved) }.onFailure(viewModel::failed)
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.readText(uri) }
                .onSuccess(viewModel::loadRestoreFile)
                .onFailure(viewModel::failed)
        }
    }
    val preferences = appViewModel { PreferencesViewModel(PreferencesRepository(it.gateway)) }
    val profileSaveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.writeText(uri, viewModel.buildProfile()) }
                .onSuccess { viewModel.show(BackupMessage.ProfileSaved) }
                .onFailure(viewModel::failed)
        }
    }
    val profileLoadLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.readText(uri) }
                .onSuccess { text -> viewModel.importProfile(text, onApplied = preferences::reload) }
                .onFailure(viewModel::failed)
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { context.contentResolver.readText(uri) }
                .onSuccess(viewModel::importOldApp)
                .onFailure(viewModel::failed)
        }
    }
    val ivyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching { IvyFileReader.readText(context.contentResolver.readBytes(uri)) }
                .onSuccess(viewModel::importIvy)
                .onFailure { viewModel.show(BackupMessage.InvalidFile) }
        }
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            // Giữ quyền ghi vào thư mục qua các lần khởi động máy
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            viewModel.setAutoFolder(uri.toString())
            enableAutoBackup(context)
        }
    }

    OverlayScaffold(title = stringResource(R.string.backup_title), onBack = onBack) {
        LazyColumn(
            contentPadding = rememberContentPadding(OVERLAY_BOTTOM_INSET),
            verticalArrangement = Arrangement.spacedBy(Dimens.Gap),
        ) {
            item(key = "message") { MessageBanner(state.message) }

            state.pendingRestore?.let { pending ->
                item(key = "pending") {
                    RestoreConfirm(
                        pending = pending,
                        working = state.working,
                        onConfirm = viewModel::confirmRestore,
                        onCancel = viewModel::cancelRestore,
                    )
                }
            }

            item(key = "backup") {
                SectionCard(R.string.backup_now, R.string.backup_now_hint) {
                    JwpButton(
                        text = stringResource(R.string.backup_now),
                        onClick = { backupLauncher.launch("jwp-backup-${todayVn()}.json") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    state.lastBackupAt?.let { at ->
                        JwpText(
                            text = stringResource(R.string.backup_last, LocalDateFormatter.current.dateTime(at)),
                            style = JwpTheme.type.caption,
                            color = JwpTheme.colors.textMuted,
                        )
                    }
                }
            }
            item(key = "auto") {
                SectionCard(R.string.backup_auto, R.string.backup_auto_hint) {
                    if (state.autoFolder == null) {
                        JwpText(
                            text = stringResource(R.string.backup_auto_never),
                            style = JwpTheme.type.caption,
                            color = JwpTheme.colors.textMuted,
                        )
                        JwpButton(
                            text = stringResource(R.string.backup_auto_choose),
                            onClick = { folderLauncher.launch(null) },
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        JwpText(text = stringResource(R.string.backup_auto_on), style = JwpTheme.type.bodyStrong)
                        JwpButton(
                            text = stringResource(R.string.backup_auto_change),
                            onClick = { folderLauncher.launch(null) },
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        JwpButton(
                            text = stringResource(R.string.backup_auto_off),
                            onClick = {
                                viewModel.setAutoFolder(null)
                                disableAutoBackup(context)
                            },
                            kind = ButtonKind.TONAL,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            item(key = "restore") {
                SectionCard(R.string.backup_restore, R.string.backup_restore_hint) {
                    JwpButton(
                        text = stringResource(R.string.backup_restore),
                        onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "csv") {
                SectionCard(R.string.backup_csv, R.string.backup_csv_hint) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        CsvRange.entries.forEach { range ->
                            JwpChip(
                                text = stringResource(range.labelRes()),
                                selected = csvRange == range,
                                onClick = { csvRange = range },
                            )
                        }
                    }
                    JwpButton(
                        text = stringResource(R.string.backup_csv),
                        onClick = { csvLauncher.launch("jwp-transactions-${todayVn()}.csv") },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    JwpButton(
                        text = stringResource(R.string.backup_csv_share),
                        onClick = {
                            scope.launch {
                                runCatching {
                                    context.shareTextFile(
                                        fileName = "jwp-transactions-${todayVn()}.csv",
                                        mimeType = "text/csv",
                                        text = viewModel.buildCsv(csvRange, context.defaultCategoryLabels()),
                                        chooserTitle = csvChooserTitle,
                                    )
                                }.onFailure(viewModel::failed)
                            }
                        },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "ivy") {
                SectionCard(R.string.backup_ivy, R.string.backup_ivy_hint) {
                    JwpButton(
                        text = stringResource(R.string.backup_ivy),
                        onClick = { ivyLauncher.launch(arrayOf("application/zip", "application/json", "*/*")) },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "profile") {
                SectionCard(R.string.profile_title, R.string.profile_hint) {
                    JwpButton(
                        text = stringResource(R.string.profile_export),
                        onClick = { profileSaveLauncher.launch("JWP-settings.json") },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    JwpButton(
                        text = stringResource(R.string.profile_import),
                        onClick = { profileLoadLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            item(key = "old") {
                SectionCard(R.string.backup_import_old, R.string.backup_import_old_hint) {
                    JwpButton(
                        text = stringResource(R.string.backup_import_old),
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        kind = ButtonKind.TONAL,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionCard(titleRes: Int, hintRes: Int, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(JwpTheme.colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        JwpText(text = stringResource(titleRes), style = JwpTheme.type.heading)
        JwpText(text = stringResource(hintRes), style = JwpTheme.type.caption, color = JwpTheme.colors.textMuted)
        content()
    }
}

@Composable
private fun MessageBanner(message: BackupMessage?) {
    val colors = JwpTheme.colors
    val (text, isError) = when (message) {
        null -> return
        BackupMessage.BackupSaved -> stringResource(R.string.backup_saved) to false
        BackupMessage.CsvSaved -> stringResource(R.string.backup_csv_saved) to false
        BackupMessage.ProfileSaved -> stringResource(R.string.profile_saved) to false
        is BackupMessage.ProfileImported ->
            stringResource(R.string.profile_imported, message.applied, message.skipped) to false
        is BackupMessage.Restored -> stringResource(R.string.backup_restore_done, message.rows) to false
        is BackupMessage.Imported -> {
            val r = message.report
            val ignored = r.ignoredGoals
            val first = stringResource(
                R.string.backup_import_done,
                r.accountsAdded.toInt(),
                r.categoriesAdded.toInt(),
                r.transactionsAdded.toInt(),
                r.transfersAdded.toInt(),
            )
            val second = stringResource(
                R.string.backup_import_extras,
                r.tagsAdded.toInt(),
                r.budgetsAdded.toInt(),
                r.schedulesAdded.toInt(),
                r.debtsAdded.toInt(),
            )
            val base = first + "\n" + second
            (if (ignored > 0) base + "\n" + stringResource(R.string.backup_import_ignored, ignored.toInt()) else base) to false
        }
        is BackupMessage.IvyImported -> {
            val r = message.report
            val ignored = r.ignoredBudgets + r.ignoredSchedules
            val base = stringResource(
                R.string.backup_ivy_done,
                r.accountsAdded.toInt(),
                r.transactionsAdded.toInt(),
                r.transfersAdded.toInt(),
                r.debtsAdded.toInt(),
            )
            (if (ignored > 0) base + "\n" + stringResource(R.string.backup_import_ignored, ignored.toInt()) else base) to false
        }
        BackupMessage.InvalidFile -> stringResource(R.string.backup_invalid_file) to true
        is BackupMessage.Failure -> stringResource(message.messageRes) to true
    }
    JwpText(text = text, color = if (isError) colors.expense else colors.income, style = JwpTheme.type.bodyStrong)
}

@Composable
private fun RestoreConfirm(pending: PendingRestore, working: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val colors = JwpTheme.colors
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(Dimens.RadiusLarge))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        JwpText(text = stringResource(R.string.backup_preview_title), style = JwpTheme.type.heading)
        JwpText(text = stringResource(R.string.backup_preview_rows, pending.preview.totalRows.toInt()))
        JwpText(text = stringResource(R.string.backup_restore_warning), style = JwpTheme.type.caption, color = colors.expense)
        JwpButton(
            text = stringResource(if (working) R.string.backup_working else R.string.backup_restore_confirm),
            onClick = onConfirm,
            kind = ButtonKind.DANGER,
            enabled = !working,
            modifier = Modifier.fillMaxWidth(),
        )
        JwpButton(
            text = stringResource(R.string.action_cancel),
            onClick = onCancel,
            kind = ButtonKind.TONAL,
            enabled = !working,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
