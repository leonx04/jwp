//! Công cụ sinh mã Kotlin từ thư viện đã biên dịch (xem scripts/build-rust.ps1).

fn main() {
    uniffi::uniffi_bindgen_main();
}
