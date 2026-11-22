# Tài liệu theo phase

Mỗi phase có một thư mục `phase-N-tên/` gồm `README.md` ghi rõ:

1. **Mục tiêu** và **đã làm gì**
2. **File chính** (để biết sửa ở đâu)
3. **API** mà phase đưa ra (Rust → Kotlin)
4. **Test hiện có** (tên, nằm ở đâu, kiểm cái gì)
5. **Kịch bản kiểm thử tự động**: bảng `ID | Cho trước | Khi | Thì`. Đây là đầu vào để viết test tự động (unit, instrumented, UI). ID ổn định, không đổi số khi thêm kịch bản mới.
6. **Chưa làm / hạn chế**

## Danh sách

| Phase | Thư mục | Trạng thái |
|---|---|---|
| 0 | [phase-0-foundation](phase-0-foundation/README.md) | xong |
| 1 | [phase-1-core-data](phase-1-core-data/README.md) | xong |
| 2 | [phase-2-wallets-transactions](phase-2-wallets-transactions/README.md) | xong |
| 3 | [phase-3-transfers](phase-3-transfers/README.md) | xong |
| 4 | [phase-4-native-android](phase-4-native-android/README.md) | xong |
| 5 | [phase-5-complete-crud](phase-5-complete-crud/README.md) | xong (build + test; chưa kiểm trên máy thật) |
| 5b | [phase-5b-icons-category-order](phase-5b-icons-category-order/README.md) | xong (build + test; ví đã kiểm trên máy thật) |
| 6 | [phase-6-tags-search-suggest](phase-6-tags-search-suggest/README.md) | xong (build + test; chưa kiểm trên máy thật) |
| 12 | [phase-12-personalization](phase-12-personalization/README.md) | đang làm: màu chủ đạo, thông báo, hồ sơ cài đặt, khoá app, lọc giao dịch, ảnh ví, cần chi đến kỳ lương đã viết và build được; chưa kiểm trên máy. Chưa có onboarding, widget |
| 11 | [phase-11-goals-salary-tet-fuel](phase-11-goals-salary-tet-fuel/README.md) | lõi Rust xong và có test; giao diện Kotlin mới viết, chưa build |
| 10 | [phase-10-backup-export-import](phase-10-backup-export-import/README.md) | lõi Rust xong và có test; giao diện Kotlin mới viết, chưa build |
| 9 | [phase-9-debts-loans-checks](phase-9-debts-loans-checks/README.md) | lõi Rust xong và có test; giao diện Kotlin mới viết, chưa build |
| 8 | [phase-8-schedules-forecast](phase-8-schedules-forecast/README.md) | xong (build + test; đã kiểm trên máy thật: lịch, thanh toán kỳ, thẻ hôm nay còn được chi, nhập tiền, tiền tệ; thông báo nền chưa kiểm) |
| 7 | [phase-7-budgets-stats](phase-7-budgets-stats/README.md) | xong một phần (build + test; chưa có báo cáo, Sankey, Wrapped) |

Kịch bản gom thành CSV để chạy tự động: xem [docs/testing](../testing/README.md).

## Quy ước khi thêm phase mới

- Tạo thư mục ngay khi **kết thúc** phase, trước lúc commit phase đó.
- Mỗi tính năng người dùng thấy được phải có ít nhất một kịch bản trong bảng.
- Khi sửa hành vi của phase cũ, cập nhật kịch bản tương ứng ở phase đó (không viết lại lịch sử).
- Cách chạy toàn bộ test: xem mục "Chạy test" trong [docs/CONVENTIONS.md](../CONVENTIONS.md).
