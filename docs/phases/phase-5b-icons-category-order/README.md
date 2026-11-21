# Phase 5b: Biểu tượng cho ví và danh mục, sắp xếp danh mục

## Mục tiêu
Bù phần còn thiếu so với app cũ: mỗi ví và danh mục có biểu tượng riêng, chọn được bằng bảng có tìm kiếm không dấu; danh mục sắp xếp được; danh mục mặc định có màu riêng.

## Đã làm
**Lõi Rust** (migration 0008)
- Cột `icon` cho ví và danh mục: khoá chữ thường (`a-z 0-9 - _ :`, tối đa 40 ký tự), kiểm tra bằng `check_icon`. `NULL` = biểu tượng mặc định.
- `Account.icon`, `AccountInput.icon`, `Category.icon`, `CategoryInput.icon`.
- Danh mục mặc định: không đổi tên (gửi tên rỗng) nhưng đổi được màu và biểu tượng.
- `reorder_categories(kind, ids)`: sắp xếp trong từng chiều thu/chi, lỗi thì hoàn tác.

**Giao diện (Kotlin)**
- `ui/components/iconcatalog`: 80+ biểu tượng chia 9 nhóm, mỗi biểu tượng có từ khoá tiếng Việt không dấu và tiếng Anh; biểu tượng mặc định theo loại ví và theo khoá danh mục; khoá lạ rơi về biểu tượng mặc định.
- `ui/components/iconpicker`: chọn biểu tượng (thu gọn, mở ra có ô tìm kiếm + lưới theo nhóm); `ui/components/iconbadge`: vòng tròn biểu tượng.
- Hiện biểu tượng ở: danh sách ví, chi tiết ví, danh sách danh mục, dòng giao dịch (thay chữ cái đầu).
- Danh mục: nút Sắp xếp (lên/xuống); màu mặc định riêng cho từng danh mục có sẵn.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P5b-01 | Khoá biểu tượng `restaurant-outline` | lưu cho ví / danh mục | lưu và đọc lại đúng |
| P5b-02 | Khoá có chữ hoa, dấu, khoảng trắng hoặc quá 40 ký tự | lưu | `InvalidInput` |
| P5b-03 | Danh mục mặc định "food" | đổi màu và biểu tượng (tên rỗng) | đổi được, vẫn không có tên tự đặt |
| P5b-04 | Danh mục mặc định | đổi tên | `InvalidInput` |
| P5b-05 | Hai danh mục chi A, B | sắp xếp [B, A] | B trước A; danh mục thu không đổi |
| P5b-06 | Danh sách có id thuộc chiều khác | sắp xếp | `not_found`, thứ tự cũ giữ nguyên |
| P5b-07 | Bảng biểu tượng | kiểm tra | khoá duy nhất, hợp lệ với Rust, mọi mặc định đều có |
| P5b-08 | Tìm "Cà Phê", "xang", "nhà" | tìm | ra đúng biểu tượng, không phân biệt dấu/hoa thường |
| P5b-09 | Khoá lạ hoặc rỗng | hiển thị | dùng biểu tượng mặc định |
| P5b-10 | (máy) Sửa ví → Đổi biểu tượng → chọn "gas" → Lưu | xem tab Ví | ví hiện biểu tượng trạm xăng, giữ sau khi mở lại |
| P5b-11 | (máy) Cài đặt → Danh mục | xem | mỗi danh mục có biểu tượng và màu riêng |
| P5b-12 | (máy) Danh mục → Sắp xếp → bấm mũi tên | xem | thứ tự đổi và giữ sau khi mở lại |
