# Phase 2: Ví, danh mục, giao dịch thu/chi

## Mục tiêu
Ghi lại thu chi trên nhiều ví, có danh mục và số dư đúng.

## Đã làm
- **Ví**: tạo/sửa/lưu trữ (không xoá để giữ lịch sử), loại ví (tiền mặt, ngân hàng, ví điện tử, thẻ tín dụng, khác), số dư ban đầu (cho phép âm), cờ "tính vào tổng số dư", tổng số dư.
- **Danh mục**: 13 danh mục mặc định lưu bằng `key` (giao diện dịch theo key); danh mục tự tạo lưu `name`. Danh mục mặc định không đổi tên được, chỉ ẩn được.
- **Giao dịch thu/chi**: tạo/sửa/xoá, ghi chú, thời điểm; kiểm tra ví tồn tại và chưa lưu trữ; danh mục phải cùng chiều thu/chi và chưa ẩn.
- **Danh sách**: lọc theo ví, danh mục, chiều, khoảng thời gian; tìm trong ghi chú (ký tự `%` `_` được coi là chữ thường, không phải ký tự đại diện); phân trang; mới nhất trước.
- **Số dư ví** = số dư ban đầu + thu − chi (+ chuyển tiền từ Phase 3).

## File chính
- `rust/src/features/accounts/`, `categories/`, `transactions/` (`model.rs`, `logic.rs`, `repo.rs`)
- `rust/migrations/0002_accounts_transactions.sql`

## API (Kotlin, qua UniFFI)
- Ví: `listAccounts(includeArchived)`, `createAccount(input)`, `updateAccount(id, input)`, `archiveAccount(id, archived)`, `totalBalance()`
- Danh mục: `listCategories(includeArchived)`, `createCategory`, `updateCategory`, `archiveCategory`
- Giao dịch: `listTransactions(filter)`, `createTransaction`, `updateTransaction`, `deleteTransaction`

## Dữ liệu
Bảng `accounts`, `categories`, `transactions` (xem migration). Ràng buộc ở cả hai tầng: `CHECK` trong SQL (độ dài tên, giá trị enum, `amount > 0`) và kiểm tra ở `logic.rs`.

## Test hiện có (Rust)
| Nơi | Kiểm cái gì |
|---|---|
| `accounts::logic` | làm sạch tên, giới hạn số dư ban đầu, tổng số dư bỏ qua ví loại trừ/lưu trữ |
| `accounts::repo` | số dư = ban đầu + thu − chi; các ví không lẫn số dư; ẩn ví lưu trữ; sửa; lưu trữ giữ lịch sử |
| `accounts::model` | enum loại ví khớp ràng buộc DB, đọc/ghi qua SQLite |
| `categories::repo` | danh mục mặc định có đủ hai chiều; tạo/đổi tên danh mục tự tạo; danh mục mặc định không đổi tên được nhưng ẩn được |
| `transactions::logic` | số tiền dương và trong giới hạn; làm sạch ghi chú; giới hạn phân trang; thoát ký tự đại diện khi tìm |
| `transactions::repo` | tạo/sửa/xoá; giao dịch làm đổi số dư; từ chối ví lạ/lưu trữ; danh mục sai chiều; lọc, sắp xếp, phân trang; tìm kiếm đúng nghĩa đen |

## Kịch bản kiểm thử tự động
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P2-01 | Chưa có ví | tạo ví "Tiền mặt" số dư ban đầu 100.000 | số dư ví là 100.000 |
| P2-02 | Ví số dư 100.000 | thêm thu 500.000 và chi 120.000 | số dư 480.000 |
| P2-03 | Hai ví A, B | thêm thu cho A | số dư B không đổi |
| P2-04 | Ví đã có giao dịch | lưu trữ ví | ví biến mất khỏi danh sách mặc định, giao dịch cũ còn |
| P2-05 | Ví đã lưu trữ | thêm giao dịch vào ví đó | `InvalidInput` |
| P2-06 | Giao dịch chi | gắn danh mục "Lương" (thu) | `InvalidInput` |
| P2-07 | Giao dịch chi | gắn danh mục "Ăn uống" | tạo được |
| P2-08 | Số tiền 0 hoặc âm | tạo giao dịch | `InvalidInput` |
| P2-09 | Ghi chú chứa `100%` | tìm "100%" | chỉ ra giao dịch chứa đúng `100%`, không khớp `1000` |
| P2-10 | 3 giao dịch | liệt kê, không lọc | thứ tự mới nhất trước |
| P2-11 | Giao dịch của nhiều ví | lọc theo ví A | chỉ giao dịch của A |
| P2-12 | Danh mục mặc định "Ăn uống" | đổi tên | `InvalidInput` |
| P2-13 | Danh mục mặc định | ẩn rồi liệt kê | không còn trong danh sách mặc định |
| P2-14 | Ví 1 tính vào tổng, ví 2 không | `totalBalance()` | chỉ cộng ví 1 |
| P2-15 | `id` không tồn tại | sửa/xoá | `NotFound` |

## Chưa làm / hạn chế
- Chưa có tag, chưa có gợi ý theo lịch sử (Phase 5).
- Chưa có màu/icon riêng cho danh mục.
