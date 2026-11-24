# Phase 10: Sao lưu, khôi phục, xuất CSV, nhập từ app cũ và Ivy Wallet

> Trạng thái: **lõi Rust đã test (287 test)**; giao diện Kotlin **mới viết, chưa build và chưa chạy trên máy** (theo yêu cầu "chưa cần build").

## Mục tiêu
Dữ liệu không bị mất và không bị nhốt: sao lưu / khôi phục toàn bộ, xuất bảng tính, chuyển từ app JWP cũ và Ivy Wallet sang.

## Đã làm
**Lõi Rust**
- `features/snapshot`: xuất **toàn bộ dữ liệu** (15 bảng) thành một file JSON (`"app":"JWP-Rust"`, kèm phiên bản DB). Xem trước (số dòng từng bảng). Khôi phục **thay thế** toàn bộ dữ liệu trong một giao dịch SQL: lỗi giữa chừng thì dữ liệu cũ còn nguyên. Từ chối file của app khác hoặc phiên bản DB mới hơn; bảng lạ bị bỏ qua; tên cột lạ (kể cả cố chèn SQL) bị bỏ qua vì chỉ nhận cột có thật trong bảng.
- `features/export`: CSV giao dịch và chuyển tiền trong một khoảng thời gian (giờ Việt Nam), có nhãn, danh mục đã dịch, quote theo RFC 4180, **chống chèn công thức** (ô bắt đầu bằng `= + - @` được thêm `'`).
- `features/ivy`: nhập bản sao lưu Ivy Wallet — ví (màu, "không tính vào tổng"), danh mục (tách theo thu/chi khi dùng cho cả hai), giao dịch, chuyển tiền, nhãn và liên kết nhãn, khoản vay → sổ nợ (giao dịch của khoản vay không tính vào thống kê). Nhập lại cùng file không nhân đôi (nhận ra theo mã Ivy). Ngân sách và lịch định kỳ của Ivy chỉ được đếm, chưa nhập.

**Giao diện (Kotlin, chưa build)**
- Cài đặt → Công cụ → **Sao lưu và dữ liệu** (`feature/backup`): sao lưu ngay (chọn nơi lưu bằng hộp chọn file của hệ thống), khôi phục từ file (xem trước + cảnh báo + nút xác nhận), xuất CSV (tháng này / 3 tháng / năm nay / tất cả), nhập từ app JWP cũ, nhập từ Ivy (đọc được `.zip`, UTF-8 và UTF-16).
- **Tự động sao lưu** mỗi ngày bằng WorkManager vào thư mục người dùng chọn (quyền ghi giữ qua các lần khởi động), giữ 7 bản gần nhất; chỉ xoá file có tiền tố `jwp-backup-`.

## Chưa làm
Khôi phục kiểu **gộp** (chỉ thêm phần chưa có), nhắc bật sao lưu tự động ở màn Hôm nay, chia sẻ file CSV qua menu chia sẻ, nhập ngân sách / lịch định kỳ từ Ivy và app cũ.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P10-01 | DB có dữ liệu ở mọi bảng chính | xuất rồi khôi phục vào DB trống | dữ liệu xuất lại giống hệt (trừ thời điểm xuất) |
| P10-02 | DB đang có dữ liệu khác | khôi phục | dữ liệu cũ bị thay thế; không vi phạm khoá ngoại; liên kết nhãn còn nguyên |
| P10-03 | Vừa khôi phục | thêm ví mới | mã mới nối tiếp, không đụng mã cũ |
| P10-04 | File sao lưu | xem trước | đúng số dòng từng bảng, DB không đổi |
| P10-05 | File có giao dịch trỏ tới ví không tồn tại | khôi phục | lỗi, dữ liệu cũ còn nguyên |
| P10-06 | File có bảng lạ, cột lạ chứa mã SQL | khôi phục | bỏ qua bảng/cột lạ, không chạy mã SQL |
| P10-07 | File của app cũ (`"app":"JWP"`), phiên bản mới hơn, JSON hỏng, ô lồng nhau | khôi phục | `InvalidInput` |
| P10-08 | Tên ví có tiếng Việt, ký tự đặc biệt, emoji | xuất rồi khôi phục | giữ nguyên |
| P10-09 | Giao dịch, chuyển tiền (có phí), nhãn | xuất CSV | có tiêu đề, sắp theo thời gian, ngày giờ giờ Việt Nam, danh mục đã dịch, nhãn nối bằng `;` |
| P10-10 | Tiêu đề có dấu phẩy, nháy kép, xuống dòng, bắt đầu bằng `=` | xuất CSV | quote đúng; ô giống công thức được thêm `'` |
| P10-11 | Khoảng thời gian không có giao dịch | xuất CSV | chỉ có dòng tiêu đề |
| P10-12 | File Ivy mẫu (ví, danh mục, nhãn, giao dịch, chuyển tiền, khoản vay) | nhập | đếm đúng từng loại; bỏ bản ghi đã xoá, khoản "sắp tới", dòng không hợp lệ; đếm ngân sách / lịch định kỳ bị bỏ |
| P10-13 | Màu số nguyên kiểu Android `-49056` | nhập | `#ff4060` |
| P10-14 | Ví Ivy "không tính vào số dư" | nhập | `include_in_total = 0` |
| P10-15 | Danh mục Ivy dùng cho cả thu và chi | nhập | tách thành hai danh mục |
| P10-16 | Giao dịch có `loanId` | nhập | không tính vào thống kê; khoản vay đã trả hết thì tất toán |
| P10-17 | Nhãn Ivy trùng tên (không phân biệt dấu) nhãn có sẵn | nhập | dùng chung, không tạo thêm |
| P10-18 | Nhập hai lần cùng file | nhập lần hai | không thêm gì, số "đã có" tăng |
| P10-19 | Tên, tiêu đề, ghi chú dài hơn giới hạn | nhập | cắt bớt, không từ chối |
| P10-20 | Thời điểm kiểu mili-giây, số thực, chuỗi ISO | nhập | đọc đúng |
| P10-21 | File `.zip` có nhiều file, JSON UTF-16 có/không BOM | đọc file Ivy | lấy JSON lớn nhất, giải mã đúng |
| P10-22 | (máy) Sao lưu ngay → chọn nơi lưu | lưu | có file JSON, báo "Đã lưu" |
| P10-23 | (máy) Khôi phục từ file vừa sao lưu | chọn file | thấy số dòng, cảnh báo, bấm xác nhận thì dữ liệu được khôi phục |
| P10-24 | (máy) Xuất CSV | chọn khoảng | mở được bằng Excel / Google Sheets, tiếng Việt không lỗi |
| P10-25 | (máy) Chọn thư mục tự sao lưu | chờ việc nền | có file `jwp-backup-…json`, tối đa 7 file |

## Bổ sung: nhập đủ dữ liệu từ app cũ
Importer nay nhập thêm nhãn (gắn vào giao dịch), ngân sách (danh mục / ví), lịch định kỳ và kỳ đã trả, người, khoản nợ và lần trả nợ. Giá trị lạ bị đưa về mặc định hoặc bỏ qua (tính vào "bỏ qua"). Nhãn / người trùng tên (không dấu) với bản đã có thì dùng lại. Mục tiêu tiết kiệm chưa nhập.

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P10-X1 | File app cũ có nhãn trùng tên không dấu | nhập | gộp làm một, gắn đúng giao dịch; liên kết trỏ giao dịch lạ bị bỏ |
| P10-X2 | Ngân sách có danh mục lạ, ngày bắt đầu 40, quy tắc lạ | nhập | bỏ danh mục lạ; ngày bắt đầu rỗng; quy tắc `none` |
| P10-X3 | Lịch trỏ ví không có / tần suất lạ / ngày sai | nhập | bỏ lịch đó và các kỳ của nó |
| P10-X4 | Khoản nợ trỏ người không có | nhập | bỏ khoản nợ và lần ghi của nó |
| P10-X5 | Nhập cùng file hai lần | nhập lần hai | không thêm gì |

## Bổ sung: nhắc bật tự sao lưu, chia sẻ CSV
- Thẻ ở màn Hôm nay nhắc bật tự sao lưu khi đã có từ 10 giao dịch mà chưa chọn thư mục; "Để sau" ẩn 14 ngày.
- Nút "Chia sẻ CSV" ghi file tạm vào `cache/share/` rồi mở bảng chia sẻ của hệ thống (FileProvider chỉ mở đúng thư mục đó).

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P10-N01 | Chưa chọn thư mục tự sao lưu, 10 giao dịch trở lên | mở Hôm nay | hiện thẻ nhắc |
| P10-N02 | Đã chọn thư mục / dưới 10 giao dịch | mở Hôm nay | không nhắc |
| P10-N03 | Bấm "Để sau" | trước / sau 14 ngày | không nhắc / nhắc lại |
| P10-N04 | (máy) Sao lưu → Chia sẻ CSV | bấm | mở bảng chia sẻ kèm file CSV |
