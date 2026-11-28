# Phase 14: Thói quen chi tiêu và kỳ lương

Bắt nguồn từ phân tích lịch sử chi tiêu thật: nhiều khoản nhỏ lặp lại, phân loại chưa nhất quán, hơn nửa tiền chi là
khoản bắt buộc, lương về giữa tháng nên xem theo tháng lịch bị lệch, và phải điều chỉnh số dư nhiều lần.

## Tính năng

| Tính năng | Lõi Rust | Giao diện |
|---|---|---|
| Tự gán danh mục, phân loại hàng loạt | `features/categorize` | `feature/categorize`, form nhập |
| Ghi một chạm (Hôm nay), gợi ý ở menu + và widget | `features/frequent` | `feature/today/frequent`, `feature/shell/addmenu`, `feature/widget` |
| Báo cáo theo kỳ lương | `features/reports` | `feature/reports/month` |
| Kỳ lương, nghĩa vụ, phong bì | `features/paycycle` (migration `0014`) | `feature/paycycle` |
| Đối chiếu nhanh và nhắc hằng tuần | `features/reconcile/checkup.rs` | `feature/checkup`, `feature/reminders` |

## Quy ước

- App chỉ **đề xuất**: danh mục người dùng đã chạm chọn (kể cả "không chọn") không bao giờ bị đè.
- Không đủ chắc thì không đoán danh mục: cần đúng tiêu đề chiếm ít nhất một nửa, hoặc tên danh mục nằm trong tiêu đề,
  hoặc các từ đủ nghiêng về một danh mục (từ chung như "mua", "tiền" không được bỏ phiếu).
- Gán hàng loạt và ghi một chạm đều hoàn tác được. Chạm trên menu + và widget chỉ mở form điền sẵn.
- Kỳ lương không đếm một đồng hai lần: khoản trả theo lịch không tính vào tiêu tự do; chi trong danh mục có phong bì
  tính vào phong bì; chi bằng ví trả sau có đặt hạn được tính khi đến sao kê.
- Mỗi khoản bắt buộc tính theo số lớn hơn giữa dự tính và đã trả.
- Ngày nhận lương suy từ lịch sử (trung vị ngày của khoản thu lớn nhất mỗi tháng), người dùng đặt lại được.

## Giới hạn

- Kỳ lương không áp quy tắc dời ngày cuối tuần cho ngày nhận lương.
- Sao kê ví trả sau chỉ hiện ở kỳ chứa hạn thanh toán của kỳ sao kê đã chốt.
- Phong bì là kế hoạch, không tự chuyển tiền giữa các ví.

## Kịch bản kiểm thử

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P14-C01 | "Ăn sáng" đã xếp Ăn uống 9 lần, Hoá đơn 3 lần | gõ "an sang" | đề xuất Ăn uống |
| P14-C02 | Tiêu đề chia đều ba danh mục | gõ | không đề xuất |
| P14-C03 | Có danh mục "Đổ Xăng", chưa có lịch sử | gõ "đổ xăng xe thuê" | đề xuất Đổ Xăng |
| P14-C04 | "ăn sáng", "ăn trưa" thuộc Ăn uống | gõ "ăn tối" | đề xuất Ăn uống |
| P14-C05 | Người dùng đã tự chọn danh mục hoặc "không chọn" | gõ tiếp tiêu đề | giữ nguyên lựa chọn |
| P14-C06 | Nhiều khoản chưa phân loại | bấm "Áp dụng tất cả gợi ý" | chỉ gán khoản chưa có danh mục |
| P14-C07 | Vừa gộp một tiêu đề xếp lẫn | bấm Hoàn tác | mọi giao dịch về đúng danh mục cũ |
| P14-F01 | Khoản chi lặp từ 3 lần trong 120 ngày | mở Hôm nay | hiện ở "Ghi nhanh" với số tiền, ví, danh mục hay dùng |
| P14-F02 | Buổi sáng; có khoản hay ghi buổi sáng và buổi tối | mở Hôm nay | khoản buổi sáng đứng trước |
| P14-F03 | Khoản đã ghi hôm nay; khoản có lịch định kỳ; khoản trên 500.000 | mở Hôm nay | khoản đã ghi có ✓ và xuống cuối; hai loại kia không hiện |
| P14-F04 | (máy) Chạm một khoản ở "Ghi nhanh" | chạm | ghi ngay, hiện Hoàn tác; Hoàn tác thì xoá đúng khoản đó |
| P14-F05 | (máy) Chạm giữ; chạm ở menu + hoặc widget | chạm | mở form điền sẵn, chưa lưu |
| P14-K01 | Lương các tháng về ngày 17, 18, 17, 20 | mở Kỳ lương | ngày lương 17, kỳ 17 đến 16 tháng sau |
| P14-K02 | Ngày lương 31, tháng 2 | tính kỳ | lấy ngày cuối tháng |
| P14-K03 | Có lịch chi, phong bì gắn danh mục, khoản tiêu khác | xem kỳ này | còn tự do = thu nhập − bắt buộc − tiêu tự do, không đếm trùng |
| P14-K04 | Trả một khoản lịch ít hơn số dự tính | xem kỳ | tính theo số đã trả |
| P14-K05 | Khoản bắt buộc vượt ngưỡng | xem kỳ, thẻ Hôm nay | cảnh báo màu đỏ kèm phần trăm |
| P14-K06 | Danh mục chi từ 500.000 mỗi kỳ ở ít nhất 2 kỳ | xem kỳ | gợi ý thêm phong bì; đã có phong bì thì thôi gợi ý |
| P14-K07 | Một danh mục đã thuộc phong bì | gắn vào phong bì khác | từ chối |
| P14-K08 | Lương đã về, chưa có phong bì | mở Hôm nay | thẻ kỳ lương mời chia phong bì |
| P14-K09 | Báo cáo tháng, chọn "Kỳ lương" | xem | số tính từ ngày nhận lương đến hôm trước kỳ sau; lựa chọn được nhớ |
| P14-R01 | Quá 7 ngày chưa đối chiếu | mở Hôm nay | thẻ nhắc; "Để sau" ẩn 3 ngày |
| P14-R02 | Nhập số thật khác app ở một ví | chốt | ghi điều chỉnh đúng ví đó |
| P14-R03 | Một ví trong danh sách lỗi | chốt | không ví nào bị đổi |
| P14-R04 | Đã gửi thông báo nhắc trong 7 ngày | việc nền chạy lại | không báo thêm; tắt được trong Cài đặt |

## Bổ sung: chi tiết hoá đơn mua hàng

Một hoá đơn là **một khoản chi** giữ tổng tiền thực trả; các món là chi tiết bên trong (`features/items`, migration `0015`).
Tổng các món được phép lệch số tiền (thuế, giảm giá); app hiện độ lệch chứ không tự sửa.

Giới hạn: mới kiểm bằng **một** hoá đơn thật (phiếu tạm tính iPOS chụp nghiêng); kiểu phiếu khác có thể cần chỉnh. Tên món
phụ thuộc chất lượng nhận dạng chữ (ML Kit hay làm sai dấu), nên có nút đổi tên để gộp.

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P14-I01 | Hoá đơn siêu thị bốn cột, có tiền khách đưa, tiền thừa | đọc | đúng từng món, số lượng, thành tiền; không lấy dòng tổng và thanh toán |
| P14-I02 | Tên món một hàng, "2 x 18.000 36.000" hàng dưới; số lượng lẻ 0,5 | đọc | ghép đúng |
| P14-I03 | Ảnh chuyển khoản MoMo, SMS ngân hàng | đọc | không có món nào |
| P14-I04 | Chỉ một dòng giá | đọc | chỉ nhận khi có dòng tổng khớp |
| P14-I05 | (máy) Quét hoá đơn mua hàng | quét | form có tổng tiền và danh sách món sửa được |
| P14-I06 | Tổng các món khác số tiền | xem form | hiện độ lệch và nút lấy tổng các món |
| P14-I07 | Một món thiếu số tiền | lưu | không lưu, báo sửa hoặc xoá món đó |
| P14-I08 | Mở lại khoản chi có món | mở | thấy danh sách món; sửa rồi lưu giữ đúng |
| P14-I09 | Cùng món ở nhiều hoá đơn | mở "Món đã mua" | gộp theo tên không dấu; một hoá đơn tính một lần mua |
| P14-I10 | Chạm một món | xem | từng lần mua: ngày, nơi mua, số lượng, đơn giá; chạm mở hoá đơn |
| P14-I11 | Tên đọc lệch | đổi tên trùng món đúng | hai nhóm gộp làm một |
| P14-I12 | Xoá khoản chi | xoá | các món của khoản đó cũng mất |
| P14-I13 | Phiếu tạm tính iPOS thật chụp nghiêng, có dòng "Thành tiền" và "Tổng tiền" | quét | 9 món cộng đúng tổng; dòng tổng không thành món; món giá 0 bị bỏ |
| P14-I14 | Giờ vào và "Giờ ra" ở dòng khác dòng ngày | quét | lấy giờ ra làm giờ của khoản chi |
| P14-I15 | Tên quán in ngay trên dòng địa chỉ (OCR đọc "Đla chỉ") | quét | lấy làm tiêu đề, không lấy tên phiếu |

## Bổ sung: chia sẻ vào app, lối tắt, quét nhiều ảnh, tìm theo món

- **Chia sẻ ảnh vào JWP:** nhận một hoặc nhiều ảnh từ app khác. Chỉ nhận đường dẫn `content://` của app khác, để
  app lạ không thể nhờ JWP đọc file riêng của chính nó. `MainActivity` chạy `singleTask` nên chỉ có một phiên.
  Đang khoá thì mở khoá xong mới xử lý.
- **Lối tắt** khi giữ biểu tượng app: "Thêm khoản chi", "Quét ảnh mới".
- **Quét nhiều ảnh** (tối đa 10): đọc lần lượt, soát và sửa tại chỗ, lưu mọi khoản đã chọn. Khoản đã lưu không ghi
  lại lần nữa. Lưu tuần tự: gặp lỗi thì dừng, các khoản đã lưu trước đó vẫn giữ.
- **Tìm giao dịch** khớp cả tên món trong hoá đơn.

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P14-S01 | (máy) Đang ở MoMo hoặc Thư viện | Chia sẻ một ảnh, chọn JWP | mở quét ảnh đó rồi form điền sẵn |
| P14-S02 | (máy) Chọn nhiều ảnh rồi Chia sẻ vào JWP | chia sẻ | mở màn Quét nhiều biên lai |
| P14-S03 | App lạ gửi đường dẫn `file://` hoặc của chính JWP | chia sẻ | bị bỏ qua |
| P14-S04 | (máy) Đang bật khoá | chia sẻ ảnh | phải mở khoá trước, sau đó mới quét |
| P14-S05 | (máy) Mở lại app từ danh sách gần đây | mở | không quét lại ảnh cũ |
| P14-S06 | (máy) Giữ biểu tượng app | chọn lối tắt | mở form chi trống, hoặc quét ảnh chụp mới nhất (không có thì mở màn quét) |
| P14-S07 | Hai ảnh cùng mã giao dịch trong lô | đọc | ảnh sau bị đánh dấu trùng và bỏ chọn |
| P14-S08 | Mã giao dịch đã có trong sổ | đọc | đánh dấu trùng và bỏ chọn |
| P14-S09 | Ảnh không nhận ra ví | soát | dùng ví mặc định của lô, đổi được cho từng dòng |
| P14-S10 | Một ảnh không đọc được trong lô | lưu | các ảnh khác vẫn lưu được |
| P14-S11 | (máy) Bấm lưu rồi bấm lại | lưu | không ghi trùng |
| P14-S12 | Hoá đơn có món "Sữa TH 1L" | tìm "sua th" ở tab Giao dịch | ra hoá đơn đó |
