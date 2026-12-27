package com.jwp.app.feature.shell.navigation

import com.jwp.app.feature.entry.model.EntryRequest
import com.jwp.app.feature.plan.schedule.SchedulePrefill
import uniffi.jwp_core.Flow

/** Bảng trượt đang được yêu cầu mở. `null` nghĩa là không mở bảng nào. */
sealed interface SheetRequest {
    /** Nhập / sửa chi, thu hoặc chuyển tiền. */
    data class Entry(val request: EntryRequest) : SheetRequest

    /** Tạo ví (`accountId == null`) hoặc sửa ví. */
    data class AccountForm(val accountId: Long?) : SheetRequest

    data class AdjustBalance(val accountId: Long) : SheetRequest

    /** Tạo danh mục mới (`categoryId == null`, chọn chiều bằng `kind`) hoặc sửa danh mục. */
    data class CategoryForm(val categoryId: Long?, val kind: Flow) : SheetRequest

    /** Tạo nhãn mới (tagId rỗng) hoặc sửa nhãn. */
    data class TagForm(val tagId: Long?) : SheetRequest

    /** Tạo ngân sách mới (budgetId rỗng) hoặc sửa ngân sách. */
    data class BudgetForm(val budgetId: Long?) : SheetRequest

    /** Tạo lịch định kỳ (scheduleId rỗng, có thể điền sẵn từ gợi ý) hoặc sửa lịch. */
    data class ScheduleForm(val scheduleId: Long?, val prefill: SchedulePrefill? = null) : SheetRequest

    /** Thao tác với một kỳ của lịch: đã trả, bỏ qua, dời ngày, hoàn tác. */
    data class ScheduledItemAction(val scheduleId: Long, val dueDate: String) : SheetRequest

    /** Sửa số phải trả của kỳ sao kê gần nhất của một thẻ / ví trả sau. */
    data class CreditStatement(val accountId: Long) : SheetRequest

    /** Thêm khoản nợ mới. */
    data object DebtForm : SheetRequest

    /** Chia hoá đơn cho nhiều người. */
    data object SplitBill : SheetRequest

    /** Chi tiết khoản nợ: ghi trả bớt / vay thêm / lãi, xoá. */
    data class DebtDetail(val debtId: Long) : SheetRequest

    /** Đối chiếu số dư thật của một ví. */
    data class Reconcile(val accountId: Long) : SheetRequest

    /**
     * Quét biên lai: chụp / chọn ảnh, đọc chữ, rồi mở form nhập điền sẵn. `pasteNow`: dán ngay;
     * `imageUri`: đọc luôn ảnh này (ảnh vừa chụp được gợi ý).
     */
    data class ReceiptScan(val pasteNow: Boolean = false, val imageUri: String? = null) : SheetRequest

    /** Tạo (`envelopeId` rỗng, có thể điền sẵn từ gợi ý) hoặc sửa / xoá phong bì của kỳ lương. */
    data class EnvelopeForm(
        val envelopeId: Long?,
        val name: String = "",
        val amount: Long? = null,
        val categoryId: Long? = null,
    ) : SheetRequest

    /** Từng lần mua của một món. */
    data class ItemHistory(val nameKey: String, val name: String) : SheetRequest

    /** Tạo mục tiêu tiết kiệm (goalId rỗng) hoặc sửa / góp / xoá mục tiêu. */
    data class GoalForm(val goalId: Long?) : SheetRequest
}
