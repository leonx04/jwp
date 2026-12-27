package com.jwp.app.feature.entry.form

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.jwp.app.feature.entry.fuel.isFuelText
import com.jwp.app.feature.entry.model.EntryKind
import com.jwp.app.feature.items.editor.ItemDraft
import uniffi.jwp_core.Account
import uniffi.jwp_core.Attachment
import uniffi.jwp_core.Category
import uniffi.jwp_core.Flow
import uniffi.jwp_core.LastFuel
import uniffi.jwp_core.Tag
import uniffi.jwp_core.TitleSuggestion
import uniffi.jwp_core.TransferPair

/** Số ảnh tối đa của một giao dịch (lõi cũng kiểm). */
const val MAX_PHOTOS = 5

/** Trạng thái form nhập chi / thu / chuyển tiền (cả tạo mới lẫn sửa). */
@Immutable
data class EntryFormState(
    val kind: EntryKind,
    /** Đang sửa một bản ghi có sẵn (chưa có thì là tạo mới). */
    val editing: Boolean = false,
    /** Số tiền người dùng gõ (`50k`, `1,5tr`...); Rust đọc ra số đồng khi lưu. */
    val amountText: String = "",
    val title: String = "",
    val note: String = "",
    /** Thời điểm xảy ra, mili-giây UTC. */
    val whenMs: Long = System.currentTimeMillis(),
    /** Ví của giao dịch; với chuyển tiền là ví nguồn. */
    val accountId: Long? = null,
    val categoryId: Long? = null,
    /** Người dùng đã tự chạm chọn danh mục (kể cả "không chọn"): app không tự đổi nữa. */
    val categoryPicked: Boolean = false,
    /** Danh mục đang chọn là do app tự đề xuất từ lịch sử. */
    val autoCategory: Boolean = false,
    /** Chỉ dùng khi chuyển tiền: ví nhận. */
    val toAccountId: Long? = null,
    val feeText: String = "",
    val accounts: List<Account> = emptyList(),
    val categories: List<Category> = emptyList(),
    val frequentPairs: List<TransferPair> = emptyList(),
    /** Mọi nhãn có sẵn và các nhãn đang gắn vào giao dịch này. */
    val tags: List<Tag> = emptyList(),
    val tagIds: Set<Long> = emptySet(),
    /** Nhãn gợi ý theo tiêu đề đang gõ (từng gắn với cùng tiêu đề). */
    val suggestedTagIds: List<Long> = emptyList(),
    /** Gợi ý tiêu đề từ lịch sử, theo chữ đang gõ. */
    val suggestions: List<TitleSuggestion> = emptyList(),
    /** Câu nhập nhanh người dùng đang gõ (vd "phở 50k"). */
    val quickText: String = "",
    /** Ảnh đã lưu của giao dịch, ảnh vừa chọn (địa chỉ, chưa lưu) và ảnh đã đánh dấu bỏ. */
    val attachments: List<Attachment> = emptyList(),
    val newPhotos: List<String> = emptyList(),
    val removedAttachmentIds: Set<Long> = emptySet(),
    /** Các món của khoản chi (chi tiết hoá đơn). */
    val items: List<ItemDraft> = emptyList(),
    /** Giá xăng mỗi lít và số km công tơ mét (chỉ khi là khoản đổ xăng). */
    val fuelPriceText: String = "",
    val fuelOdometerText: String = "",
    /** Lần đổ xăng trước, để gợi ý giá. */
    val lastFuel: LastFuel? = null,
    val loading: Boolean = true,
    val saving: Boolean = false,
    /** Đã bấm xoá một lần; lần bấm thứ hai mới xoá thật. */
    val confirmingDelete: Boolean = false,
    @StringRes val errorRes: Int? = null,
    val done: Boolean = false,
) {
    val isTransfer: Boolean get() = kind == EntryKind.TRANSFER

    /** Số ảnh sẽ có sau khi lưu. */
    val photoCount: Int get() = attachments.count { it.id !in removedAttachmentIds } + newPhotos.size

    /** Khoản chi có tiêu đề đổ xăng: hiện ô giá xăng. */
    val isFuel: Boolean get() = kind == EntryKind.EXPENSE && isFuelText(title)

    /** Chiều thu/chi của giao dịch; `null` nếu là chuyển tiền. */
    val flow: Flow?
        get() = when (kind) {
            EntryKind.EXPENSE -> Flow.EXPENSE
            EntryKind.INCOME -> Flow.INCOME
            EntryKind.TRANSFER -> null
        }

    /** Ví nguồn đang chọn; mặc định là ví đầu tiên (không trùng ví nhận đã định sẵn, vd. khi trả sao kê). */
    val effectiveAccountId: Long?
        get() = accountId ?: accounts.firstOrNull { it.id != toAccountId }?.id ?: accounts.firstOrNull()?.id

    /** Ví nhận đang chọn; mặc định là ví đầu tiên khác ví nguồn. */
    val effectiveToAccountId: Long?
        get() = toAccountId?.takeIf { it != effectiveAccountId }
            ?: accounts.firstOrNull { it.id != effectiveAccountId }?.id

    /** Danh mục cùng chiều thu/chi với giao dịch. */
    val categoriesForKind: List<Category>
        get() = flow?.let { f -> categories.filter { it.kind == f } }.orEmpty()

    /** Danh mục đang chọn, chỉ hợp lệ nếu cùng chiều. */
    val effectiveCategoryId: Long?
        get() = categoryId?.takeIf { id -> categoriesForKind.any { it.id == id } }

    /**
     * Áp danh mục app đề xuất cho tiêu đề đang gõ. Chỉ khi tạo mới và người dùng chưa tự chọn; hết đề xuất thì
     * gỡ danh mục mà app đã tự chọn trước đó.
     */
    fun withAutoCategory(suggested: Long?): EntryFormState = when {
        editing || isTransfer || categoryPicked -> this
        suggested != null && categoriesForKind.any { it.id == suggested } -> copy(categoryId = suggested, autoCategory = true)
        autoCategory -> copy(categoryId = null, autoCategory = false)
        else -> this
    }

    /** Cặp ví hay chuyển, bỏ cặp tham chiếu ví đã lưu trữ hoặc không còn. */
    val usablePairs: List<TransferPair>
        get() {
            val ids = accounts.map { it.id }.toSet()
            return frequentPairs.filter { it.fromAccountId in ids && it.toAccountId in ids }
        }
}
