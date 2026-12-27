package com.jwp.app.feature.backup.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.ui.components.button.ButtonKind
import com.jwp.app.ui.components.button.JwpButton
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme
import com.jwp.app.ui.theme.dimension.Dimens

@Composable
internal fun SectionCard(titleRes: Int, hintRes: Int, content: @Composable () -> Unit) {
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
internal fun MessageBanner(message: BackupMessage?) {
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
                r.goalsAdded.toInt(),
            )
            (first + "\n" + second) to false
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
internal fun RestoreConfirm(pending: PendingRestore, working: Boolean, onConfirm: () -> Unit, onCancel: () -> Unit) {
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

/** Nút tonal rộng hết hàng trong một khối. */
@Composable
internal fun TonalButton(text: String, onClick: () -> Unit) {
    JwpButton(text = text, onClick = onClick, kind = ButtonKind.TONAL, modifier = Modifier.fillMaxWidth())
}

