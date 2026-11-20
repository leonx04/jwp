# JWP-Rust

App quản lý chi tiêu cá nhân cho Android. Giao diện Kotlin + Jetpack Compose (kính liquid glass), lõi Rust (SQLite) nối qua UniFFI. Dữ liệu nằm trên máy, không cần server.

## Yêu cầu
- Rust (rustup) + target Android: `rustup target add aarch64-linux-android x86_64-linux-android`
- `cargo install cargo-ndk`
- Android SDK (biến `ANDROID_HOME`), NDK, JDK 17+
- Android 13 trở lên (kính khúc xạ dùng AGSL)

## Build và chạy
```powershell
.\scripts\build-rust.ps1                 # build lõi Rust cho Android + sinh mã Kotlin
cd android
.\gradlew.bat assembleDebug              # APK ở app\build\outputs\apk\debug
.\gradlew.bat installDebug               # cài lên máy đang cắm cáp (bật gỡ lỗi USB)
```

## Kiểm tra
```powershell
cd rust; cargo test; cargo clippy --all-targets -- -D warnings
cd ..\android; .\gradlew.bat testDebugUnitTest
```

## Tài liệu
- [Kế hoạch theo phase](docs/PLAN.md)
- [Quy tắc code](docs/CONVENTIONS.md)
- [Tài liệu từng phase đã làm](docs/phases/README.md)
