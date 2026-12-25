# Phase 15: Một ngày lương duy nhất cho mọi nơi

Bắt nguồn từ chuyện thật trên máy: Hôm nay báo "còn 26 ngày" (đến 18/01) còn Kỳ lương báo "còn 25 ngày" (đến 16/01).
Hai nơi dùng hai mốc khác nhau: kỳ lương chia theo ngày 17 suy ra từ lịch sử nhận tiền, còn "hôm nay còn được chi" lấy
khoản thu định kỳ kế tiếp bất kể lớn nhỏ (một khoản thu 50k cũng bị coi là ngày lương).

## Đã làm

| Thay đổi | Lõi Rust | Giao diện |
|---|---|---|
| Ngày lương ưu tiên: người dùng đặt → lịch lương (lịch thu hằng tháng ≥ 1 triệu, lớn nhất) → lịch sử thu → ngày 1 | `paycycle::repo::pay_day`, `salary_schedule_day` | chú thích "tự suy ra" ở cài đặt kỳ lương |
| Ngày lương kế tiếp dùng chung: `next_payday` (khoản lương trong lịch, không có thì đầu kỳ sau) | `paycycle::repo::next_payday`, `forecast::repo::safe_to_spend` | Hôm nay và Kỳ lương đếm đến cùng một ngày |
| Báo số ngày đến lương và bao lâu nữa kỳ sau bắt đầu | `CycleOverview.days_until_start` | đầu thẻ tổng kết Kỳ lương; dòng phụ thẻ Kỳ lương ở Hôm nay |
| Kỳ sau cho biết còn bao nhiêu để tiêu | không đổi | "Thu X · còn tự do Y" ở từng kỳ sắp tới |
| Khoản bắt buộc: việc còn phải làm lên trước, khoản đã trả gập ở cuối | không đổi | `PayCycleScreen` |

## Quy ước

- Khoản thu nhỏ hơn `MIN_SALARY` (1 triệu) không bao giờ được coi là ngày lương.
- `days_left` của kỳ đang chạy luôn bằng `SafeToSpend.days` khi lịch lương đúng ngày bắt đầu kỳ sau.
- Người dùng đặt ngày lương thì thắng mọi suy đoán.

## Giới hạn

- Chưa áp quy tắc dời ngày cuối tuần cho ngày nhận lương.
- Nếu có nhiều lịch lương hằng tháng thì chọn lịch có số tiền lớn nhất.
- Chưa kiểm tra giao diện trên máy sau thay đổi này (máy mất kết nối lúc làm).
