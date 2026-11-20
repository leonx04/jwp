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

## Đã kiểm chứng trên máy thật (Honor Magic 5 Pro, Android 16, arm64)
Đã chạy bằng adb, không có máy ảo.
- App cài và mở được; thư viện Rust nạp qua UniFFI; DB SQLite được tạo và migration chạy.
- Luồng thật chạy đúng: tạo ví, thêm khoản chi `50k` → Rust đọc thành 50.000 → số dư −50.000 ₫, "Chi tháng này" 50.000 ₫, dòng "Ăn uống" nhóm theo ngày. (Khớp kịch bản P4-02, P4-04.)
- Bấm đổi tab 24 lần liên tục: không crash, app vẫn sống (P4-14). Độ mượt đo bằng `dumpsys gfxinfo`:

| Bản build | Trung vị | 90% khung ≤ | 99% khung ≤ | Khung giật |
|---|---|---|---|---|
| debug | 16 ms | 34 ms | 121 ms | 8,4% |
| release (R8) | 11 ms | 19 ms | 28 ms | 9,6% |

  Bản debug không đại diện cho độ mượt thật, hãy đánh giá trên bản release. Màn đang chạy 60 Hz khi đo.
- Lỗi tìm thấy khi chạy thật và đã sửa: (1) thanh tiêu đề mặc định của hệ thống che thanh kính (theme phải là `NoActionBar`); (2) thanh tab và nút + lộ xuyên qua bảng trượt; (3) chữ gợi ý ô số tiền quá to; (4) nút "Thêm khoản chi/thu" quá mờ.
- Làm lại kính theo đúng mẫu chính thức của thư viện: thanh tab 3 lớp với viên thấu kính phóng đại biểu tượng, kéo thả, co giãn theo vận tốc, tán sắc màu; nút kính nhún và có quầng sáng theo ngón tay. (Phần nhận định "giống kính lỏng của Apple chưa" do người dùng đánh giá trên máy.)

## Nền cho nhập dữ liệu từ app JWP cũ (chưa nối giao diện)
Theo yêu cầu "chưa nhập dữ liệu bây giờ, chỉ chuẩn bị thiết kế": lõi Rust đã có sẵn nền, chưa có màn hình nhập, và chưa nhập dữ liệu thật nào.
- Migration `0004_legacy_ids.sql`: cột `legacy_id` (duy nhất, cho phép NULL) trên ví, danh mục, giao dịch, chuyển tiền. Nhập lại cùng file hoặc file mới hơn thì bản ghi đã có được nhận ra và bỏ qua.
- `rust/src/features/backup/`: đọc file sao lưu JSON của app cũ (`"app":"JWP"`, `schemaVersion` ≤ 1) và ánh xạ sang cấu trúc mới.
  - Loại ví đoán theo tên; danh mục dùng cho cả thu lẫn chi được tách thành hai.
  - Giao dịch chuyển tiền cũ + giao dịch phí con gộp thành một lần chuyển có phí.
  - Bỏ qua và đếm: số tiền ≤ 0, tham chiếu ví không có, loại lạ.
  - Tag, lịch, nợ, ngân sách, quỹ chưa có trong app mới: chỉ đếm vào báo cáo.
  - Danh mục mặc định chưa dùng được ẩn đi (không xoá) khi đã có danh mục từ app cũ.
  - Chạy trong một transaction; lỗi thì không đổi gì.
- API Kotlin sẽ có: `importJwpBackup(json) → ImportReport` (cần chạy lại `scripts/build-rust.ps1`).
- 21 test Rust cho phần này (ánh xạ, chuyển tiền + phí, nhập hai lần không nhân đôi, file mới hơn chỉ thêm phần mới, hoàn tác khi lỗi).

### Kịch bản kiểm thử tự động (nhập dữ liệu)
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P4-I1 | File sao lưu JWP hợp lệ | nhập | ví, danh mục, giao dịch, chuyển tiền được tạo; số dư các ví khớp tính tay |
| P4-I2 | Đã nhập một file | nhập lại đúng file đó | không thêm gì, báo "đã có" đúng số lượng |
| P4-I3 | Đã nhập file cũ | nhập file mới hơn (có thêm giao dịch) | chỉ thêm giao dịch mới |
| P4-I4 | File có chuyển tiền kèm giao dịch phí | nhập | một lần chuyển có phí, không có giao dịch phí riêng |
| P4-I5 | File có số tiền 0 / ví không tồn tại | nhập | các dòng đó bị bỏ qua và nằm trong `skippedInvalid` |
| P4-I6 | File không phải JWP (`"app":"Ivy"`) hoặc không phải JSON | nhập | `InvalidInput`, DB không đổi |
| P4-I7 | Ví do người dùng tạo trong app mới | nhập | ví đó và số dư không bị đụng tới |

## Chưa làm / hạn chế
- Chưa đánh giá được ảnh chụp "kính có giống Apple không": cần người dùng thử trên máy (nhấn giữ và kéo viên chọn trên thanh tab, nhấn nút +).
- Bản release hiện ký bằng khoá debug (chỉ để thử trên máy), phải đổi khoá phát hành thật trước khi phát hành.
- Màn Giao dịch: ô tìm kiếm chưa có gợi ý; bấm vào dòng chưa làm gì.
- Chưa sửa/xoá giao dịch, chưa có chuyển tiền và điều chỉnh số dư trên giao diện (Phase 5). Lõi Rust đã có sẵn các lệnh này.
- Giao dịch luôn lấy thời gian hiện tại (chưa chọn ngày giờ).
- Bảng trượt đóng ngay, chưa có hoạt ảnh trượt xuống khi đóng.
- Ô nhập dùng `BasicTextField` bản cũ (có cảnh báo deprecated), sẽ chuyển sang bản dùng `TextFieldState`.
- Kính khúc xạ cần Android 13+ (`minSdk = 33`).
