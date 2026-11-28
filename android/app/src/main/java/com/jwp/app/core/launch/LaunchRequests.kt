package com.jwp.app.core.launch

import android.content.Context
import android.content.Intent
import com.jwp.app.MainActivity
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ACTION_QUICK_ENTRY = "com.jwp.app.action.QUICK_ENTRY"
private const val EXTRA_TITLE = "title"
private const val EXTRA_AMOUNT = "amount"
private const val EXTRA_ACCOUNT = "account"

/** Intent mở app thẳng vào form chi đã điền sẵn (dùng cho nút trên widget). */
fun quickEntryIntent(context: Context, title: String, amount: Long, accountId: Long): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_QUICK_ENTRY)
        .putExtra(EXTRA_TITLE, title)
        .putExtra(EXTRA_AMOUNT, amount)
        .putExtra(EXTRA_ACCOUNT, accountId)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/**
 * Yêu cầu mở từ bên ngoài, giữ lại đến khi khung app dựng xong (kể cả phải mở khoá trước). Mỗi yêu cầu chỉ xử lý
 * một lần.
 */
class LaunchRequests {
    private val _pending = MutableStateFlow<EntryPrefill?>(null)
    val pending: StateFlow<EntryPrefill?> = _pending.asStateFlow()

    /** Đọc intent mở app; intent khác (mở bình thường) thì bỏ qua. */
    fun accept(intent: Intent?) {
        if (intent?.action != ACTION_QUICK_ENTRY) return
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty().take(MAX_TITLE)
        val amount = intent.getLongExtra(EXTRA_AMOUNT, 0L)
        val account = intent.getLongExtra(EXTRA_ACCOUNT, 0L)
        _pending.value = EntryPrefill(
            kind = EntryKind.EXPENSE,
            amount = amount.takeIf { it > 0 },
            title = title,
            accountId = account.takeIf { it > 0 },
        )
        // Xoay màn hình dựng lại Activity với cùng intent: đã nhận thì xoá dấu để không mở form lần nữa
        intent.action = null
    }

    fun consume() {
        _pending.value = null
    }

    private companion object {
        const val MAX_TITLE = 80
    }
}
