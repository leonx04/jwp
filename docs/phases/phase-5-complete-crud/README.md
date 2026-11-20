# Phase 5: Hoàn thiện ví, danh mục, giao dịch, chuyển tiền

## Mục tiêu
Dùng được đủ thao tác cơ bản của app cũ: sửa/xoá giao dịch, chuyển tiền, điều chỉnh số dư, quản lý ví (kể cả thẻ trả sau) và danh mục, chọn ngày giờ.

## Đã làm
**Lõi Rust**
- Tiêu đề (`title`) tách khỏi ghi chú cho giao dịch và chuyển tiền (migration 0005).
- Tìm kiếm **không dấu**: `core/text` bỏ dấu tiếng Việt, viết thường, `đ`→`d`; khoá `search_key` (tiêu đề + ghi chú) và `title_key` lưu sẵn trong DB; dòng cũ được điền lại khi mở DB (`reindex_search_keys`).
- Ví trả sau / thẻ tín dụng: hạn mức, ngày chốt sao kê, ngày đến hạn (1–31), ví thanh toán (phải tồn tại, không phải chính nó).
- Sắp xếp thứ tự ví (`reorder_accounts`), lấy một bản ghi (`get_account`, `get_transaction`, `get_transfer`).
- Nhập từ file JWP cũ giữ **tiêu đề và ghi chú tách riêng**.

**Giao diện (Kotlin)**
- **Form nhập thống nhất** (`feature/entry`): Chi / Thu / Chuyển tiền, tạo mới và sửa; tiêu đề, ghi chú, chọn ngày giờ (hộp chọn của hệ thống), danh mục theo chiều thu/chi; chuyển tiền có phí, đổi chiều ví, chip "hay dùng"; xoá có xác nhận bằng chạm hai lần.
- Chạm vào một dòng ở Hôm nay / Giao dịch / chi tiết ví để mở form sửa.
- **Chi tiết ví** (`feature/accounts/detail`): số dư, thông tin thẻ, hạn mức còn lại, nút Sửa / Điều chỉnh / Chuyển tiền, lịch sử riêng của ví.
- **Sửa ví** (`accounts/form`): tên, loại, số dư ban đầu, màu (11 màu), "tính vào tổng", trường thẻ trả sau, lưu trữ / bỏ lưu trữ.
- **Điều chỉnh số dư** (`accounts/adjust`): nhập số dư thực tế, app ghi khoản bù (không tính vào thống kê).
- **Danh sách ví** (`accounts/list`): sắp xếp bằng nút lên/xuống, hiện/ẩn ví đã lưu trữ.
- **Quản lý danh mục** (`categories`): thêm, sửa tên và màu, ẩn/hiện; danh mục mặc định chỉ ẩn/hiện.
- Màn phủ toàn màn có nút Back (kể cả nút Back của hệ thống), bảng trượt kính luôn nằm trên cùng.

**Cấu trúc**: mỗi chức năng một thư mục riêng (xem [CONVENTIONS](../../CONVENTIONS.md)), cả Kotlin lẫn Rust.

## File chính
- Rust: `rust/migrations/0005_*.sql`, `rust/src/core/text/`, `features/{accounts,transactions,transfers}/`
- Kotlin: `feature/entry/{model,form}`, `feature/accounts/{list,form,adjust,detail,common}`, `feature/categories/{list,form}`, `feature/shell/navigation`, `ui/components/overlay`, `ui/components/datetime`, `ui/components/colorpicker`

## API mới (Kotlin)
`getAccount`, `reorderAccounts`, `getTransaction`, `getTransfer`; `TransactionInput.title`, `TransferInput.title`; `AccountInput.{creditLimit, statementDay, dueDay, paymentAccountId}`.

## Test hiện có
| Nơi | Số test | Kiểm cái gì |
|---|---|---|
| Rust `core::text` | 5 | bỏ dấu, dạng dựng sẵn và tổ hợp, khoảng trắng, khoá tìm kiếm |
| Rust `transactions` | thêm 6 | tiêu đề, khoá, tìm không dấu theo tiêu đề và ghi chú, điền lại khoá dòng cũ, vòng đời tiêu đề |
| Rust `accounts` | thêm 4 | trường thẻ, ví thanh toán, sắp xếp, kiểm tra ngày |
| Rust tổng | 96 | |
| Kotlin JVM | 15 | bản dịch khớp, dòng thời gian, khoảng tháng, chữ cái đầu |

## Kịch bản kiểm thử tự động
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P5-01 | Có ví, vào Hôm nay | bấm +, chọn Chi, nhập `50k`, tiêu đề "Phở", chọn danh mục Ăn uống, Lưu | dòng "Phở" hiện ở Gần đây, dòng phụ có "Ăn uống · tên ví · giờ" |
| P5-02 | Có giao dịch | chạm vào dòng | mở form sửa với đúng dữ liệu cũ |
| P5-03 | Form sửa | đổi số tiền, Lưu | dòng và số dư cập nhật |
| P5-04 | Form sửa | bấm Xoá một lần | chưa xoá, nút đổi thành "Chạm lần nữa để xoá" |
| P5-05 | Form sửa, đã bấm Xoá một lần | bấm Xoá lần hai | giao dịch biến mất, số dư hoàn lại |
| P5-06 | Có ≥ 2 ví | bấm +, chọn Chuyển, nhập `300k`, phí `1k`, chọn ví | ví nguồn giảm 301.000, ví đích tăng 300.000, một dòng chuyển tiền |
| P5-07 | Chỉ có 1 ví | chọn Chuyển | báo cần ít nhất hai ví |
| P5-08 | Form chuyển tiền | bấm nút đổi chiều | ví nguồn và đích hoán đổi |
| P5-09 | Đã có chuyển A→B | mở form Chuyển | chip "A → B" ở mục Hay dùng, bấm là chọn sẵn hai ví |
| P5-10 | Form nhập | chạm ô Thời gian, chọn ngày giờ | hiển thị đúng; giao dịch lưu theo ngày đó và nhóm đúng ngày |
| P5-11 | Có ví | tab Ví, chạm vào ví | mở chi tiết: số dư, lịch sử riêng của ví |
| P5-12 | Chi tiết ví | bấm Điều chỉnh, nhập số dư thực tế khác | thêm khoản bù, số dư đúng bằng số vừa nhập |
| P5-13 | Chi tiết ví | Điều chỉnh với số bằng số dư hiện tại | báo "đã khớp", không thêm giao dịch |
| P5-14 | Sửa ví, loại Thẻ tín dụng | nhập hạn mức, ngày chốt 25, đến hạn 10, ví thanh toán | chi tiết ví hiện hạn mức còn lại, ngày chốt, ngày đến hạn |
| P5-15 | Form thẻ | nhập ngày đến hạn 32 | báo dữ liệu chưa hợp lệ, không lưu |
| P5-16 | Có ≥ 2 ví | bấm Sắp xếp, nhấn mũi tên xuống ở ví đầu | thứ tự đổi và giữ sau khi mở lại app |
| P5-17 | Sửa ví | bấm Lưu trữ | ví biến khỏi danh sách; "Hiện ví đã lưu trữ (1)" hiện ra |
| P5-18 | Ví đã lưu trữ | bấm Bỏ lưu trữ | ví trở lại danh sách |
| P5-19 | Cài đặt | vào Danh mục, Thêm danh mục Chi "Cà phê" màu cam | danh mục có trong form nhập Chi |
| P5-20 | Danh mục mặc định | mở | không sửa tên được, có nút Ẩn danh mục |
| P5-21 | Có giao dịch "Cà phê sáng" | gõ `ca phe` vào ô tìm | tìm ra giao dịch |
| P5-22 | Màn phủ đang mở | bấm Back của hệ thống | quay lại tab, không thoát app |

## Chưa làm / hạn chế
- Ô tìm ở tab Giao dịch mới tìm theo chữ; chưa lọc theo ví, danh mục, khoảng ngày (Phase 6).
- Chưa có tag và gợi ý theo lịch sử (Phase 6).
- Danh mục chưa có biểu tượng (icon); chỉ có màu.
- Hộp chọn ngày giờ là hộp mặc định của hệ thống (chưa theo chủ đề tối).
- Chưa kiểm chứng các màn mới trên máy thật (mới build và chạy test).
