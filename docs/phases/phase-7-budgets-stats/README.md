# Phase 7: Ngân sách và Phân tích

## Mục tiêu
Đặt hạn mức chi theo kỳ riêng, xem tiến độ và cảnh báo; có tab Phân tích với biểu đồ danh mục, xu hướng theo tháng và khoản chi lớn.

## Đã làm
**Lõi Rust**
- `core/calendar`: lịch dương theo giờ Việt Nam (UTC+7) — ngày ⇄ số ngày, thứ trong tuần, cộng tháng (kẹp cuối tháng), nửa đêm giờ VN ⇄ UTC.
- `features/budgets` (migration 0007): ngân sách có hạn mức, ngày bắt đầu kỳ (1–31 hoặc mùng 1), quy tắc cuối tuần (giữ / lùi về thứ Sáu / dời sang thứ Hai), lọc theo danh mục và ví (rỗng = tất cả). Tiến độ: đã chi, còn lại, tỉ lệ, trạng thái Ok / Sắp hết (≥ 80%) / Vượt, số ngày còn lại, còn được chi mỗi ngày, dự báo cuối kỳ và cờ "sẽ vượt".
- `features/stats`: tổng theo danh mục, thu/chi theo tháng (lấp tháng trống), các khoản lớn nhất. Bỏ qua khoản điều chỉnh số dư và ví không tính vào tổng.

**Giao diện (Kotlin)**
- Tab **Phân tích** (`feature/stats/overview`): chọn tháng, thu / chi / chênh lệch, so với tháng trước, biểu đồ tròn theo danh mục, biểu đồ cột 6 tháng, 5 khoản chi lớn nhất, ngân sách.
- `feature/budgets/{list,form,progress}`: danh sách, thêm / sửa / xoá (xoá bấm hai lần), thẻ tiến độ dùng chung.
- Biểu đồ dùng chung: `ui/components/chart/{donut,bars,progress,palette}`.

## Chưa làm trong phase này (còn trong kế hoạch phase 7)
Báo cáo tháng, dòng chảy đồng lương (Sankey), tổng kết kỳ "Wrapped", cảnh báo ngân sách ngay sau khi lưu giao dịch.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P7-01 | Ngày 21/11/2026, ngân sách kỳ mùng 1 | tính kỳ | từ 1/11 đến trước 1/12 |
| P7-02 | Ngày 10/11, kỳ bắt đầu ngày 15 | tính kỳ | từ 15/10 đến trước 15/11 |
| P7-03 | Ngày bắt đầu 31, tháng 2 | tính kỳ | kẹp về cuối tháng 2 |
| P7-04 | Ngày bắt đầu 17 rơi thứ Bảy | quy tắc dời sang thứ Hai / lùi về thứ Sáu / giữ | 19/10, 16/10, 17/10 |
| P7-05 | Mọi quy tắc, mọi ngày bắt đầu, 800 ngày liên tiếp | tính kỳ từng ngày | kỳ liền nhau, không hở, không chồng |
| P7-06 | Hạn mức 1.000 | chi 500 / 800 / 1.000 / 1.001 | Ok / Sắp hết / Sắp hết / Vượt |
| P7-07 | Còn 10 ngày, còn 3.000 | tính mỗi ngày | 300; vượt thì 0 |
| P7-08 | Mới 2 ngày vào kỳ | dự báo | bằng số đã chi (chưa nhân) |
| P7-09 | Chi 2.000/3.000 sau 10 ngày của kỳ 30 ngày | dự báo | 6.000, "sẽ vượt" |
| P7-10 | Hạn mức 0 | chi 0 / chi 10 | Ok / Vượt, không chia cho 0 |
| P7-11 | Ngân sách lọc danh mục 1 | chi khác danh mục, kỳ trước, kỳ sau, điều chỉnh số dư | chỉ tính khoản đúng danh mục trong kỳ |
| P7-12 | Ngân sách lọc ví A | chi ở ví B | không tính |
| P7-13 | Ngân sách có danh mục không tồn tại | tạo | lỗi not_found, không lưu gì |
| P7-14 | Ngân sách gắn danh mục | xoá danh mục | liên kết tự mất, ngân sách còn |
| P7-15 | Chi nhiều danh mục, ví không tính vào tổng, điều chỉnh | thống kê theo danh mục | nhóm đúng, lớn nhất trước, bỏ ví/điều chỉnh |
| P7-16 | Thu chi rải 3 tháng | chuỗi theo tháng | tháng trống = 0, cũ nhất trước, qua năm đúng |
| P7-17 | Giao dịch 00:30 ngày 1/12 giờ VN | chuỗi theo tháng | tính vào tháng 12 |
| P7-18 | 4 khoản chi và 1 khoản thu | khoản chi lớn nhất, giới hạn 3 | 900, 500, 120 |
| P7-19 | (máy) Có giao dịch trong tháng | mở tab Phân tích | thấy biểu đồ tròn, cột, khoản lớn |
| P7-20 | (máy) Tab Phân tích | bấm mũi tên tháng trước | số liệu đổi theo tháng; tháng này không có nút "tháng sau" |
| P7-21 | (máy) Phân tích → Quản lý | thêm ngân sách "Ăn uống" 3tr | thanh tiến độ hiện đúng số đã chi |
