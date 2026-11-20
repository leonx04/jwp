# JWP-Rust

App quản lý chi tiêu cá nhân cho Android: giao diện **Kotlin + Jetpack Compose** (kính liquid glass),
lõi **Rust** (SQLite, nghiệp vụ) nối qua **UniFFI**. Local-first, không server.

- Kế hoạch theo phase: `docs/PLAN.md`; tài liệu từng phase đã làm: `docs/phases/`
- **Quy tắc code và cấu trúc thư mục: `docs/CONVENTIONS.md`, bắt buộc tuân theo.**
- Tiền là `i64` đồng (Kotlin `Long`), không dùng số thực. Không `unwrap()` ngoài test.
- Mọi chuỗi giao diện đi qua string resource (vi mặc định, en), không viết chữ cứng trong code.
- Gọi lõi Rust chỉ qua `CoreGateway` (luồng nền), không bao giờ trên luồng giao diện.
- Sau khi sửa Rust: chạy `scripts/build-rust.ps1` để build lại `.so` và mã Kotlin tự sinh.
- Xong một phase: tạo `docs/phases/phase-N-tên/README.md` (xem `docs/phases/README.md`).
