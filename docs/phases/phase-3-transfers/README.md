# Phase 3: Chuyển tiền giữa ví

## Mục tiêu
Chuyển tiền giữa các ví kèm phí, điều chỉnh số dư, và tóm tắt thu/chi theo kỳ.

## Đã làm
- **Chuyển tiền**: một dòng = một lần chuyển (không thể trừ ví này mà quên cộng ví kia). Ví nguồn bị trừ `số tiền + phí`, ví đích được cộng `số tiền`. `CHECK` trong SQL chặn nguồn trùng đích.
- **Cặp ví hay chuyển**: gợi ý nhanh ("MB → Momo"), bỏ qua ví đã lưu trữ.
- **Điều chỉnh số dư**: đưa số dư ví về đúng số thực tế bằng một giao dịch thu/chi bù chênh lệch, đánh dấu `is_adjustment` để thống kê bỏ qua.
- **Tóm tắt thu/chi** trong khoảng thời gian: bỏ qua điều chỉnh số dư và ví không tính vào tổng.
- Sửa công thức số dư ví: dùng truy vấn con riêng cho từng bảng để các phép JOIN không nhân đôi dòng.

## File chính
- `rust/src/features/transfers/` (`model.rs`, `logic.rs`, `repo.rs`)
- `rust/src/features/transactions/repo.rs` (`adjust_balance`, `summary`)
- `rust/migrations/0003_transfers.sql`

## API (Kotlin, qua UniFFI)
- `createTransfer`, `updateTransfer`, `deleteTransfer`, `listTransfers(filter)`, `frequentTransferPairs(limit)`
- `adjustBalance(accountId, targetBalance, occurredAt)` → giao dịch hoặc `null` nếu đã khớp
- `flowSummary(from, to)` → `{ income, expense }`

## Test hiện có (Rust)
| Nơi | Kiểm cái gì |
|---|---|
| `transfers::logic` | nguồn ≠ đích; số tiền > 0; phí ≥ 0; làm sạch ghi chú |
| `transfers::repo` | phí chỉ trừ ví nguồn; tổng tiền chỉ giảm đúng bằng phí; sửa/xoá khôi phục số dư; ví lạ/lưu trữ bị từ chối; DB tự chặn chuyển cho chính nó; lọc theo ví, theo khoảng; cặp hay dùng |
| `transactions::logic` | hướng và độ lớn khoản điều chỉnh |
| `transactions::repo` | điều chỉnh làm số dư khớp mục tiêu; từ chối ví lưu trữ/lạ; giao dịch tay không phải điều chỉnh; tóm tắt bỏ qua điều chỉnh và ví loại trừ |

## Kịch bản kiểm thử tự động
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P3-01 | Ví MB 1.000.000, ví Momo 0 | chuyển 300.000 phí 5.000 | MB còn 695.000, Momo 300.000 |
| P3-02 | Hai ví | chuyển có phí | tổng tiền các ví giảm đúng bằng phí |
| P3-03 | Một lần chuyển | sửa số tiền | số dư hai ví cập nhật đúng |
| P3-04 | Một lần chuyển | xoá | số dư hai ví về như ban đầu |
| P3-05 | Nguồn trùng đích | tạo chuyển | `InvalidInput` |
| P3-06 | Ví đích đã lưu trữ | tạo chuyển | `InvalidInput` |
| P3-07 | Ví số dư 1.000, mục tiêu 1.500 | `adjustBalance` | thêm khoản thu 500, số dư 1.500, `isAdjustment = true` |
| P3-08 | Ví số dư 1.500, mục tiêu 200 | `adjustBalance` | thêm khoản chi 1.300 |
| P3-09 | Số dư đã bằng mục tiêu | `adjustBalance` | trả `null`, không thêm giao dịch |
| P3-10 | Tháng có thu, chi, một khoản điều chỉnh | `flowSummary` | điều chỉnh không được tính |
| P3-11 | Ví "không tính vào tổng" có chi tiêu | `flowSummary` | không tính khoản đó |
| P3-12 | Chuyển A→B hai lần, B→C một lần | `frequentTransferPairs` | A→B đứng đầu với số lần 2 |

## Chưa làm / hạn chế
- Chưa có chuyển tiền định kỳ.
- Phí chuyển chưa tự tạo khoản chi riêng "Phí giao dịch"; phí nằm trong chính lần chuyển.
