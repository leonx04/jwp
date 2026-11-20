# Phase 1: Lõi dữ liệu

## Mục tiêu
Có nơi lưu dữ liệu trên máy (SQLite), có migration, có kiểu tiền chuẩn, có lỗi và đồng hồ dùng chung.

## Đã làm
- **SQLite** qua `rusqlite` (bản `bundled`, không phụ thuộc thư viện hệ thống). Bật `foreign_keys`, `journal_mode = WAL`.
- **Migration** theo `PRAGMA user_version`; mỗi migration chạy trong một transaction; từ chối mở DB mới hơn app.
- **Tiền** là `i64` đồng. `parse_amount` đọc `1500000`, `1.500.000`, `1,500,000`, `50k`, `1,5tr`, `2tr5`, `1.2 tỷ`. `parse_signed_amount` cho phép dấu `-` (số dư ban đầu thẻ tín dụng). Chặn tràn số và giá trị > 1.000 tỷ.
- **Lỗi** `AppError` (Database, NotFound, InvalidInput, Internal) chuyển sang Kotlin thành `AppException.*`.
- **Đồng hồ** `Clock` (thay được khi test), thời gian lưu là UTC mili-giây.
- **Cài đặt** khoá-giá trị (`app_settings`) có `updated_at`.

## File chính
- `rust/src/core/`: `db.rs`, `money.rs`, `error.rs`, `clock.rs`, `state.rs`, `validate.rs`, `sql_enum.rs`
- `rust/src/features/settings/repo.rs`
- `rust/migrations/0001_init.sql`

## API (Kotlin, qua UniFFI)
- `JwpCore.open(dbPath)`, `getSetting(key)`, `setSetting(key, value)`
- `parseAmount(input)`, `parseAmountSigned(input)`

## Test hiện có (Rust, `cargo test`)
| Nơi | Kiểm cái gì |
|---|---|
| `core::money` | các dạng gõ số tiền, từ chối đầu vào sai, vượt tối đa, cộng tràn số, dấu âm |
| `core::db` | migration chạy và đặt phiên bản, chạy lại không đổi gì, từ chối DB mới hơn |
| `core::error` | mã lỗi ổn định, thông điệp chẩn đoán còn chi tiết |
| `core::clock` | đồng hồ cố định, đồng hồ hệ thống hợp lý |
| `core::validate` | cắt khoảng trắng, đếm theo ký tự, màu `#RRGGBB` |
| `core::flow` | enum lưu dạng chữ vào SQLite và đọc lại đúng |
| `features::settings::repo` | đặt/đọc/ghi đè, giới hạn độ dài, tên khoá có ký tự SQL vẫn là dữ liệu |

## Kịch bản kiểm thử tự động
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P1-01 | DB mới | mở app lần đầu | `user_version` bằng số migration, bảng `app_settings` tồn tại |
| P1-02 | DB đã migrate | mở app lần hai | không lỗi, không đổi dữ liệu |
| P1-03 | DB có `user_version` lớn hơn app | mở app | trả lỗi, không sửa DB |
| P1-04 | Chuỗi `1,5tr` | `parseAmount` | `1_500_000` |
| P1-05 | Chuỗi `50k` | `parseAmount` | `50_000` |
| P1-06 | Chuỗi `-5` | `parseAmount` | `AppException.InvalidInput` |
| P1-07 | Chuỗi `-1,5tr` | `parseAmountSigned` | `-1_500_000` |
| P1-08 | Chưa đặt `theme` | `getSetting("theme")` | `null` |
| P1-09 | Đã `setSetting("theme","dark")` | `getSetting("theme")` | `"dark"` |

## Chưa làm / hạn chế
- Chưa có mã hoá file DB.
