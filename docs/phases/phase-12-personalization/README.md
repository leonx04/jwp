# Phase 12: Cá nhân hoá (đang làm)

> Trạng thái: giao diện Kotlin **mới viết, chưa build và chưa chạy trên máy**.

## Đã làm
- **Màu chủ đạo**: Cài đặt → Màu chủ đạo, chọn 1 trong 11 màu hoặc "Mặc định". Lưu trong bảng cài đặt (`accent`), áp lên toàn app qua `JwpTheme(accent)`. Giao diện tối pha trắng 30% cho nổi; màu chữ trên nền chủ đạo tự chọn sáng / tối theo độ chói (`ui/theme/accent`).

## Chưa làm
Xuất / nhập hồ sơ cài đặt JSON, khoá app (vân tay / mã PIN), dữ liệu khởi tạo lần đầu, widget màn hình chính, cài đặt thông báo.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P12-01 | Không chọn màu | áp màu chủ đạo | giữ nguyên bộ màu chủ đề |
| P12-02 | Chọn vàng sáng / chàm đậm | áp màu | chữ trên nền là tối / trắng |
| P12-03 | Giao diện tối | áp màu | màu được pha sáng hơn gốc |
| P12-04 | Chọn màu | áp màu | các màu khác (nền, chi tiêu) không đổi |
| P12-05 | (máy) Cài đặt → chọn một màu | quay lại Hôm nay | nút, tab, thanh tiến độ đổi sang màu đó; mở lại app vẫn giữ |
