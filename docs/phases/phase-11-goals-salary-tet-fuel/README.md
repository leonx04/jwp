# Phase 11: Mục tiêu tiết kiệm, lương và tăng lương, quỹ Tết, đổ xăng

> Trạng thái: **lõi Rust đã test (340 test)**; giao diện Kotlin **mới viết, chưa build và chưa chạy trên máy**.

## Đã làm
**Lõi Rust** (migration 0011, 0012)
- `features/goals`: mục tiêu tiết kiệm. Gắn ví thì tiến độ theo số dư ví (không âm); không gắn thì góp / rút tay. Tính còn thiếu, % đạt, số ngày và tháng còn lại, **cần góp mỗi tháng** (làm tròn lên), quá hạn.
- `features/salary`: lương gộp ⇄ thực nhận (bảo hiểm 10,5% có trần, giảm trừ gia cảnh, thuế luỹ tiến 5 bậc theo quy định 2026 — chỉ ước tính) và **mô phỏng tăng lương** (thu / chi / dư từng tháng, tăng hằng năm, lạm phát, quỹ đạt sớm hơn bao lâu).
- `core/lunar`: **âm lịch Việt Nam** (múi giờ UTC+7), tháng nhuận, tên năm can chi. `features/tet`: ngày Tết sắp tới, Tết trước chi thêm bao nhiêu so với ngày thường, kế hoạch dành tiền (hạn 7 ngày trước Tết, có/không tính thưởng).
- `features/fuel`: nhật ký đổ xăng gắn với khoản chi — giá mỗi lít, số lít (tự tính từ tiền ÷ giá), số km công tơ mét; giá lần trước; thống kê (số lần, giá trung bình, tiền và lít mỗi 100 km).
- Sao lưu JSON nay gồm cả mục tiêu và nhật ký đổ xăng.

**Giao diện (Kotlin, chưa build)**
- Cài đặt → Công cụ: Mục tiêu tiết kiệm (`feature/goals`), Lương và tăng lương (`feature/salary`), Quỹ Tết (`feature/tet`).
- Form nhập chi: khi tiêu đề là đổ xăng thì hiện ô giá xăng, số km, giá lần trước (tăng / giảm bao nhiêu) và số lít ước tính (`feature/entry/fuel`).

## Chưa làm
Thống kê đổ xăng chưa có màn hình (lõi đã có), hiệu ứng ăn mừng khi đạt mục tiêu, mô phỏng lương với tăng hằng năm / lạm phát trên giao diện (lõi đã hỗ trợ).

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P11-01 | Mục tiêu 30tr, đã có 10tr, còn 100 ngày | xem tiến độ | thiếu 20tr, 33%, còn 4 tháng, cần góp 5tr/tháng |
| P11-02 | Thiếu 10 đồng, còn 3 tháng | xem tiến độ | cần góp 4 đồng/tháng (làm tròn lên) |
| P11-03 | Mục tiêu đã đủ / quá hạn / hạn hôm nay / không hạn | xem tiến độ | xong không còn kế hoạch; quá hạn bị đánh dấu; hôm nay còn 1 tháng; không hạn thì không kế hoạch |
| P11-04 | Mục tiêu gắn ví 5tr, mục tiêu 10tr | xem tiến độ | 50%; ví âm thì coi là 0 |
| P11-05 | Mục tiêu góp tay | góp 300, rút 100, rút quá số đang có, góp 0 | 200; hai lần sau lỗi `InvalidInput` |
| P11-06 | Mục tiêu gắn ví | góp tay | lỗi; xoá ví thì mục tiêu thành góp tay |
| P11-07 | Lương gộp 15tr | đổi sang thực nhận | bảo hiểm 1.575.000, không thuế, thực nhận 13.425.000 |
| P11-08 | Thu nhập tính thuế 10tr / 20tr / 30tr / 50tr / 110tr | tính thuế | luỹ tiến từng bậc đúng |
| P11-09 | Lương 50tr, có / không người phụ thuộc | tính thuế | có người phụ thuộc thì thuế thấp hơn; gộp = thực nhận + bảo hiểm + thuế |
| P11-10 | Lương rất cao | tính bảo hiểm | chạm trần 20 lần lương cơ sở |
| P11-11 | Thực nhận 10tr / 30tr / 80tr | đổi sang lương gộp | đổi ngược khớp với chiều xuôi; thấp hơn 1 đồng thì không đủ |
| P11-12 | Tăng lương 15tr → 18tr từ 12/2026, chi 10tr, 30% tăng thêm tiêu thêm | mô phỏng 12 tháng | dư thêm 2,1tr/tháng, tổng 21tr, tỉ lệ tiết kiệm 33% → 39% |
| P11-13 | Tăng thêm 10%/năm, lạm phát 10%/năm | mô phỏng 24 tháng | tăng đúng sau đủ một năm; chi phí tăng ở cả hai kịch bản |
| P11-14 | Quỹ còn thiếu 60tr | mô phỏng | đạt sớm hơn một số tháng; không còn dư thì "không bao giờ" |
| P11-15 | Tham số sai (ngày, tháng 0 hoặc > 120, số âm, NaN) | mô phỏng | `InvalidInput` |
| P11-16 | Ngày dương lịch đã biết | đổi sang âm lịch | khớp lịch Việt Nam: Tết 2024–2027, Trung thu, Giỗ Tổ |
| P11-17 | Tháng nhuận 2020, 2023, 2025 | đổi sang âm lịch | đánh dấu nhuận đúng |
| P11-18 | Tết 1985 và 2007 | đổi sang âm lịch | theo giờ Việt Nam (UTC+7), khác lịch Trung Quốc |
| P11-19 | 800 ngày liên tiếp | đổi sang âm lịch | luôn là ngày kế tiếp hoặc mùng 1 tháng mới |
| P11-20 | Hôm nay các ngày trước và sau Tết | tìm Tết sắp tới | giữ Tết hiện tại đến 7 ngày sau, rồi chuyển sang Tết năm sau |
| P11-21 | 60 ngày thường chi 100k/ngày, kỳ Tết chi 7tr | ước tính Tết trước | chi thêm 4,1tr; ít lịch sử thì không ước tính; không bao giờ âm |
| P11-22 | Hôm nay 21/11, chi dự kiến 20tr, đã có 5tr | kế hoạch Tết | hạn 30/1, còn 3 tháng, cần 5tr/tháng |
| P11-23 | Thưởng dự kiến 12tr | kế hoạch Tết có / không tính thưởng | mục tiêu giảm còn 8tr / giữ 20tr; thưởng đủ thì "đã đủ" |
| P11-24 | Giá 21.350 đ/lít, tiền 60.000 | ghi đổ xăng | tự tính 2,81 lít; ghi đè được; thay và xoá được |
| P11-25 | Khoản thu / khoản chi không tồn tại / giá 0 | ghi đổ xăng | `InvalidInput` / `not_found` / `InvalidInput` |
| P11-26 | Hai lần đổ giá khác nhau | lấy giá lần trước (bỏ qua khoản đang sửa) | trả đúng giá và thời điểm lần trước |
| P11-27 | Xoá giao dịch đổ xăng | — | nhật ký xoá theo |
| P11-28 | Ba lần đổ có số km 1.000 → 1.400 | thống kê | quãng đường 400 km, 50.000 đ và 2 lít mỗi 100 km (không tính xăng của lần đổ cuối) |
| P11-29 | Tiêu đề "Đổ xăng", "xăng xe", "Nhiên liệu" | nhận diện | đúng; "Phở bò", "xangxe" không nhận nhầm |
| P11-30 | (máy) Cài đặt → Mục tiêu → thêm "Laptop" 30tr hạn 3 tháng | lưu | hiện thanh tiến độ và số cần góp mỗi tháng |
| P11-31 | (máy) Mở mục tiêu góp tay | góp 5tr | tiến độ tăng, thanh cập nhật |
| P11-32 | (máy) Cài đặt → Lương | nhập 30tr gộp → Tính | thấy thực nhận, bảo hiểm, thuế |
| P11-33 | (máy) Cài đặt → Quỹ Tết | nhập chi dự kiến → Tính | thấy ngày Tết, số cần để dành mỗi tháng |
| P11-34 | (máy) Form chi, tiêu đề "Đổ xăng" | nhập giá 21.350 | hiện giá lần trước, tăng/giảm, số lít ước tính; lưu rồi mở lại vẫn giữ giá |

## Bổ sung: thống kê đổ xăng, ăn mừng
- Cài đặt → Công cụ → Thống kê đổ xăng: số lần, tổng tiền và lít, giá trung bình, quãng đường, tiền và lít mỗi 100 km theo kỳ.
- Mục tiêu tiết kiệm: khi một mục tiêu vừa đạt (lần tải này đạt mà lần trước chưa), hiện lời chúc và mưa giấy màu; lần đầu mở màn hình không ăn mừng các mục tiêu đã đạt từ trước.

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P11-F01 | Chưa đổ xăng nào trong kỳ | mở thống kê | báo trống |
| P11-F02 | Hai kỳ chọn khác nhau | đổi kỳ | số liệu đổi theo |
| P11-G01 | Mục tiêu đã đạt từ trước | mở màn hình lần đầu | không ăn mừng |
| P11-G02 | Góp tiền làm mục tiêu đạt | quay lại | có lời chúc và mưa giấy |
