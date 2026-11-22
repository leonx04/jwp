# Phase 12: Cá nhân hoá và hoàn thiện màn chính (đang làm)

> Trạng thái: lõi Rust có test (352 test); giao diện Kotlin **build được, unit test qua**, phần lớn **chưa chạy thử trên máy thật** (riêng màu chủ đạo đã thấy chạy).

## Đã làm
- **Màu chủ đạo**: Cài đặt → Màu chủ đạo, 11 màu hoặc "Mặc định". Giao diện tối pha trắng 30% cho nổi; màu chữ trên nền tự chọn sáng / tối theo độ chói (`ui/theme/accent`).
- **Thông báo**: Cài đặt → Thông báo: bật / tắt nhắc nhở, khoản phải trả, khoản sắp thu, quá hạn. Việc nền nhắc hạn lọc theo các tuỳ chọn này (`feature/settings/notifications`).
- **Hồ sơ cài đặt JSON**: Sao lưu và dữ liệu → xuất / nhập. Lõi `features/profile` chỉ cho phép một danh sách khoá cố định và kiểm tra từng giá trị; không bao giờ có mã PIN, thư mục sao lưu hay dữ liệu tài chính. Giá trị sai hoặc khoá lạ bị bỏ qua và đếm lại.
- **Khoá app** (`feature/security`): PIN 6 số (PBKDF2-SHA256, muối ngẫu nhiên, so sánh thời gian cố định), vân tay / khuôn mặt qua API sinh trắc học của hệ thống. Khoá lúc mở nguội; rời app từ 15 giây trở lên rồi quay lại thì khoá lại; sai 5 lần liên tiếp thì tạm khoá ô nhập 30 giây. Đang khoá thì không dựng nội dung app, và ảnh ở màn hình đa nhiệm bị ẩn.
- **Màn Giao dịch**: chọn tháng (chạm tên tháng để xem "tất cả thời gian"), dải tổng thu / chi / chênh lệch của kỳ, ô tìm kiếm, chip loại cuộn ngang, nút "Bộ lọc" mở bảng ví / danh mục / nhãn / số tiền, có số điều kiện đang bật và nút xoá. Thanh chọn tháng dùng chung với màn Phân tích.
- **Ảnh biểu tượng cho ví**: form ví có nút "Chọn ảnh" (logo ngân hàng, ví điện tử...). Ảnh được cắt vuông ở giữa, thu về 192px, lưu PNG trong thư mục riêng của app; khoá lưu là `img:<mã>`. Ảnh mất (vd khôi phục sang máy khác) thì tự dùng biểu tượng mặc định.
- **Cần chi đến kỳ lương**: thẻ ở màn Hôm nay liệt kê các khoản chi định kỳ chưa trả từ nay đến ngày nhận thu nhập định kỳ kế tiếp (cùng mốc với "Hôm nay còn được chi"), kèm tổng, đánh dấu quá hạn.

## Chưa làm
Dữ liệu khởi đầu lần đầu mở app (onboarding), widget màn hình chính, giờ yên lặng và báo cáo buổi sáng, đưa ảnh ví vào file sao lưu.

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
| P12-09 | PIN 6 số | băm rồi kiểm tra | đúng PIN khớp, sai thì không; chuỗi lưu không chứa PIN; hai lần băm cho kết quả khác nhau |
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
