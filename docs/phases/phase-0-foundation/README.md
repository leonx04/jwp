# Phase 0: Nền tảng dự án

## Mục tiêu
Dựng khung dự án, quy tắc code và công cụ kiểm tra để các phase sau làm đúng chuẩn từ đầu.

## Đã làm
- Khung dự án ban đầu (lúc đó dùng Tauri + React; xem ghi chú ở Phase 4: giao diện đã chuyển sang Kotlin Compose, lõi Rust giữ nguyên).
- Quy tắc code và cấu trúc thư mục: [docs/CONVENTIONS.md](../../CONVENTIONS.md).
- Kế hoạch theo phase: [docs/PLAN.md](../../PLAN.md).
- Cấu hình bắt buộc cho Rust: `rustfmt.toml`, clippy (cấm `unwrap`/`expect`/`panic` ngoài test, `unsafe_code = deny`).
- Đa ngôn ngữ vi/en từ đầu (nay nằm ở `android/app/src/main/res/values*/strings.xml`).
- Danh tính git riêng cho dự án (`leonx04`), không dùng chung với tài khoản công ty.

## File chính
- `docs/CONVENTIONS.md`, `docs/PLAN.md`, `AGENTS.md`
- `rust/Cargo.toml` (lints), `rustfmt.toml`

## Test hiện có
Không có test nghiệp vụ. Phase này chỉ có cấu hình kiểm tra: `cargo fmt --check`, `cargo clippy -- -D warnings`.

## Kịch bản kiểm thử tự động
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P0-01 | Mã nguồn Rust | chạy `cargo fmt --check` | không có khác biệt định dạng |
| P0-02 | Mã nguồn Rust | chạy `cargo clippy --all-targets -- -D warnings` | không có cảnh báo |
| P0-03 | Mã nguồn Rust (không tính test) | tìm `unwrap(`, `expect(`, `panic!(` | không có chỗ nào |

## Chưa làm / hạn chế
- Chưa có CI. Kiểm tra chạy tay bằng lệnh trong CONVENTIONS.
