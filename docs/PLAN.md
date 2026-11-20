# JWP-Rust: Quản lý chi tiêu (Kotlin Compose + lõi Rust)

Local-first: mọi dữ liệu nằm trên máy (SQLite), không có server.
Tham khảo tính năng từ app JWP (Expo) ở `../JWP`, viết lại logic bằng Rust.

## Kiến trúc
- **Lõi Rust** (`rust/`): SQLite, nghiệp vụ, tiền (`i64` đồng). Đóng gói thành `.so` cho Android.
- **UniFFI**: sinh mã Kotlin từ lõi Rust, gọi qua JNA.
- **Giao diện** (`android/`): Kotlin + Jetpack Compose, kính liquid glass (thư viện Backdrop), Be Vietnam Pro.
- Đa ngôn ngữ vi/en bằng string resource + `LocaleManager`.
- Chi tiết quy tắc: [CONVENTIONS.md](CONVENTIONS.md). Tài liệu từng phase đã làm: [phases/](phases/README.md).

## Lịch sử chọn hướng
Ban đầu làm bằng Tauri (giao diện web trong WebView). Phase 0–3 (lõi Rust) xong trên hướng đó.
Đã chuyển sang **Kotlin Compose native + lõi Rust** vì cần độ mượt, nhẹ và kính trong suốt thật trên Android
(máy dùng: Honor Magic 5 Pro). Lõi Rust giữ nguyên; chỉ lớp giao diện làm lại.

## Phase
| # | Phase | Kết quả kiểm tra được |
|---|---|---|
| 0 ✅ | Nền tảng, quy tắc code, kiểm tra tự động | fmt + clippy sạch |
| 1 ✅ | Lõi dữ liệu: SQLite, migration, tiền VND | test money + migration |
| 2 ✅ | Ví, danh mục, giao dịch thu/chi + số dư | test số dư, lọc, tìm kiếm |
| 3 ✅ | Chuyển tiền giữa ví, phí, điều chỉnh số dư, tóm tắt thu/chi | test chuyển ví |
| 4 ✅ | **Native Android**: UniFFI, khung Compose, chủ đề sáng/tối/AMOLED, kính, màn Hôm nay + Giao dịch + Ví + Cài đặt, thêm ví/giao dịch, vi/en | build APK, test JVM (đã xong); chạy trên máy thật (chưa) |
| 5 ✅ | Sửa/xoá giao dịch, chuyển tiền và điều chỉnh số dư trên UI; chọn ngày giờ; ví chi tiết | kịch bản UI |
| 6 | Tag, tìm kiếm nâng cao, gợi ý theo lịch sử | test gợi ý |
| 7 | Ngân sách, thống kê, biểu đồ | test tổng hợp theo kỳ |
| 8 | Lịch thu/chi định kỳ + dự báo dòng tiền | test lặp lịch |
| 9 | Sổ nợ | test trả từng phần |
| 10 | Sao lưu JSON/CSV, import Ivy Wallet | test round-trip |
| 11 | Khoá app (vân tay/PIN), thông báo nhắc, widget | chạy trên máy thật |

Mỗi phase kết thúc bằng: test Rust + test JVM xanh, build APK được, tạo `docs/phases/phase-N-*`, rồi commit.
