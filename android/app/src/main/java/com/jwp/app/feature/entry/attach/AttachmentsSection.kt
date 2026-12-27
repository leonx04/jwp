package com.jwp.app.feature.entry.attach

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.jwp.app.R
import com.jwp.app.core.images.AttachmentStore
import com.jwp.app.feature.entry.form.EntryFormState
import com.jwp.app.feature.entry.form.EntryFormViewModel
import com.jwp.app.feature.entry.form.MAX_PHOTOS
import com.jwp.app.ui.components.form.FieldLabel
import com.jwp.app.ui.components.icon.JwpIcon
import com.jwp.app.ui.components.icon.JwpIconView
import com.jwp.app.ui.components.text.JwpText
import com.jwp.app.ui.theme.JwpTheme

private val THUMB = 72.dp

/**
 * Ảnh đính kèm (biên lai, hoá đơn): ảnh đã lưu, ảnh vừa chọn và ô thêm ảnh. Ảnh chỉ được sao chép và ghi khi
 * bấm Lưu; bỏ ảnh đã lưu cũng chỉ có hiệu lực khi Lưu.
 */
@Composable
fun AttachmentsSection(state: EntryFormState, viewModel: EntryFormViewModel) {
    val context = LocalContext.current
    val store = remember(context) { AttachmentStore(context.applicationContext) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) viewModel.addPhotos(uris.map(Uri::toString))
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(stringResource(R.string.attach_title))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.attachments.filter { it.id !in state.removedAttachmentIds }.forEach { attachment ->
                val thumb by produceState<ImageBitmap?>(null, attachment.fileName) { value = store.thumbnail(attachment.fileName) }
                Thumb(
                    bitmap = thumb,
                    onClick = {
                        val view = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(store.viewUri(attachment.fileName), "image/jpeg")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        runCatching { context.startActivity(view) }
                    },
                    onRemove = { viewModel.toggleRemoveAttachment(attachment.id) },
                )
            }
            state.newPhotos.forEach { uri ->
                val thumb by produceState<ImageBitmap?>(null, uri) { value = store.thumbnail(Uri.parse(uri)) }
                Thumb(bitmap = thumb, onClick = null, onRemove = { viewModel.removeNewPhoto(uri) })
            }
            if (state.photoCount < MAX_PHOTOS) AddTile {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        }
        if (state.photoCount > 0) {
            JwpText(
                text = stringResource(R.string.attach_hint),
                style = JwpTheme.type.caption,
                color = JwpTheme.colors.textMuted,
            )
        }
    }
}

@Composable
private fun Thumb(bitmap: ImageBitmap?, onClick: (() -> Unit)?, onRemove: () -> Unit) {
    val colors = JwpTheme.colors
    Box(Modifier.size(THUMB)) {
        val base = Modifier.size(THUMB).clip(RoundedCornerShape(12.dp)).background(colors.surface)
        Box(
            if (onClick != null) base.clickable(role = Role.Image, onClick = onClick) else base,
            contentAlignment = Alignment.Center,
        ) {
            if (bitmap != null) {
                Image(bitmap = bitmap, contentDescription = stringResource(R.string.attach_title), contentScale = ContentScale.Crop, modifier = Modifier.size(THUMB))
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(role = Role.Button, onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            JwpIconView(JwpIcon.CLOSE, contentDescription = stringResource(R.string.attach_remove), tint = Color.White, size = 14.dp)
        }
    }
}

@Composable
private fun AddTile(onClick: () -> Unit) {
    val colors = JwpTheme.colors
    Box(
        Modifier
            .size(THUMB)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        JwpIconView(JwpIcon.PLUS, contentDescription = stringResource(R.string.attach_add), tint = colors.textMuted, size = 24.dp)
    }
}
