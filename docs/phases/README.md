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
| 13 | [phase-13-receipt-ask](phase-13-receipt-ask/README.md) | lõi Rust có test; giao diện build được, chưa kiểm trên máy |
| 16 | [phase-16-forms-and-structure](phase-16-forms-and-structure/README.md) | form đồng bộ, nhập mục tiêu từ app cũ, tách file lớn: test và lint qua, chưa kiểm trên máy |
| 17 | [phase-17-everyday-extras](phase-17-everyday-extras/README.md) | vuốt giao dịch, biểu đồ 7 ngày, sức khoẻ tài chính, chia hoá đơn, ảnh đính kèm, ô Cài đặt nhanh: test và lint qua, chưa kiểm trên máy |
| 15 | [phase-15-payday-clarity](phase-15-payday-clarity/README.md) | một ngày lương cho Hôm nay và Kỳ lương, đếm ngày đến lương: có test Rust, chưa kiểm trên máy |
| 14 | [phase-14-habits-paycycle](phase-14-habits-paycycle/README.md) | lõi Rust có test; giao diện build được, chưa kiểm trên máy |
| 12 | [phase-12-personalization](phase-12-personalization/README.md) | màu chủ đạo, thông báo, hồ sơ, khoá app, lọc giao dịch, ảnh ví, onboarding, widget: build được; lọc giao dịch và màu đã kiểm trên máy, còn lại chưa |
| 11 | [phase-11-goals-salary-tet-fuel](phase-11-goals-salary-tet-fuel/README.md) | xong; thêm thống kê đổ xăng và hiệu ứng ăn mừng (Phase 12 bổ sung); build được, chưa kiểm trên máy |
| 10 | [phase-10-backup-export-import](phase-10-backup-export-import/README.md) | xong (nhập từ app cũ đã kiểm trên máy với dữ liệu thật); chưa có khôi phục kiểu gộp, chưa nhập ngân sách / lịch từ Ivy |
| 9 | [phase-9-debts-loans-checks](phase-9-debts-loans-checks/README.md) | xong; sổ nợ đã kiểm trên máy; trả góp, gợi ý nợ, kỳ thanh toán thẻ build được, chưa kiểm trên máy |
| 8 | [phase-8-schedules-forecast](phase-8-schedules-forecast/README.md) | xong (build + test; đã kiểm trên máy thật: lịch, thanh toán kỳ, thẻ hôm nay còn được chi, nhập tiền, tiền tệ; thông báo nền chưa kiểm) |
| 7 | [phase-7-budgets-stats](phase-7-budgets-stats/README.md) | xong; báo cáo tháng, Sankey, Wrapped, cảnh báo ngân sách build được, chưa kiểm trên máy |

Kịch bản gom thành CSV để chạy tự động: xem [docs/testing](../testing/README.md).

## Quy ước khi thêm phase mới

- Tạo thư mục ngay khi **kết thúc** phase, trước lúc commit phase đó.
- Mỗi tính năng người dùng thấy được phải có ít nhất một kịch bản trong bảng.
- Khi sửa hành vi của phase cũ, cập nhật kịch bản tương ứng ở phase đó (không viết lại lịch sử).
- Cách chạy toàn bộ test: xem mục "Chạy test" trong [docs/CONVENTIONS.md](../CONVENTIONS.md).
