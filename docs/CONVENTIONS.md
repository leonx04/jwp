# Quy tắc code — JWP-Rust

## 1. Cấu trúc thư mục

Chia theo **tính năng** (feature), mỗi tính năng tự chứa đủ các tầng. Phần dùng chung nằm ở `core/` (Rust) và `lib/`, `components/` (React).

```
JWP-Rust/
├── docs/                      # PLAN.md, CONVENTIONS.md, quyết định kiến trúc
├── src/                       # Giao diện React + TypeScript
│   ├── app/                   # Khởi tạo: providers, router, layout gốc
│   ├── features/<tên>/        # Mỗi tính năng một thư mục
│   │   ├── components/        # Component riêng của tính năng
│   │   ├── hooks/             # Hook riêng
│   │   ├── api.ts             # DUY NHẤT nơi gọi invoke() cho tính năng này
│   │   ├── types.ts           # Kiểu dữ liệu khớp với Rust
│   │   └── index.ts           # Export công khai của tính năng
│   ├── components/ui/         # Component dùng chung (Button, Card, AmountText...)
│   ├── i18n/                  # Đa ngôn ngữ: index.ts, resources.ts, locales/<mã>/<namespace>.json
│   ├── lib/                   # Hàm thuần dùng chung (format tiền, ngày), có test
│   ├── theme/                 # Màu, token, sáng/tối/AMOLED
│   └── main.tsx
└── src-tauri/                 # Lõi Rust
    ├── migrations/            # SQL đánh số: 0001_init.sql ... KHÔNG sửa file đã phát hành
    └── src/
        ├── main.rs            # Chỉ gọi lib::run()
        ├── lib.rs             # Dựng app, đăng ký command
        ├── core/              # Dùng chung: error.rs, money.rs, db.rs, clock.rs
        └── features/<tên>/    # accounts, transactions, budgets, debts, ...
            ├── mod.rs         # Export công khai
            ├── model.rs       # Struct dữ liệu (serde)
            ├── logic.rs       # Nghiệp vụ THUẦN: không đọc DB, không IO, dễ test
            ├── repo.rs        # Câu lệnh SQL
            └── commands.rs    # #[tauri::command] — lớp mỏng, chỉ gọi repo/logic
```

**Hướng phụ thuộc (một chiều):** `commands → repo → core`, `commands → logic → core`. `logic` không gọi `repo`. Tính năng này không `use` nội bộ của tính năng khác, chỉ dùng thứ được `mod.rs` export.

## 2. Quy tắc Rust

- **Tiền là `i64` (đồng)**, không bao giờ `f64`. Mọi phép tính tiền đi qua `core::money`.
- **Không `unwrap()` / `expect()` / `panic!`** trong code chạy thật. Dùng `?` và `AppError` (`thiserror`). Chỉ cho phép trong test.
- Command trả `Result<T, AppError>`; `AppError` serialize thành `{ code, message }` để UI hiển thị.
- **Không SQL ghép chuỗi.** Luôn dùng tham số (`?1`, `params![]`).
- Thời gian lấy qua `core::clock` (để test đặt giờ giả), lưu UTC dạng epoch mili-giây, hiển thị đổi sang giờ Việt Nam ở UI.
- Mỗi migration chạy trong transaction; có test chạy toàn bộ migration trên DB trong bộ nhớ.
- Hàm công khai có doc comment `///` nêu rõ ý nghĩa và đơn vị (đồng, ms...).
- `cargo fmt` và `cargo clippy -- -D warnings` phải sạch. Cấm `#[allow(...)]` nếu không ghi lý do ngay bên cạnh.
- Đặt tên: module/hàm `snake_case`, kiểu `PascalCase`, hằng `SCREAMING_SNAKE`. Một file một trách nhiệm, tránh quá ~300 dòng.

## 3. Quy tắc TypeScript / React

- `strict: true`, **cấm `any`**; dữ liệu từ Rust có kiểu rõ ràng trong `types.ts`.
- **Chỉ `api.ts` được gọi `invoke()`.** Component và hook gọi hàm trong `api.ts`, không gọi `invoke` trực tiếp.
- Component là function component + hook, một component chính mỗi file, tên file = tên component (`PascalCase.tsx`); hook bắt đầu bằng `use`.
- Tiền luôn hiển thị qua `lib/money` (`1.500.000 ₫`), không tự nối chuỗi.
- Không đặt logic nghiệp vụ trong component: logic tính toán nằm ở Rust (`logic.rs`) hoặc `lib/`.
- **Không viết chữ cứng trong JSX.** Mọi chuỗi hiển thị lấy qua `t('namespace.key')` (react-i18next). Key có kiểm tra kiểu, gõ sai là lỗi biên dịch.
- Prettier định dạng; không import vòng; import từ `index.ts` của tính năng, không đào vào file bên trong.

## 3b. Đa ngôn ngữ (i18n)

- Ngôn ngữ gốc là **tiếng Việt (`vi`)**, có sẵn **tiếng Anh (`en`)**. Mặc định theo ngôn ngữ hệ thống, không hỗ trợ thì dùng `vi`; lựa chọn của người dùng được ghi nhớ.
- File dịch: `src/i18n/locales/<mã>/<namespace>.json`. Mỗi tính năng có namespace riêng (`accounts`, `budgets`...), đăng ký trong `resources.ts`. Key dạng lồng, đặt theo ý nghĩa (`action.save`), không đặt theo câu chữ.
- Thêm ngôn ngữ: tạo thư mục `locales/<mã>/` đủ file + thêm vào `SUPPORTED_LANGUAGES`. `npm run check:i18n` báo lỗi nếu thiếu/thừa file hay key so với `vi`.
- Số nhiều và biến chèn dùng tính năng của i18next (`{{count}}`, `_one`/`_other`), **không nối chuỗi tay**.
- **Rust không trả câu chữ cho người dùng.** `AppError` chỉ trả `code` ổn định (`not_found`, `invalid_input`...), UI dịch qua namespace `errors`. Thêm lỗi mới = thêm code + thêm key ở mọi ngôn ngữ.
- Ngày, số, tiền định dạng bằng `Intl` theo ngôn ngữ đang chọn, qua `lib/` (không tự ghép dấu chấm/phẩy). Kiểu lưu trữ không đổi theo ngôn ngữ: tiền luôn `i64` đồng, thời gian luôn UTC ms.
- Tên dữ liệu do người dùng nhập (ví, danh mục) giữ nguyên, không dịch. Danh mục/ví mặc định lưu bằng **mã** (`key`) rồi dịch khi hiển thị, không lưu chữ đã dịch vào DB.

## 4. Test

- Logic thuần (`logic.rs`, `core/money.rs`, `lib/`) **bắt buộc có unit test**, test nằm cạnh code (`#[cfg(test)]` / `*.test.ts`).
- Repo test trên SQLite `:memory:` đã chạy đủ migration.
- Sửa lỗi thì thêm test tái hiện lỗi trước.

## 5. Git

- Một phase / một thay đổi lớn = một nhánh hoặc một nhóm commit nhỏ, có nghĩa.
- Commit theo dạng `loại(phạm-vi): mô tả` — `feat`, `fix`, `refactor`, `test`, `docs`, `chore`. Ví dụ: `feat(accounts): thêm ví và số dư`.
- Không commit: `node_modules`, `target`, `dist`, file `.env`, file sao lưu dữ liệu cá nhân (`*.jwp.json`, `IvyWalletBackup_*`).
- Trước khi coi là xong: `npm run check` (xem mục 6) phải xanh.

## 6. Lệnh kiểm tra

```bash
npm run check        # fmt + clippy + cargo test + i18n + tsc + prettier --check
npm run tauri dev    # chạy desktop
```

## 7. Bảo mật & riêng tư

- Dữ liệu chỉ nằm trên máy. Không thêm gọi mạng, analytics hay log dữ liệu tài chính ra ngoài.
- Tauri capabilities: chỉ bật quyền thật sự cần (theo nguyên tắc tối thiểu).
- Không log số tiền, tên ví, ghi chú ở mức `info` trở lên.
