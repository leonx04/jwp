# Kiểm thử

Mọi kịch bản nằm trong bảng `ID | Cho trước | Khi | Thì` ở README của từng phase
(`docs/phases/phase-N-*/README.md`). Đó là **nguồn sự thật**.

[`test-cases.csv`](test-cases.csv) là bản máy đọc được, sinh tự động từ các bảng đó:

```bash
python scripts/gen_test_cases.py          # ghi lại CSV sau khi thêm / sửa kịch bản
python scripts/gen_test_cases.py --check  # báo lỗi nếu CSV cũ (dùng ở CI)
```

## Cột của CSV
| Cột | Ý nghĩa |
|---|---|
| `id` | Mã kịch bản, vd `P5-03`. Không đổi mã khi đã có test trỏ tới. |
| `phase` | Thư mục phase chứa kịch bản. |
| `layer` | Lớp chạy (bảng dưới). Script đoán theo nội dung; sửa tay trong README nếu đoán sai bằng cách thêm `(máy)` vào cột "Cho trước" để ép về `ui`. |
| `given` / `when` / `then` | Nguyên văn ba cột của bảng. |
| `automation` | `todo` → chưa có test tự động; khi viết test thì đổi trạng thái trong bước nối sau (xem "Đặt tên test"). |

## Các lớp kiểm thử
| Lớp | Công cụ | Chạy ở đâu | Phạm vi |
|---|---|---|---|
| `static` | `cargo fmt --check`, `cargo clippy -- -D warnings`, tìm `unwrap(` | máy dev / CI | định dạng, lint, quy tắc mã |
| `rust` | `cargo test` (DB trong bộ nhớ) | máy dev / CI, không cần điện thoại | nghiệp vụ, SQL, parse tiền, nhập sao lưu |
| `jvm` | `gradlew :app:testDebugUnitTest` | máy dev / CI | chuỗi vi/en khớp nhau, gom nhóm ngày, khoảng thời gian |
| `ui` | Compose UI test (`androidTest`) hoặc làm tay trên máy thật | điện thoại | luồng người dùng, chuyển tab, hiệu năng |

Hiện có: Rust 117 test, Kotlin JVM 4 lớp test. Lớp `ui` chưa tự động; làm tay theo bảng khi cắm máy.

## Lệnh chạy
```bash
cd rust && cargo test                          # lớp rust
cd android && ./gradlew :app:testDebugUnitTest # lớp jvm
```

## Đặt tên test (để nối kịch bản ↔ test sau này)
- Rust: đặt tên hàm test mô tả hành vi (`duplicate_names_are_rejected_...`) và ghi mã kịch bản
  trong chú thích ngay trên test: `// P6-01`.
- Kotlin UI test (khi làm): tên `fun P5_03_editAmountUpdatesBalance()`, mỗi kịch bản `ui` một hàm.
- Nút / ô nhập cần `Modifier.testTag("<màn>.<phần tử>")` (vd `entry.amount`, `entry.save`) để UI test
  tìm được mà không phụ thuộc chữ vi/en.

## Quy tắc khi thêm tính năng
1. Viết kịch bản vào bảng của phase **trước hoặc cùng lúc** với code.
2. Chạy `python scripts/gen_test_cases.py`.
3. Phần nghiệp vụ phải có test Rust; phần giao diện ghi kịch bản `ui`.

## Việc làm sau (khi bật tự động hoá)
- [ ] Gắn mã kịch bản vào test Rust hiện có (chú thích `// Pn-xx`) và cho script đối chiếu, cột `automation` thành `rust` / `jvm`.
- [ ] Thêm `androidTest` + `ui-test-junit4`, thêm `testTag` cho các ô chính.
- [ ] Dữ liệu mẫu cố định để UI test chạy lặp lại được (ví, danh mục, giao dịch).
- [ ] CI: `cargo fmt/clippy/test`, `gradlew testDebugUnitTest`, `gen_test_cases.py --check`.
