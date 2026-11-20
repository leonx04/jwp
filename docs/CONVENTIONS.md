# Quy tắc code: JWP-Rust

App Android: giao diện Kotlin + Jetpack Compose, lõi Rust (SQLite, nghiệp vụ) nối qua UniFFI.

## 1. Cấu trúc thư mục

Chia theo **tính năng**. Phần dùng chung nằm ở `core/` (Rust, Kotlin) và `ui/` (Kotlin).

```
JWP-Rust/
├── docs/
│   ├── PLAN.md, CONVENTIONS.md
│   └── phases/phase-N-tên/README.md   # Mỗi phase xong có một thư mục mô tả đã làm gì + kịch bản test
├── scripts/build-rust.ps1             # Build .so cho Android + sinh mã Kotlin
├── rust/                              # Lõi Rust (crate jwp-core)
│   ├── migrations/                    # SQL đánh số 0001_*.sql, KHÔNG sửa file đã phát hành
│   └── src/
│       ├── lib.rs                     # Khai báo module + uniffi::setup_scaffolding!()
│       ├── api.rs                     # Đối tượng JwpCore: lớp mỏng Kotlin gọi
│       ├── core/<mối quan tâm>/mod.rs # Dùng chung, mỗi thứ một thư mục: error, money, db, clock, state, validate, flow, text, sql_enum
│       └── features/<tên>/            # accounts, categories, transactions, transfers, settings...
│           ├── mod.rs
│           ├── model.rs               # Kiểu dữ liệu (uniffi::Record / Enum)
│           ├── logic.rs               # Nghiệp vụ THUẦN: không đọc DB, không IO
│           └── repo.rs                # Câu lệnh SQL
└── android/                           # App Kotlin
    └── app/src/main/
        ├── java/com/jwp/app/
        │   ├── MainActivity.kt, JwpApplication.kt
        │   ├── core/<mối quan tâm>/   # di (AppContainer), data (CoreGateway), format, time, timeline, error
        │   ├── ui/
        │   │   ├── theme/<mục>/       # color, typography, dimension, mode, palette (mỗi mục một thư mục)
        │   │   ├── glass/<mục>/       # surface, aurora, topbar, tabbar, button, gesture
        │   │   └── components/<tên>/  # mỗi thành phần một thư mục: button, textfield, sheet, card, icon...
        │   ├── feature/<tính năng>/<chức năng>/   # xem quy tắc thư mục bên dưới
        │   └── uniffi/                # TỰ SINH, không sửa tay, không commit
        ├── jniLibs/                   # TỰ SINH (.so), không commit
        └── res/                       # values (vi, mặc định), values-en, font, drawable...
```

**Mỗi chức năng một thư mục riêng.** Không gom nhiều chức năng vào cùng một thư mục. Ví dụ tính năng `accounts` gồm các chức năng: `list` (danh sách ví), `form` (tạo/sửa ví), `adjust` (điều chỉnh số dư), `detail` (chi tiết ví), `common` (thứ dùng chung của tính năng, như nhãn loại ví). Trong thư mục một chức năng chỉ có file của chức năng đó (`XxxScreen` / `XxxSheet`, `XxxViewModel`, `XxxState` hoặc `XxxUiState`). Quy tắc áp dụng cho cả `ui/components` (mỗi thành phần một thư mục), `ui/theme`, `ui/glass`, `core`.
- Package khớp đúng đường dẫn thư mục (`com.jwp.app.feature.accounts.form` ↔ `feature/accounts/form/`).
- Thêm chức năng mới = tạo thư mục mới, không nhét thêm file vào thư mục chức năng khác.
- Chức năng lớn dần thì tách tiếp thư mục con theo cùng nguyên tắc.

**Hướng phụ thuộc (một chiều):**
- Rust: `api → repo → core`, `api → logic → core`. `logic` không gọi `repo`. Tính năng này không dùng nội bộ của tính năng khác.
- Kotlin: `ui → feature → core`. `feature/X` không import `feature/Y` (chỉ qua `shell`). `core` không biết gì về Compose.

## 2. Quy tắc Rust

- **Tiền là `i64` (đồng)**, không bao giờ `f64`. Mọi phép tính tiền đi qua `core::money`.
- **Không `unwrap()` / `expect()` / `panic!`** trong code chạy thật. Dùng `?` và `AppError` (`thiserror`). Chỉ cho phép trong test.
- **Không SQL ghép chuỗi.** Luôn dùng tham số (`?1`, `params![]`).
- Thời gian lấy qua `core::clock` (đặt giờ giả khi test), lưu UTC mili-giây.
- Mỗi migration chạy trong transaction; có test chạy toàn bộ migration trên DB trong bộ nhớ.
- Hàm công khai có doc comment `///` nêu ý nghĩa và đơn vị (đồng, ms...).
- `cargo fmt` và `cargo clippy --all-targets -- -D warnings` phải sạch. Cấm `#[allow(...)]` nếu không ghi lý do ngay bên cạnh.
- Đặt tên: module/hàm `snake_case`, kiểu `PascalCase`, hằng `SCREAMING_SNAKE`. Một file một trách nhiệm, tránh quá ~300 dòng.
- **Rust không trả câu chữ cho người dùng**: chỉ trả loại lỗi (`AppException.NotFound`...), Kotlin dịch.

## 3. Quy tắc Kotlin / Compose

### 3.1 Tách khai báo (mỗi loại một chỗ)
- **`enum class`** nằm trong file riêng hoặc file cùng tên enum, không lẫn với composable (vd. `ThemeMode.kt`, `AppTab.kt`, `TimelineFilter.kt`).
- **Dữ liệu và trạng thái** (`data class`, `sealed interface` của UiState) nằm trong `XxxUiState.kt` / `XxxState.kt`, tách khỏi ViewModel và Screen.
- **Hằng số** có tên và có chú thích (không số/chuỗi "ma thuật" rải rác), đặt ở đầu file dùng nó hoặc trong `Dimens`, `Constants`.
- Mỗi tính năng gồm: `XxxUiState.kt` + `XxxViewModel.kt` + `XxxScreen.kt` (+ `XxxFormSheet.kt`...). Một composable công khai chính mỗi file.

### 3.2 Chống treo, giật
- **Mọi lệnh gọi Rust đi qua `CoreGateway`** (chạy `Dispatchers.IO`), không bao giờ trên luồng giao diện.
- ViewModel dùng `StateFlow` + `mapLatest` để huỷ lần tải cũ khi có lần mới; `stateIn(WhileSubscribed(5000))`; giữ dữ liệu cũ trên màn hình trong lúc tải để không nháy.
- ViewModel của tab sống cấp Activity: đổi tab không dựng lại, không tải lại.
- Danh sách dài dùng `LazyColumn` với `key` và `contentType` ổn định.
- Hoạt ảnh chỉ đổi `graphicsLayer`/`offset { }` (bước vẽ/bố trí), không đổi state gây compose lại cả cây.
- Ô tìm kiếm có `debounce`, không gọi DB theo từng phím.

### 3.3 Khác
- Tiền hiển thị qua `MoneyText` / `MoneyFormatter` (ICU theo ngôn ngữ), không tự ghép dấu.
- Màu, cỡ chữ lấy từ `JwpTheme.colors` / `JwpTheme.type` / `Dimens`; không dùng màu cứng trong component.
- Kính (`glass`) chỉ cho lớp điều hướng nổi (thanh tiêu đề, thanh tab, nút +, bảng trượt). Nội dung giữ phẳng. Không xếp kính chồng kính.
- Thân thiện trợ năng: có `contentDescription`, vùng chạm tối thiểu 48dp, vai trò (`Role`) cho phần tử bấm được.

## 4. Đa ngôn ngữ

- Ngôn ngữ gốc là **tiếng Việt** (`values/strings.xml`), kèm **tiếng Anh** (`values-en/strings.xml`). Thêm ngôn ngữ: thêm `values-xx/strings.xml` + dòng trong `res/xml/locales_config.xml` + giá trị trong `AppLanguage`.
- **Không viết chữ cứng trong code giao diện**: luôn `stringResource(R.string.xxx)`.
- Có test `StringsParityTest`: mọi key phải có ở cả hai ngôn ngữ và cùng số tham số `%1$s`. Thiếu là test đỏ.
- Số nhiều/tham số dùng `%1$s`, `plurals`; không nối chuỗi tay.
- Ngày, số, tiền định dạng bằng ICU theo ngôn ngữ đang chọn (`DateFormatter`, `MoneyFormatter`).
- Tên do người dùng nhập (ví, danh mục tự tạo) giữ nguyên. Danh mục mặc định lưu bằng `key` rồi dịch khi hiển thị; không lưu chữ đã dịch vào DB.
- Đổi ngôn ngữ trong app dùng `LocaleManager` của hệ thống (Android 13+).

## 5. Test

- Logic thuần **bắt buộc có unit test**: Rust `#[cfg(test)]` cạnh code; Kotlin ở `android/app/src/test`.
- Repo Rust test trên SQLite `:memory:` đã chạy đủ migration.
- Sửa lỗi thì thêm test tái hiện lỗi trước.
- Mỗi phase xong phải có `docs/phases/phase-N-*/README.md` với bảng kịch bản `ID | Cho trước | Khi | Thì` để viết test tự động.

## 6. Git

- Commit theo dạng `loại(phạm-vi): mô tả`: `feat`, `fix`, `refactor`, `test`, `docs`, `chore`.
- Không commit: `rust/target`, `android/build`, `jniLibs`, `uniffi/` (tự sinh), file `.env`, file sao lưu dữ liệu cá nhân.
- Trước khi coi là xong: chạy mục 7 và phải xanh.

## 7. Lệnh kiểm tra

```powershell
# Rust
cd rust
cargo fmt --check
cargo clippy --all-targets -- -D warnings
cargo test

# Build lõi cho Android + sinh mã Kotlin (cần chạy lại sau khi sửa Rust)
.\scripts\build-rust.ps1            # hoặc -Abis arm64-v8a cho nhanh

# Android
cd android
.\gradlew.bat testDebugUnitTest     # test JVM (kể cả StringsParityTest)
.\gradlew.bat assembleDebug         # build APK
```

## 8. Bảo mật và riêng tư

- Dữ liệu chỉ nằm trên máy. Không thêm gọi mạng, analytics hay log dữ liệu tài chính ra ngoài.
- Manifest không xin quyền nào ngoài thứ thật sự cần (hiện không cần quyền nào).
- Không log số tiền, tên ví, ghi chú.
- `allowBackup=false`: dữ liệu không tự lên đám mây qua sao lưu của Android.
