# Phase 8: Lịch định kỳ, dòng tiền, hôm nay còn được chi, nhắc hạn

## Mục tiêu
Quản lý các khoản thu/chi lặp lại (lương, tiền nhà, điện nước...), biết trước dòng tiền, biết hôm nay còn được chi bao nhiêu, và được nhắc khi đến hạn.

## Đã làm
**Lõi Rust** (migration 0009)
- `core/calendar`: thêm đọc/ghi ngày `YYYY-MM-DD`. `core/weekend`: quy tắc cuối tuần dùng chung cho ngân sách và lịch.
- `features/recurrence`: sinh các kỳ đến hạn từ quy tắc — một lần, hằng ngày, hằng tuần (chọn thứ), hằng tháng (ngày cố định hoặc cuối tháng, kẹp tháng ngắn), hằng năm (29/2); lặp "mỗi N"; kết thúc theo ngày hoặc số lần; quy tắc cuối tuần.
- `features/schedules`: lịch thu/chi (có "số tiền ước tính", "tự ghi"), các kỳ sắp tới, **thanh toán** (ghi giao dịch), **bỏ qua**, **dời ngày**, **hoàn tác** (xoá luôn giao dịch đã ghi), tự ghi các kỳ đến hạn (không quá 62 ngày trước), nhắc hạn.
- `features/forecast`: dòng tiền theo ngày (cảnh báo ngày đầu tiên âm tiền) và **số còn được chi hôm nay** (số dư trừ chi định kỳ sắp tới, chia đều đến ngày nhận thu nhập kế tiếp).
- `features/detection`: phát hiện khoản lặp hằng tháng trong lịch sử để gợi ý tạo lịch.

**Giao diện (Kotlin)**
- Màn **Kế hoạch** (`feature/plan/overview`; vào từ thẻ ở Hôm nay hoặc Cài đặt): dòng tiền 30 ngày, quá hạn, sắp tới, gợi ý từ lịch sử, danh sách lịch.
- `plan/schedule`: form tạo/sửa/xoá lịch. `plan/item`: bảng thao tác với một kỳ.
- Thẻ **Hôm nay còn được chi** ở tab Hôm nay (`today/safe`).
- Nhắc hạn (`feature/reminders`): việc nền WorkManager mỗi 3 giờ + thông báo, mỗi nhắc chỉ báo một lần mỗi ngày sau giờ nhắc đã đặt; xin quyền thông báo đúng một lần khi vào màn Kế hoạch. Mở app thì tự ghi các kỳ "tự ghi" đã đến hạn.

## Bổ sung cùng đợt
- Ô nhập tiền tự chèn dấu ngăn cách hàng nghìn khi gõ số thuần (`1500000` hiện `1.500.000`); gõ `50k`, `1,5tr` thì giữ nguyên. Văn bản thật vẫn là chuỗi gốc nên cách lưu không đổi.
- Chọn tiền tệ ở Cài đặt (₫, đ, VND, $, €, ¥, ₩): chỉ đổi ký hiệu và định dạng, số tiền vẫn là số nguyên, không quy đổi tỉ giá.
- Sửa lỗi crash khi khởi động do R8 xoá hàm dựng Room của WorkManager (thêm luật giữ trong `proguard-rules.pro`).

## Chưa làm
Lịch chuyển tiền giữa hai ví, trả góp, hoá đơn ví trả sau (phase 9); báo cáo buổi sáng và giờ yên lặng.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P8-01 | Lặp hằng ngày mỗi 3 ngày từ 1/11 | sinh kỳ 1–10/11 | 1, 4, 7, 10 |
| P8-02 | Hằng tuần Thứ Hai và Thứ Sáu | sinh kỳ trong 2 tuần | đúng các thứ, kỳ trước ngày bắt đầu bị bỏ |
| P8-03 | Hằng tuần, mỗi 2 tuần | sinh kỳ | cách nhau 14 ngày |
| P8-04 | Hằng tháng bắt đầu 31/1 | sinh kỳ | 31/1, 28/2, 31/3, 30/4... |
| P8-05 | Hằng tháng, ngày cuối tháng hoặc ngày 20 | sinh kỳ | đúng ngày, tháng ngắn kẹp cuối tháng |
| P8-06 | Hằng năm bắt đầu 29/2/2024 | sinh kỳ 5 năm | 28/2 ở năm thường, 29/2 ở năm nhuận |
| P8-07 | Kết thúc sau 3 lần / đến một ngày | sinh kỳ | dừng đúng; số lần đếm từ kỳ đầu, không phải từ cửa sổ |
| P8-08 | Ngày 17 rơi thứ Bảy, quy tắc dời/lùi/giữ | sinh kỳ | 19, 16, 17 |
| P8-09 | Lịch hợp lệ | lưu với số tiền âm, ngày sai, ngày tháng 32, thứ 0, nhắc quá 30 ngày | `InvalidInput` |
| P8-10 | Kết thúc "đến ngày" không có ngày / "số lần" bằng 0 | lưu | `InvalidInput` |
| P8-11 | Lịch ước tính + tự ghi | lưu | `InvalidInput` |
| P8-12 | Ví không tồn tại / danh mục sai chiều | lưu | `not_found` / `InvalidInput` |
| P8-13 | Lịch tiền nhà mỗi tháng | thanh toán kỳ 5/11 | ghi một giao dịch chi, kỳ thành "đã trả", thanh toán lần hai báo lỗi |
| P8-14 | Lịch ước tính | thanh toán không nhập số / nhập 912.000 | lỗi / giao dịch 912.000 |
| P8-15 | Ngày không phải kỳ của lịch | thanh toán | `InvalidInput`, không ghi gì |
| P8-16 | Một kỳ | bỏ qua rồi hoàn tác | biến mất rồi hiện lại |
| P8-17 | Kỳ đã trả | hoàn tác | giao dịch đã ghi bị xoá, số dư về cũ |
| P8-18 | Kỳ 5/11 | dời sang 3/12 | không còn ở tháng 11, hiện ở tháng 12 (ngày gốc cũ, ngày hiệu lực mới), thanh toán vẫn được |
| P8-19 | Kỳ đã trả | bỏ qua hoặc dời | lỗi |
| P8-20 | Lịch lương tự ghi hằng tháng từ 25/9, hôm nay 26/11 | tự ghi | 3 giao dịch thu, chạy lại không ghi trùng; lịch ước tính không bị tự ghi |
| P8-21 | Lịch rất cũ bật tự ghi | tự ghi | chỉ các kỳ trong 62 ngày gần nhất |
| P8-22 | Nhắc trước 2 ngày, kỳ 5/11 | xét ngày 2/11, 3/11, 8/11 | không nhắc, nhắc (còn 2 ngày), nhắc (quá hạn 3 ngày) |
| P8-23 | Kỳ đã trả hoặc lịch tự ghi | xét nhắc hạn | không nhắc |
| P8-24 | Số dư 1.000, chi 700 ngày 12 và 14, thu 5.000 ngày 20 | dự báo | âm từ ngày 14, thấp nhất -400 |
| P8-25 | Kỳ quá hạn chưa trả | dự báo | dồn vào hôm nay; bỏ qua thì không tính |
| P8-26 | Số dư 3tr, lương ngày 25, nhà 1tr ngày 15, điện 500k ngày 28 | hôm nay (10/11) còn được chi | giữ 1tr (không giữ điện, sau lương), 15 ngày, 133.333 đ/ngày |
| P8-27 | Không có thu nhập định kỳ | hôm nay còn được chi | tính đến đầu tháng sau; trừ khoản đã chi hôm nay |
| P8-28 | Nghĩa vụ vượt số dư | hôm nay còn được chi | mức chi mỗi ngày = 0 |
| P8-29 | "Netflix" 4 tháng liền ~260k | phát hiện lặp | gợi ý 1 khoản, ngày 7, 4 lần |
| P8-30 | Chỉ 2 lần / cách nhau 2 tuần / số tiền lệch xa | phát hiện lặp | không gợi ý |
| P8-31 | Đã có lịch cùng tiêu đề (khác dấu/hoa) | phát hiện lặp | không gợi ý lại |
| P8-32 | Giờ nhắc 09:00 | 08:59 / 09:00 / sau đó | chưa báo / báo / báo; giờ sai định dạng vẫn báo |
| P8-33 | (máy) Kế hoạch → Thêm lịch "Tiền nhà" 5tr hằng tháng | lưu | lịch hiện trong danh sách, kỳ tới hiện ở "Sắp tới" |
| P8-34 | (máy) Chạm một kỳ sắp tới | bấm "Đã trả" | tạo giao dịch chi, kỳ biến mất khỏi "Sắp tới", số dư giảm |
| P8-35 | (máy) Tab Hôm nay | xem thẻ "Hôm nay còn được chi" | hiện số còn lại; chạm mở màn Kế hoạch |
| P8-36 | (máy) Vào Kế hoạch lần đầu | — | hỏi quyền thông báo một lần; từ chối thì không hỏi lại |
| P8-37 | (máy) Lịch nhắc trước 1 ngày, giờ nhắc đã qua | chờ việc nền chạy | có thông báo, chạm mở app |
| P8-38 | (máy) Form nhập, ô số tiền | gõ `1500000` | hiện `1.500.000`; gõ `50k` hiện nguyên `50k` |
| P8-39 | (máy) Cài đặt → Tiền tệ | chọn `$` rồi `₫` | mọi số tiền đổi ký hiệu và quay lại đúng |
| P8-40 | (máy) Cài app bản release | mở app | không crash khi khởi động (WorkManager) |

## Bổ sung: thông báo nâng cao
- **Báo cáo buổi sáng** (mặc định tắt): đến giờ hẹn, báo số còn được chi hôm nay và các khoản cần chi đến kỳ lương; mỗi ngày một lần.
- **Giờ yên lặng** (mặc định tắt): không báo trong khoảng đã chọn, kể cả qua nửa đêm; thông báo đến ngay khi hết giờ yên lặng.
- **Nút hành động** trên thông báo nhắc hạn: "Đã trả / Đã nhận" (không có với khoản ước tính) và "Hoãn 1 ngày".
- Việc nền kiểm tra mỗi giờ (trước đây ba giờ) để bắt đúng giờ hẹn.

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P8-N01 | Giờ yên lặng 22:00–07:00 | 23:00, 06:59, 07:00, 12:00 | yên lặng, yên lặng, không, không |
| P8-N02 | Giờ yên lặng bắt đầu = kết thúc hoặc sai định dạng | bất kỳ lúc nào | không yên lặng |
| P8-N03 | Báo cáo sáng 08:00 | 07:59 / 08:00; đã gửi hôm nay | không / có; không gửi lại |
| P8-N04 | Báo cáo sáng tắt hoặc nhắc nhở tắt | quá giờ hẹn | không gửi |
| P8-N05 | (máy) Có khoản đến hạn, bấm "Hoãn 1 ngày" trên thông báo | bấm | kỳ dời sang ngày mai, thông báo tắt |
| P8-N06 | (máy) Bấm "Đã trả" | bấm | ghi giao dịch theo số của lịch, kỳ thành đã trả |
