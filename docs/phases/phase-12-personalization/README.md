# Phase 12: Cá nhân hoá và hoàn thiện màn chính

> Trạng thái: lõi Rust có test; giao diện Kotlin build được và unit test qua. Lọc giao dịch, thẻ "Cần chi đến kỳ lương" và màu chủ đạo đã thấy chạy trên máy thật; các phần còn lại **chưa chạy thử trên máy**.

## Đã làm
- **Màu chủ đạo**: 11 màu hoặc "Mặc định"; chữ trên nền tự chọn sáng / tối; giao diện tối pha trắng 30%.
- **Thông báo**: bật / tắt nhắc nhở, khoản phải trả, khoản sắp thu, quá hạn, báo cáo buổi sáng, giờ yên lặng (xem Phase 8 bổ sung).
- **Hồ sơ cài đặt JSON**: xuất / nhập trong Sao lưu và dữ liệu. Lõi chỉ cho phép một danh sách khoá cố định và kiểm tra từng giá trị; không bao giờ có mã PIN, thư mục sao lưu hay dữ liệu tài chính.
- **Khoá app**: PIN 6 số (PBKDF2-SHA256, muối ngẫu nhiên), vân tay / khuôn mặt qua API hệ thống. Khoá lúc mở nguội; rời app từ 15 giây rồi quay lại thì khoá lại; sai 5 lần tạm khoá 30 giây; không dựng nội dung app khi đang khoá; ẩn ảnh ở màn hình đa nhiệm.
- **Màn Giao dịch**: chọn tháng (chạm tên tháng để xem tất cả), dải tổng thu / chi / chênh lệch, tìm kiếm, chip loại cuộn ngang, bảng lọc ví / danh mục / nhãn / số tiền (mỗi nhóm một hàng cuộn ngang).
- **Ảnh biểu tượng cho ví**: cắt vuông, thu về 192px, lưu PNG trong thư mục riêng; khoá `img:<mã>`; mất ảnh thì dùng biểu tượng mặc định.
- **Cần chi đến kỳ lương** (màn Hôm nay): khoản chi định kỳ chưa trả, kỳ trả góp và kỳ thanh toán thẻ từ nay đến ngày nhận thu nhập kế tiếp, kèm tổng.
- **Onboarding**: lần đầu mở app (chưa có ví nào) chọn ví khởi đầu và nhập số dư; có thể bỏ qua; người dùng cũ không bao giờ bị hỏi.
- **Widget màn hình chính**: "Hôm nay còn được chi", mức chi mỗi ngày, mốc tính và ngân sách đáng chú ý nhất; theo giao diện sáng / tối, tôn trọng "Ẩn số dư", tự cập nhật khi dữ liệu đổi.

## Chưa làm
Đưa ảnh biểu tượng ví vào file sao lưu; ảnh ví chưa tự dọn file cũ khi đổi ảnh.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P12-01 | Không chọn màu | áp màu chủ đạo | giữ nguyên bộ màu chủ đề |
| P12-02 | Chọn vàng sáng / chàm đậm | áp màu | chữ trên nền là tối / trắng |
| P12-03 | Giao diện tối | áp màu | màu được pha sáng hơn gốc |
| P12-04 | Chọn màu | áp màu | các màu khác (nền, chi tiêu) không đổi |
| P12-05 | (máy) Cài đặt → chọn một màu | quay lại Hôm nay | nút, tab, thanh tiến độ đổi sang màu đó; mở lại app vẫn giữ |
| P12-06 | Hồ sơ có giá trị sai và khoá lạ | nhập | chỉ giá trị hợp lệ được áp, còn lại đếm là bỏ qua |
| P12-07 | Cài đặt có PIN và thư mục sao lưu | xuất hồ sơ | file không chứa PIN hay thư mục |
| P12-08 | File không phải hồ sơ / bản mới hơn | nhập | `InvalidInput`, không đổi gì |
| P12-09 | PIN 6 số | băm rồi kiểm tra | đúng PIN khớp, sai thì không; chuỗi lưu không chứa PIN; hai lần băm khác nhau |
| P12-10 | Chuỗi băm sai định dạng | kiểm tra | không khớp, không ném lỗi |
| P12-11 | Rời app 14 / 15 giây | quay lại | không khoá / khoá lại |
| P12-12 | Sai PIN 5 lần | nhập lần thứ 6 trong 30 giây | bị chặn; sau 30 giây nhập lại được |
| P12-13 | (máy) Cài đặt → bật khoá, nhập PIN 2 lần | thoát app, mở lại | hỏi PIN; vân tay mở được nếu đã bật |
| P12-14 | Tắt nhắc "khoản phải trả" | đến hạn một khoản chi | không có thông báo; khoản thu vẫn báo |
| P12-15 | Tháng 11/2026 | chọn tháng | khoảng từ 1/11 đến 1/12 (giờ máy); tháng 2/2028 có 29 ngày; lùi qua năm đúng |
| P12-16 | (máy) Giao dịch → lùi tháng, chọn ví và danh mục | xem danh sách | chỉ giao dịch của tháng đó, ví đó, danh mục đó; tổng thu chi đúng kỳ |
| P12-17 | (máy) Chạm tên tháng | xem | "Tất cả thời gian"; chạm lại về tháng này |
| P12-18 | Ảnh bất kỳ | chọn làm biểu tượng ví | cắt vuông ở giữa, 192px; khoá `img:<mã>` hợp lệ với lõi |
| P12-19 | (máy) Form ví → Chọn ảnh | lưu | danh sách và chi tiết ví hiện ảnh; "Bỏ ảnh" về biểu tượng mặc định |
| P12-20 | Có khoản chi định kỳ trước và sau ngày nhận lương | xem Hôm nay | chỉ khoản chưa trả đến mốc lương, quá hạn lên trước, có tổng |
| P12-21 | Khoản thu hoặc đã trả hoặc quá mốc | xem thẻ | không hiện |
| P12-22 | Chưa có ví nào, chưa qua màn chào | mở app | hiện onboarding; chọn ví + số dư → tạo đúng ví; bỏ qua → vào app |
| P12-23 | Đã có ví | mở app | không hiện onboarding, kể cả sau khi xoá hết ví |
| P12-24 | Chọn ví nhưng số dư gõ sai | hoàn tất | báo lỗi, không ví nào được tạo |
| P12-25 | Hai ngân sách, một vượt | chọn cho widget | ngân sách vượt; hạn mức 0 bị bỏ; phần trăm tối đa 999 |
| P12-26 | (máy) Thêm widget "Hôm nay còn được chi" | thêm khoản chi | widget cập nhật sau khoảng 1,5 giây; bật "Ẩn số dư" thì che số |
