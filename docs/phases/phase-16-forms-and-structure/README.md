# Phase 16: Form đồng bộ, nhập mục tiêu, gọn mã

Gom các việc làm sau Phase 15 khi chưa có máy để chạy thử. Mọi thay đổi đã qua test và lint, chưa xem trên máy.

## Đã làm

| Thay đổi | Ở đâu |
|---|---|
| Form Ví, Mục tiêu, Ngân sách, Danh mục dùng cùng khuôn: nút Lưu cố định ở đáy, `ChoiceField`, `SwitchRow`, phần màu và biểu tượng gập lại | `feature/*/form/*FormSheet.kt`, chuỗi `form_appearance` |
| Màn Phân tích: tháng và tổng kết lên trước, các liên kết báo cáo xuống sau | `StatsScreen.kt` |
| Nhập mục tiêu từ file sao lưu app JWP cũ (ví gắn, số đã góp, hạn, màu, biểu tượng; nhập lại không nhân đôi) | `backup/logic.rs::plan_goals`, `backup/repo.rs`, `ImportReport.goals_added` |
| Tách `AppShell.kt` (558 → 289 dòng) | `ShellTabs.kt`, `ShellRoutes.kt`, `ShellSheets.kt` |
| Tách `SettingsScreen.kt`: hàng cài đặt chung và nhóm thông báo | `SettingsRows.kt`, `NotificationSettings.kt` |
| Màn Sao lưu: gom hộp chọn file và nút lặp | `rememberOpenTextLauncher`, `rememberSaveLauncher`, `TonalButton` |
| Tách `api.rs` (1127 dòng) theo nhóm tính năng; giao diện Kotlin sinh ra không đổi | `rust/src/api/{ledger,planning,lending,insights,system}.rs` |
| Nhập sao lưu: hàm `apply` 430 dòng thành `Importer` với mỗi bước một hàm | `backup/repo.rs` |
| `attempt { }` thay try/catch lặp lại (31 chỗ, vẫn ném lại huỷ coroutine) | `core/error/Attempt.kt` |
| `ChipRow` dùng chung cho hàng chip chọn một | `ui/components/form/FormKit.kt` |
| Cài đặt có lối vào Sổ nợ và Mục tiêu (nhảy sang tab Ví đúng chế độ); biểu tượng Cài đặt đổi sang thanh trượt | `WalletMode`, `ShellActions.showWalletTab`, `JwpIcon.SETTINGS` |

## Quy ước

- Thêm hàm cho Kotlin gọi: đặt vào đúng file nhóm trong `rust/src/api/`; nhóm mới thì khai báo `mod` ở `api/mod.rs`.
- Mục tiêu nhập từ app cũ: tên rỗng hoặc số tiền ≤ 0 thì bỏ qua và tính vào `skipped_invalid`; ví hoặc hạn sai chỉ bỏ phần đó.

## Giới hạn

- Chưa kiểm trên máy: các form, màn Phân tích, màn Sao lưu, màn Cài đặt, báo cáo nhập mục tiêu.
- Chưa dời ngày lương khi rơi vào cuối tuần; khoản lương trong lịch đã theo quy tắc cuối tuần của lịch đó.
