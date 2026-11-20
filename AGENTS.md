# JWP-Rust

App quản lý chi tiêu cá nhân: Tauri 2 + Rust (lõi, SQLite) + React/TypeScript (UI). Local-first, không server.

- Kế hoạch theo phase: `docs/PLAN.md`
- **Quy tắc code và cấu trúc thư mục: `docs/CONVENTIONS.md` — bắt buộc tuân theo.**
- Tiền là `i64` đồng, không dùng số thực. Không `unwrap()` ngoài test.
- Chạy `npm run check` trước khi coi một việc là xong.
