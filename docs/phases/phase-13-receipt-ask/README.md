# Phase 13: Quét biên lai (OCR) và hỏi đáp tiếng Việt

> Trạng thái: lõi Rust có test (430 test); giao diện Kotlin build được, **chưa chạy thử trên máy**. Phần "tự đọc thông báo ngân hàng" đã bỏ theo yêu cầu.

## Đã làm
**Quét biên lai** (`features/receipt`, `feature/receipt`)
- Chụp ảnh hoặc chọn ảnh có sẵn; ML Kit (mô hình Latin đóng gói sẵn) đọc chữ **trên máy**, không gửi đi đâu, không lưu ảnh.
- Giao diện ghép các dòng cùng hàng ngang theo toạ độ (`mergeRows`) vì biên lai hai cột bị tách thành hai khối.
- Lõi Rust đọc chữ đã bỏ dấu và sửa lỗi OCR (`o`↔`0`, `l`↔`1`): số tiền (chấm điểm theo nhãn "Số tiền", đơn vị, dấu +/−, vị trí; bỏ số dư, số bằng chữ, phí, mã giao dịch, số tài khoản), chiều thu / chi, người nhận / người chuyển, nội dung, ngày giờ (nhiều định dạng, loại ngày tương lai), mã giao dịch, phí (kể cả "miễn phí"), ví nguồn, cờ ví trả sau và nạp / rút tiền. Hỗ trợ bố cục nhãn và giá trị ở hai hàng.
- Kết quả điền sẵn vào form nhập để người dùng soát lại. Mã giao dịch được ghi vào ghi chú (`#MÃ`); quét lại biên lai đó sẽ hỏi trước khi nhập (chống nhập trùng).

**Hỏi đáp tiếng Việt** (`features/ask`, `feature/ask`)
- Hiểu bằng luật (không cần mạng hay mô hình AI): kỳ (hôm nay, hôm qua, tuần này / trước, tháng này / trước, tháng N [năm Y], 7 / 30 ngày qua, năm nay / ngoái, từ trước đến nay), loại (chi, thu, chi lớn nhất, số dư, còn được chi, ai nợ tôi, tôi nợ ai), danh mục (cả tên gọi quen thuộc của danh mục mặc định), ví, từ khoá tiêu đề.
- Trả lời có cấu trúc, giao diện ghép câu theo ngôn ngữ đang dùng. Câu hỏi luôn bằng tiếng Việt.
- Lối vào: chip ở tab Phân tích và Cài đặt → Công cụ → Hỏi đáp.

## Chưa làm / hạn chế
Biên lai chỉ đọc một giao dịch mỗi ảnh; chưa tự gán danh mục từ biên lai; hỏi đáp không hiểu câu phức (so sánh hai kỳ, nhiều điều kiện chồng nhau).

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P13-R01 | Biên lai chuyển khoản có số tiền, người nhận, nội dung, mã GD, thời gian, phí miễn phí, số dư | đọc | đúng từng trường; số dư không bị nhầm là số tiền |
| P13-R02 | Có số dư 9.999.999 và số tiền 200.000, số tiền bằng chữ | đọc | số tiền là 200.000 |
| P13-R03 | Phí giao dịch 3.300 | đọc | phí 3.300, số tiền chính vẫn đúng |
| P13-R04 | Dấu "+" và "Người chuyển" | đọc | khoản thu; đối tác là người chuyển |
| P13-R05 | `l50.ooo`, `21/11/2O26` | đọc | 150.000; ngày 21/11/2026 |
| P13-R06 | Nhãn và giá trị ở hai hàng | đọc | ghép đúng |
| P13-R07 | Số tài khoản, mã giao dịch dài | đọc | không bị coi là tiền |
| P13-R08 | Ngày `05-11-2026 09:30`, `2026-11-05`, `05/11/26`; ngày 31/02 hoặc ở tương lai | đọc | đúng ngày giờ; ngày sai hoặc chưa tới thì bỏ |
| P13-R09 | "SPayLater", "Nạp tiền vào ví" | đọc | cờ trả sau, cờ nạp tiền |
| P13-R10 | Nguồn tiền "Techcombank" / "Ví MoMo" | khớp ví | khớp ví có tên đó; tên dài nhất thắng; tên dưới 3 ký tự không khớp |
| P13-R11 | Hoá đơn siêu thị "Tổng cộng 88.500, tiền khách đưa 100.000" | đọc | 88.500 |
| P13-R12 | Chữ rỗng hoặc không có số tiền; số quá lớn | đọc | không có số tiền, độ tin cậy 0 |
| P13-R13 | Các dòng OCR lệch nhẹ theo chiều dọc | ghép hàng | cùng hàng nối bằng 3 dấu cách, từ trên xuống, trái sang phải |
| P13-R14 | (máy) Quét biên lai → chọn ảnh chụp màn hình chuyển khoản | quét | mở form với số tiền, tiêu đề, ngày, ví đã điền |
| P13-R15 | (máy) Quét lại biên lai đã nhập | quét | hỏi "Vẫn nhập?" |
| P13-A01 | "Tháng này tôi chi bao nhiêu?" | hỏi | chi, tháng này |
| P13-A02 | "Tháng này ăn uống hết bao nhiêu?" | hỏi | chi, danh mục Ăn uống (dài nhất thắng so với "ăn") |
| P13-A03 | "Tháng 12 chi bao nhiêu" khi hôm nay là 21/11 | hỏi | tháng 12 năm trước |
| P13-A04 | "Hôm nay còn được chi bao nhiêu" | hỏi | số còn được chi |
| P13-A05 | "Ai nợ tôi" / "Tôi nợ ai" | hỏi | đúng chiều nợ |
| P13-A06 | "Số dư momo" / "Tổng số dư" | hỏi | số dư ví / tổng |
| P13-A07 | "Tháng này đổ xăng hết bao nhiêu" | hỏi | từ khoá "do xang" |
| P13-A08 | "Xin chào", chuỗi rỗng | hỏi | không hiểu |
| P13-A09 | Ví không tính vào tổng, khoản điều chỉnh | hỏi tổng chi | không tính; hỏi đúng ví đó thì tính |
| P13-A10 | (máy) Phân tích → Hỏi đáp → gõ câu hỏi | hỏi | hiện câu trả lời bằng chữ, giữ lịch sử 6 câu gần nhất |

## Bổ sung: dán ảnh và gợi ý ảnh vừa chụp

Ba cách đưa ảnh biên lai vào mà không phải chọn lại trong thư viện:

1. **Thẻ gợi ý** (như ứng dụng nhắn tin): vừa chụp màn hình rồi mở app thì thẻ hiện trên nút + và trong màn Quét biên lai, chạm một lần là quét. Cần quyền đọc **tất cả** ảnh, bật bằng nút trong màn Quét biên lai. Mã nguồn ở `feature/receipt/recent/`.
2. **Dán từ bàn phím**: bàn phím (đã thử với Gboard) giữ ảnh chụp riêng và chỉ chèn được vào ô nhận ảnh (`feature/receipt/paste/`).
3. **Dán từ bộ nhớ tạm** của hệ thống (`feature/receipt/clipboard/`).

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P13-S01 | Có hai ảnh chụp màn hình trong 10 phút | mở app | gợi ý ảnh mới nhất |
| P13-S02 | Ảnh camera thường, hoặc ảnh chụp cũ hơn 10 phút | mở app | không gợi ý |
| P13-S03 | Đã dùng hoặc bỏ qua ảnh đang gợi ý | mở lại app | không gợi ý lại, không lùi về ảnh cũ hơn |
| P13-S04 | Ảnh chụp chính app này | mở app | không gợi ý |
| P13-S05 | (máy) Chụp màn hình biên lai rồi mở app, chạm thẻ | quét | form điền số tiền, người nhận, ngày giờ |
| P13-S06 | Chưa cấp quyền đọc ảnh | mở màn Quét biên lai | có nút bật gợi ý kèm giải thích; không có thẻ gợi ý |
| P13-S07 | Chỉ cho chọn vài ảnh hoặc từ chối | sau hộp thoại quyền | giải thích và có nút mở cài đặt ứng dụng |
| P13-S08 | (máy) Chụp màn hình, + → Dán ảnh biên lai, chạm gợi ý trên Gboard | dán | form được điền từ ảnh đó |
