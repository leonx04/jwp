# Phase 4: App Android native (Kotlin Compose + lõi Rust)

## Mục tiêu
Chuyển giao diện sang Kotlin + Jetpack Compose với kính liquid glass, nối với lõi Rust qua UniFFI, có đủ bốn màn chính và hai form thêm dữ liệu.

## Đã làm
**Kiến trúc**
- Tách lõi Rust khỏi Tauri: crate `jwp-core` (`cdylib` + `rlib`), giao diện công khai là đối tượng `JwpCore` (`rust/src/api.rs`). Model dùng `uniffi::Record/Enum`, lỗi dùng `uniffi::Error` (Kotlin nhận `AppException.*`).
- `scripts/build-rust.ps1`: build `.so` (arm64-v8a + x86_64) bằng cargo-ndk rồi sinh mã Kotlin vào `android/app/src/main/java/uniffi/`.
- `CoreGateway`: cổng duy nhất gọi Rust, luôn chạy luồng IO; `DataChanges` báo cho các màn hình tải lại khi có ghi.

**Giao diện**
- Chủ đề Sáng / Tối / AMOLED / Theo hệ thống (tông chàm, nền xanh lam đậm, theo bản đã duyệt), phông Be Vietnam Pro đóng gói sẵn.
- Kính (thư viện Backdrop 2.0.1): thanh tiêu đề, thanh tab, nút +, bảng trượt. Nền loang hai quầng màu cho kính có thứ làm mờ/khúc xạ. Viên chọn tab trượt bằng spring.
- Màn **Hôm nay** (tổng số dư, thu/chi tháng, gần đây, thêm nhanh), **Giao dịch** (lọc Tất cả/Thu/Chi/Chuyển, tìm ghi chú có debounce, nhóm theo ngày, tải thêm), **Ví** (tổng + danh sách + thêm ví), **Cài đặt** (chủ đề, ngôn ngữ, ẩn số dư).
- Form thêm ví và thêm giao dịch (bảng trượt kính).
- Ẩn số dư toàn app, đổi ngôn ngữ trong app (LocaleManager), tiền/ngày theo ngôn ngữ (ICU).

**Chống treo khi đổi tab nhanh**
- ViewModel mỗi tab sống cấp Activity: đổi tab không dựng lại hay tải lại.
- `mapLatest` huỷ lần tải cũ; giữ dữ liệu cũ trong lúc tải; `LazyColumn` có `key`/`contentType`.
- Viên chọn tab dùng `offset { }` (không compose lại); chuyển tab bằng `Crossfade` 140ms.

**Đa ngôn ngữ**: `values/strings.xml` (vi) + `values-en/strings.xml`; test `StringsParityTest` bắt thiếu key và lệch tham số.

## File chính
- `rust/src/api.rs`, `rust/Cargo.toml`, `scripts/build-rust.ps1`
- `android/app/src/main/java/com/jwp/app/`
  - `core/`: `AppContainer`, `data/CoreGateway`, `format/`, `time/`, `timeline/`, `error/`
  - `ui/theme`, `ui/glass`, `ui/components`
  - `feature/`: `shell`, `today`, `transactions`, `accounts`, `settings`, `timeline`, `lookup`
- `android/app/src/main/res/values*/strings.xml`

## Phiên bản công cụ đã dùng
AGP 9.5.2, Gradle 9.6.0, Kotlin 2.4.21, Compose BOM 2026.11.01, compileSdk 37.2, minSdk 33, UniFFI 0.32.2, cargo-ndk 4.1.2, Backdrop 2.0.1.

## Test hiện có
| Nơi | Số test | Kiểm cái gì |
|---|---|---|
| Rust `cargo test` | 61 | toàn bộ lõi (xem phase 1–3) |
| `StringsParityTest` | 3 | vi và en có cùng key, cùng tham số `%1$s`, không chuỗi rỗng |
| `TimeRangeTest` | 4 | khoảng tháng, cuối tháng, qua năm, tháng 2 nhuận |
| `TimelineTest` | 5 | gộp giao dịch + chuyển tiền, khoá không trùng, gom theo ngày, rỗng |
| `InitialsTest` | 3 | chữ cái đầu của biểu tượng tròn |

## Kịch bản kiểm thử tự động
(Viết dạng test giao diện Compose / instrumented khi có thiết bị; các ID giữ ổn định.)

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P4-01 | App mở lần đầu, chưa có ví | vào tab Hôm nay | thấy "Bắt đầu bằng một chiếc ví" và nút tạo ví |
| P4-02 | Chưa có ví | bấm "Tạo ví đầu tiên", nhập tên "Tiền mặt", Lưu | form đóng, màn Hôm nay hiện tổng số dư 0 ₫ |
| P4-03 | Có ví số dư ban đầu `1,5tr` | xem Hôm nay | tổng số dư hiển thị `1.500.000 ₫` (vi) |
| P4-04 | Có ví | bấm nút +, chọn Chi, nhập `50k`, Lưu | form đóng, "Chi tháng này" tăng 50.000 ₫, dòng mới ở "Gần đây" |
| P4-05 | Form thêm giao dịch | nhập số tiền `abc`, Lưu | hiện "Số tiền chưa hợp lệ.", form không đóng |
| P4-06 | Form thêm giao dịch, chọn Chi | đổi sang Thu | danh sách danh mục đổi sang danh mục thu, danh mục đã chọn (sai chiều) bị bỏ |
| P4-07 | Có giao dịch | bật "Ẩn số dư" ở thanh trên | mọi số tiền hiện `••••` |
| P4-08 | Ẩn số dư đang bật | đóng và mở lại app | vẫn đang ẩn |
| P4-09 | Cài đặt | chọn AMOLED | nền đen tuyền; mở lại app vẫn AMOLED |
| P4-10 | Cài đặt | chọn English | mọi chữ chuyển tiếng Anh, tiền hiển thị `₫1,500,000` |
| P4-11 | Tab Giao dịch có 3 giao dịch | gõ ghi chú vào ô tìm | danh sách chỉ còn giao dịch khớp, sau khoảng 250ms |
| P4-12 | Tab Giao dịch | chọn lọc "Chi" | chỉ giao dịch chi, không có chuyển tiền |
| P4-13 | Tab Giao dịch có hơn 50 dòng | kéo xuống cuối, bấm tải thêm | thêm tối đa 50 dòng |
| P4-14 | Bất kỳ tab | bấm đổi tab liên tục 20 lần trong 3 giây | không treo, không crash, tab cuối cùng đúng với lần bấm cuối |
| P4-15 | Đang ở form thêm giao dịch | bấm nút Back | form đóng, không thoát app |
| P4-16 | Giao dịch đã ghi | kill app, mở lại | dữ liệu còn nguyên |
| P4-17 | Ví có tên rất dài | xem danh sách Ví | tên cắt bằng "…", số dư vẫn thấy đủ |

## Chưa làm / hạn chế
- **Chưa kiểm chứng trên thiết bị thật.** Mới build được APK và chạy test JVM. Hiệu ứng kính khúc xạ, độ mượt và việc nạp thư viện Rust lúc chạy cần xem trên máy thật.
- Chưa sửa/xoá giao dịch, chưa có chuyển tiền và điều chỉnh số dư trên giao diện (Phase 5). Lõi Rust đã có sẵn các lệnh này.
- Giao dịch luôn lấy thời gian hiện tại (chưa chọn ngày giờ).
- Bảng trượt đóng ngay, chưa có hoạt ảnh trượt xuống khi đóng.
- Ô nhập dùng `BasicTextField` bản cũ (có cảnh báo deprecated), sẽ chuyển sang bản dùng `TextFieldState`.
- Kính khúc xạ cần Android 13+ (`minSdk = 33`).
