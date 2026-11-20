# JWP-Rust — Quản lý chi tiêu (Tauri 2 + Rust + React)

Local-first: mọi dữ liệu nằm trên máy (SQLite), không có server.
Tham khảo tính năng từ app JWP (Expo) ở `../JWP`, viết lại logic bằng Rust.

## Kiến trúc
- `src-tauri/` — lõi Rust: tiền, DB (rusqlite + migration), nghiệp vụ, `#[tauri::command]`.
- `src/` — giao diện React + TypeScript, gọi Rust qua `invoke`.
- Tiền là số nguyên (đồng, `i64`). Hiển thị `1.500.000 ₫`.
- Logic thuần nằm trong module Rust riêng, có unit test; command chỉ là lớp mỏng.
- Thư mục build của Cargo đặt ở ổ C: (`.cargo/config.toml`) vì ổ E: ít chỗ.

## Phase
| # | Phase | Kết quả kiểm tra được |
|---|---|---|
| 0 ✅ | Nền tảng: khung Tauri, `cargo test`, kiểm tra tự động (target Android dời sang Phase 10; chạy `tauri dev` kiểm ở Phase 4) | `npm run check` xanh |
| 1 ✅ | Lõi dữ liệu: SQLite, migration, định dạng tiền VND | test money + migration |
| 2 ✅ | Ví, danh mục, giao dịch thu/chi (CRUD) + số dư | test số dư |
| 3 ✅ | Chuyển tiền giữa ví, phí, điều chỉnh số dư | test chuyển ví |
| 4 | UI chính: Hôm nay / Giao dịch / Ví, theme sáng-tối, ẩn số dư | chạy trên desktop |
| 5 | Tag, tìm kiếm, lọc, gợi ý theo lịch sử | test gợi ý |
| 6 | Ngân sách, thống kê, biểu đồ | test tổng hợp theo kỳ |
| 7 | Lịch thu/chi định kỳ + dự báo dòng tiền | test lặp lịch |
| 8 | Sổ nợ | test trả từng phần |
| 9 | Sao lưu JSON/CSV, import Ivy Wallet | test round-trip |
| 10 | Android: APK, khoá app, thông báo | chạy trên máy ảo/Huawei |

Mỗi phase kết thúc bằng: `cargo test`, `cargo clippy`, `npm run build`, rồi commit.
