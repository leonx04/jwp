# Phase 17: Tiện ích dùng hằng ngày (vuốt, ảnh, chia hoá đơn...)

Bổ sung sau khi so với các app chi tiêu phổ biến (Money Lover, MISA, Spendee, YNAB). Mọi thay đổi đã qua test Rust, test và lint Android; **chưa xem trên máy**.

## Đã làm

| Tính năng | Ở đâu |
|---|---|
| Vuốt dòng giao dịch: phải = nhân bản (mở form mới điền sẵn), trái = lộ nút Xoá (bấm nút là xác nhận) | `ui/components/swipe/SwipeActionRow.kt`, `TimelineRows.kt`, `TransactionsViewModel.delete` |
| Biểu đồ cột chi 7 ngày trên thẻ "Hôm nay còn được chi" | `SpendSparkline.kt`, `reports::recent_daily_expense` |
| Thẻ "Sức khoẻ tài chính" ở màn Phân tích (tỉ lệ tiết kiệm, số dư đủ chi mấy tháng) | `HealthCard.kt`, `reports::health`, `health_snapshot` |
| Thêm icon: phí cầu đường, gói đăng ký, cây cảnh, học thêm, khám sức khoẻ, chùa, cưới hỏi, phí ngân hàng, thuế | `IconCatalog.kt` |
| Rung xác nhận khi lưu form; gom 13 đoạn đóng form lặp lại | `CloseWhenDone.kt` |
| Ô Cài đặt nhanh "Ghi nhanh" và lối tắt "Thêm khoản thu" | `QuickAddTileService.kt`, `shortcuts.xml` |
| Chia hoá đơn đều: phần mình = khoản chi, phần mỗi người khác = khoản cho vay cùng ví; lỗi giữa chừng thì gỡ lại | `debts::logic::split_equal`, `api/lending.rs::split_bill`, `feature/debts/split/` |
| Đính kèm tối đa 5 ảnh vào giao dịch | migration `0017_attachments.sql`, `features/attachments/`, `AttachmentStore.kt`, `AttachmentsSection.kt` |

## API mới (Rust → Kotlin)

`recent_daily_expense(days)`, `financial_health()`, `preview_split(total, people)`, `split_bill(input)`,
`list_attachments(tx)`, `add_attachment(tx, file_name)`, `remove_attachment(id)`, `list_attachment_files()`.

## Quy ước

- Chia hoá đơn: số dư khi chia không hết thuộc về người trả (mình), nên phần của mỗi người khác là số tròn dưới. Cần ít nhất 1 người khác, tối đa 20; tổng ≥ số người chia.
- Sức khoẻ tài chính chỉ tính các tháng **đã trọn vẹn** (bỏ tháng đang chạy) và chỉ những tháng có chi, tối đa 3 tháng gần nhất.
- Ảnh đính kèm: DB chỉ giữ tên file (kiểm chặt: chữ thường, số, `-`, `_`, đuôi jpg/jpeg/png/webp). File nằm ở `files/attachments/`, ảnh được thu về cạnh dài 1600px. **Ảnh không nằm trong file sao lưu JSON.** Khôi phục từ sao lưu thì ảnh cũ mất liên kết và file mồ côi bị dọn khi mở app (sau 24 giờ).
- Việc thêm / bỏ ảnh chỉ có hiệu lực khi bấm Lưu; một ảnh lỗi không làm hỏng việc lưu giao dịch.

## Test hiện có

| Test | Ở đâu | Kiểm |
|---|---|---|
| `recent_daily_expense_fills_missing_days_with_zero` | `reports/repo.rs` | ngày không chi là 0, bỏ khoản ngoài khoảng |
| `health_*` (3 test) | `reports/logic.rs` | bỏ tháng đang chạy và tháng trống; không có lịch sử thì không có số tháng; số dư âm = 0 |
| `remainder_stays_with_the_payer`, `split_rejects_*`, `people_are_trimmed_*` | `debts/logic.rs` | chia đều, giới hạn, tên trùng |
| `split_bill_records_my_share_and_loans`, `split_bill_failure_leaves_nothing_behind` | `api/lending.rs` | số dư ví, thống kê chi chỉ có phần mình, gỡ lại khi lỗi |
| `accepts_plain_image_names`, `rejects_paths_and_odd_names` | `attachments/logic.rs` | tên file hợp lệ, chặn `../` |
| `add_list_remove_roundtrip`, `limits_and_duplicates_are_rejected`, `deleting_the_transaction_drops_its_attachments` | `attachments/repo.rs` | thêm / xoá, tối đa 5, trùng tên, xoá giao dịch kéo theo ảnh |

## Kịch bản kiểm trên máy

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P17-1 | Có vài giao dịch ở tab Giao dịch | Vuốt một dòng sang phải | Lộ nút "Nhân bản"; bấm thì mở form mới có sẵn số tiền, tiêu đề, ví, danh mục, ngày là bây giờ |
| P17-2 | Như trên | Vuốt sang trái rồi bấm "Xoá" | Giao dịch biến mất, số dư ví cập nhật; chạm dòng khi đang mở chỉ đóng nút, không mở form |
| P17-3 | Có chi trong 7 ngày qua | Mở Hôm nay | Thẻ "còn được chi" có biểu đồ cột, cột cuối (hôm nay) đậm |
| P17-4 | Có ít nhất 1 tháng trước có chi | Mở Phân tích (tháng này) | Thẻ "Sức khoẻ tài chính"; sang tháng trước thì thẻ ẩn |
| P17-5 | Có ví | Ví → Nợ → "Chia hoá đơn": tổng 300.000, thêm 2 người | Xem trước "Mỗi người 100.000 · phần của bạn 100.000"; Lưu thì ví giảm 300.000, tab Nợ có 2 khoản cho vay, Phân tích chỉ tính chi 100.000 |
| P17-6 | Đang sửa một khoản chi | Thêm 2 ảnh rồi Lưu; mở lại | Thấy 2 ảnh; chạm ảnh mở trong app xem ảnh; bấm × rồi Lưu thì ảnh mất |
| P17-7 | Kéo thanh trạng thái | Thêm ô "Ghi nhanh" vào Cài đặt nhanh rồi chạm | App mở thẳng form chi trống |
| P17-8 | Giữ icon app | Chọn "Thêm khoản thu" | Mở form thu trống |

## Chưa làm / hạn chế

- Chưa kiểm trên máy (xem bảng kịch bản).
- Chia hoá đơn chỉ chia đều; chưa chia theo tỉ lệ hay số tiền tuỳ ý (sửa từng khoản nợ sau khi tạo được).
- Xoá bằng vuốt không có hoàn tác (xoá làm mất nhãn và món chi tiết, nên không tạo lại được nguyên vẹn).
- Chưa hỗ trợ ví ngoại tệ và tỷ giá.
