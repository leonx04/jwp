package com.jwp.app.core.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.jwp.app.MainActivity
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.entry.model.EntryPrefill
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val ACTION_QUICK_ENTRY = "com.jwp.app.action.QUICK_ENTRY"

/** Hành động của lối tắt khi giữ biểu tượng app (khai báo trong `res/xml/shortcuts.xml`). */
private const val ACTION_ADD_EXPENSE = "com.jwp.app.action.ADD_EXPENSE"
private const val ACTION_ADD_INCOME = "com.jwp.app.action.ADD_INCOME"
private const val ACTION_SCAN_LATEST = "com.jwp.app.action.SCAN_LATEST"

private const val ACTION_OPEN_DUE = "com.jwp.app.action.OPEN_DUE"
private const val ACTION_OPEN_CREDIT = "com.jwp.app.action.OPEN_CREDIT"
private const val EXTRA_CREDIT_ACCOUNT = "credit_account"
private const val EXTRA_SCHEDULE = "schedule_id"
private const val EXTRA_DUE_DATE = "due_date"
private const val EXTRA_TITLE = "title"
private const val EXTRA_AMOUNT = "amount"
private const val EXTRA_ACCOUNT = "account"

/** Việc app được nhờ làm khi mở từ bên ngoài. */
sealed interface LaunchRequest {
    /** Mở form chi đã điền sẵn (nút trên widget). */
    data class Entry(val prefill: EntryPrefill) : LaunchRequest

    /** Mở form chi trống (lối tắt). */
    data object AddExpense : LaunchRequest

    /** Mở form thu trống (lối tắt). */
    data object AddIncome : LaunchRequest

    /** Quét ảnh chụp màn hình mới nhất, không có thì mở màn quét (lối tắt). */
    data object ScanLatest : LaunchRequest

    /** Mở thẳng một kỳ phải trả (chạm vào thông báo nhắc hạn). */
    data class OpenDue(val scheduleId: Long, val dueDate: String) : LaunchRequest

    /** Mở thẳng kỳ sao kê của một thẻ / ví trả sau (chạm vào thông báo nhắc hạn thẻ). */
    data class OpenCredit(val accountId: Long) : LaunchRequest

    /** Ảnh được chia sẻ từ app khác. */
    data class SharedImages(val uris: List<String>) : LaunchRequest
}

/** Intent mở form chi trống (dùng cho ô Cài đặt nhanh). */
fun addExpenseIntent(context: Context): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_ADD_EXPENSE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Intent mở app thẳng vào kỳ phải trả của một lịch (dùng cho thông báo nhắc hạn). */
fun openDueIntent(context: Context, scheduleId: Long, dueDate: String): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_DUE)
        .putExtra(EXTRA_SCHEDULE, scheduleId)
        .putExtra(EXTRA_DUE_DATE, dueDate)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

/** Intent mở app thẳng vào kỳ sao kê của một thẻ / ví trả sau. */
fun openCreditIntent(context: Context, accountId: Long): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_CREDIT)
        .putExtra(EXTRA_CREDIT_ACCOUNT, accountId)
        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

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
    private val _pending = MutableStateFlow<LaunchRequest?>(null)
    val pending: StateFlow<LaunchRequest?> = _pending.asStateFlow()

    /** Đọc intent mở app; intent khác (mở bình thường) thì bỏ qua. */
    fun accept(intent: Intent?, ownPackage: String) {
        if (intent == null) return
        // Mở lại từ danh sách ứng dụng gần đây thì hệ thống phát lại intent cũ: không làm lại việc đó
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val request = read(intent, ownPackage) ?: return
        _pending.value = request
        // Dựng lại Activity (đổi cỡ chữ...) vẫn thấy intent này: đã nhận thì xoá dấu
        intent.action = null
    }

    fun consume() {
        _pending.value = null
    }

    private fun read(intent: Intent, ownPackage: String): LaunchRequest? = when (intent.action) {
        ACTION_QUICK_ENTRY -> LaunchRequest.Entry(prefillOf(intent))
        ACTION_ADD_EXPENSE -> LaunchRequest.AddExpense
        ACTION_ADD_INCOME -> LaunchRequest.AddIncome
        ACTION_SCAN_LATEST -> LaunchRequest.ScanLatest
        ACTION_OPEN_DUE -> openDue(intent)
        ACTION_OPEN_CREDIT -> intent.getLongExtra(EXTRA_CREDIT_ACCOUNT, 0L).takeIf { it > 0 }?.let(LaunchRequest::OpenCredit)
        Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> sharedImages(intent, ownPackage)
        else -> null
    }

    private fun openDue(intent: Intent): LaunchRequest? {
        val schedule = intent.getLongExtra(EXTRA_SCHEDULE, 0L)
        val due = intent.getStringExtra(EXTRA_DUE_DATE).orEmpty()
        return if (schedule > 0 && due.isNotBlank()) LaunchRequest.OpenDue(schedule, due) else null
    }

    private fun sharedImages(intent: Intent, ownPackage: String): LaunchRequest? {
        if (intent.type?.startsWith("image/") != true) return null
        val streams: List<Uri> = if (intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java))
        }
        val usable = usableImageUris(streams.map(Uri::toString), ownPackage)
        return usable.takeIf { it.isNotEmpty() }?.let(LaunchRequest::SharedImages)
    }

    private fun prefillOf(intent: Intent): EntryPrefill {
        val amount = intent.getLongExtra(EXTRA_AMOUNT, 0L)
        val account = intent.getLongExtra(EXTRA_ACCOUNT, 0L)
        return EntryPrefill(
            kind = EntryKind.EXPENSE,
            amount = amount.takeIf { it > 0 },
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty().take(MAX_TITLE),
            accountId = account.takeIf { it > 0 },
        )
    }

    private companion object {
        const val MAX_TITLE = 80
    }
}
