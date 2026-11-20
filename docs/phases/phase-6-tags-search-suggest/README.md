# Phase 6: Nhãn, lọc nâng cao, gợi ý, nhập nhanh

## Mục tiêu
Gom giao dịch theo nhãn, lọc theo nhãn / khoảng số tiền, gợi ý tiêu đề từ lịch sử và nhập nhanh bằng một câu.

## Đã làm
**Lõi Rust**
- `features/tags`: nhãn nhiều-nhiều (migration 0006). Tên chống trùng không phân biệt dấu/hoa thường (`name_key`); xoá nhãn chỉ gỡ liên kết, giao dịch giữ nguyên; `set_transaction_tags` thay toàn bộ tập nhãn của một giao dịch.
- `features/quickadd`: `parse_quick_entry("phở 50k")` → số tiền, tiêu đề, thu/chi (dấu `+`, hoặc từ khoá lương/thưởng/nhận/hoàn/bán → thu).
- `features/suggestions`: `suggest_titles(prefix, kind, limit)` — theo tiền tố không dấu, xếp theo số lần dùng, mang theo số tiền / ví / danh mục của lần gần nhất (tối đa 8).
- `TransactionFilter` thêm `tag_id`, `min_amount`, `max_amount`.

**Giao diện (Kotlin)**
- `feature/tags/{list,form}`: màn quản lý nhãn (Cài đặt → Nhãn), thêm / sửa / xoá (xoá bấm hai lần).
- `feature/entry/quickadd`: ô "Nhập nhanh" ở form tạo mới; bấm Xong để điền sẵn.
- `feature/entry/suggest`: chip gợi ý dưới ô tiêu đề (chờ 200 ms sau khi gõ), chạm để điền tiêu đề, số tiền, ví, danh mục.
- `feature/entry/tagpicker`: chọn nhiều nhãn trong form giao dịch.
- Danh sách giao dịch: lọc theo nhãn và khoảng số tiền (chuyển tiền được ẩn khi đang lọc nâng cao).

## Kịch bản kiểm thử (tự động ở Rust, thủ công trên máy)
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P6-01 | Nhãn "Du lịch" | Tạo nhãn "DU LICH" | Báo trùng (không phân biệt dấu/hoa) |
| P6-02 | Giao dịch gắn nhãn A | Xoá nhãn A | Giao dịch còn nguyên, hết nhãn |
| P6-03 | Giao dịch có nhãn A, B | Đặt nhãn [B] | Chỉ còn B; số dùng của A về 0 |
| P6-04 | Nhãn không tồn tại | Gắn vào giao dịch | Lỗi not_found, tập nhãn cũ giữ nguyên |
| P6-05 | Hai giao dịch 10k và 90k, 90k có nhãn | Lọc theo nhãn / 5k–10k | Đúng một dòng mỗi lần |
| P6-06 | "phở bò 50k" | Phân tích | 50.000 đ, tiêu đề "phở bò", chi |
| P6-07 | "+tiền ship 200k" hoặc "Lương tháng 11 15tr" | Phân tích | Thu |
| P6-08 | "xăng 1.500.000", "laptop 1,5tr", "2tr5 quà" | Phân tích | Đúng số tiền |
| P6-09 | Câu không có số / số 0 | Phân tích | Không có số tiền, giữ chữ làm tiêu đề |
| P6-10 | "Phở bò" dùng 2 lần, "Phở gà" 1 lần | Gợi ý "pho" | Phở bò trước, số tiền lần gần nhất |
| P6-11 | Tiêu đề "50% off" | Gợi ý "%" / "50%" | `%` coi là ký tự thường, không phải ký tự đại diện |
| P6-12 | 12 tiêu đề | Gợi ý limit 100 | Tối đa 8 |
| P6-13 | (máy) Form tạo mới | Gõ "phở 50k" ở Nhập nhanh → Xong | Số tiền 50000, tiêu đề "phở", loại Chi |
| P6-14 | (máy) Có nhãn | Chọn nhãn khi lưu rồi lọc ở Giao dịch | Chỉ thấy giao dịch có nhãn đó |
