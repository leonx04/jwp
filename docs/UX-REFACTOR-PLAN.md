# Kế hoạch làm lại UI/UX: Sắp tới, Kỳ lương, Lịch sử, Trả sau, Form

Trạng thái: **đã làm hết các giai đoạn 1–7 ở mức triển khai** (biên dịch và test đơn vị qua; lint báo 3 lỗi có từ trước ở `FuelFields`, `WrappedScreen`, `BackupScreen`, không thuộc phần đã sửa; **chưa chạy thử trên máy**, adb không kết nối).
Đã chọn: phương án A, danh sách trước (chưa có lưới lịch), Phân tích giữ là tab riêng.
Đã làm: `FormKit`, `JwpSheet.bottomBar`; form Lịch / Giao dịch / Nợ / Phong bì / sao kê trả sau; sheet một kỳ;
tab Sắp tới (Danh sách | Kỳ lương); tab Ví (Ví | Nợ | Mục tiêu); ⚙ Cài đặt ở thanh trên (bỏ tab, bỏ các dòng đã có tab, gom nhóm Dữ liệu / Công cụ);
Hôm nay gộp thẻ kỳ lương + cần chi thành một thẻ, bỏ nút Thu/Chi; Giao dịch gập ô tìm kiếm; chạm thông báo nhắc hạn mở thẳng kỳ đó.
Làm thêm: chế độ **Lịch** (lưới tháng có chấm, chạm ngày xem khoản của ngày đó); sheet sao kê trả sau cùng khuôn với sheet một kỳ và có nút
**Trả sao kê** (mở form chuyển tiền điền sẵn); thông báo nhắc thanh toán thẻ / ví trả sau (trước hạn 3 ngày, 1 ngày, đúng hạn, quá hạn) dẫn thẳng vào sheet đó;
công tắc thông báo chia nhóm.
Giai đoạn 8 (form còn lại): form Ví, Mục tiêu, Ngân sách, Danh mục đã chuyển sang nút Lưu dính đáy, ô chọn gọn (`ChoiceField`), công tắc (`SwitchRow`) và phần màu/biểu tượng gập lại. Chưa chạy thử trên máy.

Chưa làm: đo số chạm cho 6 việc chuẩn (cần máy); các chuỗi `cycle_*_hint` không còn dùng.

Phạm vi đã đọc code: `AppShell`, `AppTab`, `Route`, `SheetRequest`, `TodayScreen`, `PlanScreen`,
`ScheduledItemSheet`, `ScheduleFormSheet`, `EntrySheet`, `PayCycleScreen`, `TransactionsScreen`,
`SettingsScreen`, `UpcomingExpensesCard`, `CreditStatusCard`, `Dimens`.
Chưa đọc kỹ: `StatsScreen`, `AccountsScreen`, `ReminderWorker` (nội dung thông báo), `GoalFormSheet`, `AccountFormSheet`.
Những chỗ phải kiểm lại được đánh dấu **[kiểm]**.

---

## 1. Chẩn đoán: vì sao thấy "lộn xộn, khó dùng"

### 1.1 Cùng một việc ("tháng này / tháng tới phải trả gì") nằm ở 5 nơi

| Nơi | Cho xem gì | Mở từ đâu |
|---|---|---|
| Thẻ "Cần chi đến kỳ lương" (`UpcomingExpensesCard`) | lịch + góp + sao kê, 5 dòng | Hôm nay, chạm mở **Kế hoạch** |
| Thẻ kỳ lương (`PayCycleCard`) | số còn tiêu được trong kỳ | Hôm nay, chạm mở **Kỳ lương** |
| Màn Kế hoạch (`PlanScreen`) | dự báo, quá hạn, sắp tới, đã trả, thẻ, gợi ý, danh sách lịch | Hôm nay + Cài đặt |
| Màn Kỳ lương (`PayCycleScreen`) | tổng kết, kỳ sau, khoản bắt buộc, phong bì, cài đặt | Hôm nay + Cài đặt |
| Sổ nợ (`DebtsScreen`) | kỳ trả nợ / góp | Cài đặt |

Hậu quả: người dùng không biết "đi đâu để biết tháng tới tốn bao nhiêu". Cùng khoản đó hiện ở 3 màn với 3 cách trình bày
(`ItemRow`, `UpcomingRow`, `ObligationRow`) và 3 hành vi chạm khác nhau (mở sheet kỳ / mở cả Kế hoạch / không làm gì với `STATEMENT`).

Dữ liệu cũng bị chia ba kiểu: `ScheduledItem`, `UpcomingItem`, `Obligation`, cộng `CreditStatus` đứng riêng.

### 1.2 Cấu trúc điều hướng chôn tính năng chính vào Cài đặt

- Tab: Hôm nay · Giao dịch · Ví · Phân tích · Cài đặt.
- `SettingsScreen` có **15 dòng điều hướng** (Kỳ lương, Kiểm kê, Phân loại, Danh mục, Kế hoạch, Nhãn, Sổ nợ, Vay, Mục tiêu,
  Lương, Tết, Hỏi đáp, Xăng, Sao lưu, Kiểm dữ liệu) rồi mới đến giao diện / ngôn ngữ / thông báo.
- Kế hoạch, Kỳ lương và Sổ nợ là những màn dùng **hằng tuần**, nhưng lại nằm cạnh "Kiểm dữ liệu" và "Tết".
- Không có chỗ nào cho "lịch": người dùng gọi là "màn lịch" nhưng thực ra là một danh sách dọc, không có trục thời gian.

### 1.3 Màn Kế hoạch: 7 khối xếp chồng, cùng một kiểu thẻ

Thứ tự hiện tại: Dự báo → Quá hạn → Sắp tới → Đã trả gần đây → Thẻ / ví trả sau → Gợi ý → Danh sách lịch → nút Thêm.
- Dự báo (một câu) lại ở đầu, trong khi việc cần làm ngay là "Quá hạn / Sắp tới".
- "Đã trả gần đây" chen giữa việc cần làm và việc quản lý.
- Thẻ trả sau tách khỏi "Sắp tới" dù là cùng loại việc (sắp đến hạn phải trả).
- "Danh sách lịch" (quản lý luật lặp) trộn với "việc cần làm" (các kỳ), hai khái niệm khác nhau.
- 4 loại dòng gần như giống hệt (`ItemRow`, `DoneRow`, `CreditRow`, `ScheduleRow`), chỉ khác vài chữ.

### 1.4 Màn Kỳ lương: thứ tự đi ngược lại cách đọc

Hiện: chọn kỳ → tổng kết → ghi chú → kỳ tới → khoản bắt buộc → phong bì → nút gợi ý (mỗi gợi ý một nút to) → nút thêm → **cài đặt ngày lương**.
- Ngày lương và hạn mức quyết định mọi con số bên trên nhưng nằm ở cuối.
- Dòng "gợi ý phong bì" mỗi cái là một nút TONAL full-width: nhìn như hành động chính, làm rối.
- Khoản `SCHEDULE` mở **cả màn Kế hoạch** thay vì mở đúng kỳ đó; `STATEMENT` không chạm được.
- Lần sửa trước mình đã thêm 5 dòng chú thích nhỏ ("hint") dưới các tiêu đề. Đó là triệu chứng chứ không phải cách chữa:
  màn cần cấu trúc rõ hơn chứ không cần nhiều chữ giải thích hơn. Kế hoạch này sẽ gỡ phần lớn các dòng đó.

### 1.5 Form: dài, lộ hết tuỳ chọn kỹ thuật, nút Lưu trôi mất

`ScheduleFormSheet` hiện ra một lượt: loại, số tiền, ước tính, tên, ví (chip), danh mục (chip, toàn bộ), ngày bắt đầu, tần suất (chip),
khoảng lặp, thứ trong tuần, ngày trong tháng, quy tắc cuối tuần (chip), kết thúc (chip + ô), tự ghi, nhắc trước N ngày, **giờ nhắc (ô nhập chữ tự do)**,
hoạt động, Lưu, Xoá. Khoảng 20 điều khiển; người chỉ muốn "tiền điện 800k mỗi tháng" vẫn phải lướt qua tất cả.

Lỗi mẫu lặp lại ở nhiều form:
- **Chip dùng làm công tắc** (`ước tính`, `tự ghi`, `hoạt động`): không phân biệt được "chọn một" với "bật / tắt".
- **Chip liệt kê toàn bộ** ví và danh mục: danh mục hàng chục cái xuống dòng liên tục.
- **Giờ nhắc nhập chữ tay** thay vì chọn giờ.
- Nút Lưu nằm cuối cột cuộn, người dùng phải kéo hết mới thấy; `EntrySheet` cũng vậy.
- Không có dòng tóm tắt "Mỗi tháng ngày 5, 800.000đ, nhắc trước 2 ngày", nên người dùng không biết mình vừa cấu hình gì.
- `ScheduledItemSheet` đặt 5 nút dọc cùng cỡ: Lưu số tiền · Đã trả · (ô ngày) Dời · Bỏ qua. "Lưu số tiền" và "Đã trả" cùng đụng ô số tiền nhưng ý nghĩa khác nhau, dễ bấm nhầm.
- `EntrySheet`: loại → nhập nhanh → số tiền → món → ví → danh mục → nhãn → tên → gợi ý tên → ghi chú → xăng → ngày → món → Lưu.
  Các mục dùng thường (số tiền, ví, danh mục) trộn với mục hiếm (ghi chú, nhãn, xăng, món).

### 1.6 Lịch sử và Hôm nay: nhiều thứ trước nội dung chính

- Giao dịch: bộ chọn tháng → tổng → ô tìm kiếm luôn mở → hàng chip lọc → bảng lọc nâng cao → **rồi mới tới giao dịch**. Bốn khối điều khiển trước nội dung.
- Hôm nay: nhắc sao lưu / kiểm kê, số dư, an toàn chi, thao tác nhanh, thẻ kỳ lương, thẻ cần chi, nhắc phân loại, thu chi tháng, 2 nút thu / chi, nút quét,
  tiêu đề, danh sách gần đây. Khoảng 10 khối; hai nút Thu / Chi và nút Quét lặp với nút **+** nổi.

### 1.7 Hệ thống thiết kế bị nhân bản trong từng feature

- `PlanScreen.Card`, `ReportCard` (kỳ lương), `StatCard` ở Hôm nay (bo `20.dp` viết cứng, không dùng `Dimens`), `JwpCard`: bốn cách vẽ thẻ.
- `Heading`, `ReportHeading`, `Muted` mỗi màn một bản.
- Chưa có thành phần cho: hàng danh sách chuẩn, nhóm form, công tắc có mô tả, ô chọn mở bảng chọn, thanh Lưu dính đáy.

---

## 2. Nguyên tắc thiết kế (dùng để duyệt mọi màn)

1. **Một câu hỏi, một chỗ trả lời.** "Sắp tới phải trả gì" chỉ có một nguồn, một dòng chuẩn, một cách chạm.
2. **Hành động chính duy nhất mỗi màn / sheet**, nút phụ nhỏ hơn hoặc nằm trong menu. Không có hai nút to cạnh nhau với ý nghĩa gần nhau.
3. **Mặc định đủ dùng, tuỳ chọn gập lại.** Form tạo mới điền được bằng ≤ 3 thao tác; phần kỹ thuật nằm sau "Tuỳ chọn khác".
4. **Chọn một → ô chọn; bật / tắt → công tắc; vài lựa chọn ngắn → chip.** Không dùng chip làm công tắc.
5. **Luôn thấy kết quả**: form có câu tóm tắt, thao tác tiền có xem trước (như đã làm ở Sổ nợ).
6. **Ít chữ giải thích.** Cấu trúc rõ thì không cần dòng chú thích; chú thích dài chuyển vào biểu tượng (i) hoặc empty state.
7. **Chạm nhầm phải đắt, chạm đúng phải rẻ**: thao tác huỷ / xoá cần xác nhận hai bước, thao tác thường dùng không cần.
8. **Mọi thành phần dùng token** (`Dimens`, `JwpTheme`), không viết số `dp` / bo góc rải rác.

---

## 3. Cấu trúc điều hướng đề xuất

### Phương án A (đề xuất)

```
Tab:  Hôm nay | Giao dịch | Sắp tới | Ví | Phân tích
Góc trên phải: ⚙ Cài đặt (mọi tab)
```

- **Sắp tới** (mới): hợp nhất Kế hoạch + Kỳ lương + Trả sau (xem §4.1).
- **Ví**: ba đoạn chuyển nhanh `Ví · Nợ · Mục tiêu`. Sổ nợ và Mục tiêu là "tiền của tôi nằm ở đâu / ai nợ ai", hợp với Ví hơn Cài đặt.
- **Cài đặt** chỉ còn: giao diện, ngôn ngữ, tiền tệ, thông báo, bảo mật, sao lưu, kiểm dữ liệu, danh mục, nhãn.
  "Công cụ" (Vay, Lương, Tết, Xăng, Hỏi đáp, Kiểm kê, Phân loại) chuyển sang một màn **Công cụ** mở từ Phân tích hoặc từ Cài đặt.
- Kiểm kê / Phân loại là việc "dọn dẹp dữ liệu", để trong Công cụ nhưng vẫn có thẻ nhắc ở Hôm nay khi cần.

### Phương án B (ít đụng hơn)

Giữ 5 tab hiện tại, chỉ làm lại nội dung Kế hoạch + Kỳ lương thành một màn mới "Sắp tới" mở từ Hôm nay.
Ưu: ít rủi ro. Nhược: màn dùng hằng tuần vẫn không có chỗ cố định.

> **Cần bạn chọn A hay B** (xem §8). A sạch hơn nhưng đụng `AppTab`, `AppShell`, widget và lối tắt.
> **[kiểm]** thanh trên `GlassTopBar` có chỗ cho nút ⚙ chưa; widget và lối tắt trỏ vào `Route.Plan` / `Route.PayCycle` nào.

---

## 4. Thiết kế từng màn

### 4.1 Màn "Sắp tới" (thay `PlanScreen` + `PayCycleScreen`)

Hai chế độ chuyển bằng `SegmentedControl` ở đầu: **Danh sách** · **Kỳ lương**.
(Nếu bạn muốn lưới lịch tháng: thêm chế độ thứ ba **Lịch**, xem câu hỏi §8.)

**Chế độ Danh sách** (mặc định):

```
┌ Cần trả đến ngày lương (25/01) ───────┐
│ 4.250.000đ        còn tiêu được 3,1tr │   <- 1 thẻ tóm tắt, thay cho 2 thẻ ở Hôm nay
└───────────────────────────────────────┘
 Quá hạn (2)        ← chỉ hiện khi có, màu đỏ
   [dòng chuẩn] [dòng chuẩn]
 Tuần này
   [dòng chuẩn] ...
 Tháng này / Tháng sau
   [dòng chuẩn] ...
 Xem đã trả (đóng mặc định)
 ───
 Quản lý lịch định kỳ  ›        Gợi ý lịch (3) ›
```

- **Một dòng chuẩn** `DueRow` cho mọi loại: lịch, sao kê thẻ / ví trả sau, kỳ góp, kỳ trả nợ.
  Trái: biểu tượng loại + tên + "còn 3 ngày · 12/01". Phải: số tiền. Dấu "ước tính" và "đã sửa số" là nhãn nhỏ.
- **Một cách chạm** → một sheet `DueSheet` (xem §4.2), kể cả với sao kê trả sau.
- Danh sách luật lặp (`ScheduleRow`) **ra khỏi** danh sách việc; vào màn con "Quản lý lịch định kỳ".
- Gợi ý lịch thành một dòng nhắc có thể tắt, không phải 1 khối riêng giữa trang.
- Dự báo âm tiền: chỉ hiện **banner đỏ** khi `firstNegativeDate != null`; bình thường không chiếm chỗ.

**Chế độ Kỳ lương**:

```
 ‹ 25/12 – 24/01 ›                     ⚙ Ngày lương & hạn mức  (mở sheet, không ở cuối trang)
 [Thẻ tổng kết: lương → trừ bắt buộc → trừ phong bì → còn tiêu được]
 Các kỳ sắp tới   (2 dòng: khoảng ngày · % thu nhập · số tiền)
 Khoản bắt buộc    (cùng `DueRow`, chạm mở `DueSheet`)
 Phong bì          (danh sách + "Thêm phong bì"; gợi ý là chip nhỏ cuộn ngang, không phải nút to)
```

- Bỏ chú thích `cycle_*_hint` và `cycle_note`; thay bằng một biểu tượng (i) cạnh tiêu đề thẻ tổng kết, mở bảng giải thích phép trừ.
- Cài đặt ngày lương / hạn mức chuyển thành sheet mở từ biểu tượng ⚙, vì đó là việc làm một lần.

### 4.2 `DueSheet` (thay `ScheduledItemSheet` + `CreditStatementSheet`)

```
 Tiền điện                      ← tên
 800.000đ  ✎                    ← số tiền lớn, chạm để sửa tại chỗ
 Hạn 12/01 · còn 3 ngày         ← trạng thái
 ┌────────────────────────┐
 │       Đã trả           │      ← nút chính duy nhất (dùng đúng số tiền đang hiển thị)
 └────────────────────────┘
  Dời ngày      Bỏ qua      ⋯   ← hai nút phụ cùng hàng; ⋯ = xem lịch gốc, xoá
```

- Sửa số tiền tại chỗ rồi bấm **Đã trả** thì trả bằng số mới. Nút "Lưu số tiền kỳ này" riêng biến thành hành vi
  `✎ → Xong` (chỉ lưu, chưa trả) nằm ngay cạnh số, không phải nút to thứ hai.
- "Dời ngày" mở bộ chọn ngày; chọn xong là dời, không còn ô ngày + nút "Dời" tách rời.
- Sao kê trả sau: cùng sheet, nút chính **Trả sao kê**, `✎` sửa số phải trả, "Dùng lại số tự tính" nằm trong `⋯`.
- Kỳ đã xử lý: hiện trạng thái và một nút **Hoàn tác** (xác nhận hai bước).

### 4.3 Form lịch định kỳ (`ScheduleFormSheet`)

Đổi từ 1 cột 20 điều khiển sang 3 nhóm, nút Lưu dính đáy, câu tóm tắt ngay trên nút Lưu:

1. **Cơ bản** (luôn hiện): Chi / Thu · Số tiền · Tên · Tần suất (preset: *Hằng tháng · Hằng tuần · Hằng năm · Một lần · Khác…*) · Ngày (tự điền theo preset).
2. **Phân loại** (một dòng mỗi thứ, chạm mở bảng chọn): Ví · Danh mục. Mặc định là ví và danh mục dùng gần nhất.
3. **Tuỳ chọn khác** (gập): ước tính (công tắc) · tự ghi khi đến hạn (công tắc) · nhắc trước N ngày + giờ nhắc (chọn giờ) ·
   quy tắc cuối tuần · kết thúc · khoảng lặp.

Tóm tắt: *"Mỗi tháng, ngày 5 · 800.000đ · nhắc trước 2 ngày lúc 08:00"*.
`Khác…` mở cấu hình tuỳ chỉnh (khoảng lặp, thứ trong tuần).
Sửa lịch: thêm công tắc "Đang chạy" và "Xoá lịch" cuối cùng, hai bước.

### 4.4 Form Giao dịch (`EntrySheet`)

Thứ tự theo tần suất dùng; nút Lưu dính đáy:
1. Chi / Thu / Chuyển.
2. **Số tiền** (to nhất). Ô nhập nhanh "ăn trưa 45k" gộp vào chính ô này (placeholder gợi ý), không thành ô riêng.
3. **Ví** và **Danh mục**: hai dòng chọn; danh mục hiện 6–8 chip gần dùng nhất + "Tất cả…" mở bảng chọn có tìm kiếm.
4. **Ngày**: chip "Hôm nay" bấm để đổi.
5. Gập "Thêm chi tiết": tên, ghi chú, nhãn, món, xăng.
Chuyển ví: chọn "Từ" và "Đến" bằng hai dòng chọn + nút đảo; các cặp hay dùng vẫn là chip phía trên.

### 4.5 Các form còn lại (cùng bộ thành phần)

- **Khoản nợ mới** (`DebtFormSheet`): hai nút to "Tôi cho vay / Tôi vay" → người (chip gần đây + ô gõ) → số tiền → "Thêm chi tiết" (ngày, hạn, lãi, tên).
- **Phong bì** (`EnvelopeFormSheet`): tên + số tiền + danh mục (một dòng chọn). Đã ít, chỉ đổi sang thành phần chung.
- **Ví**, **Ngân sách**, **Mục tiêu**: áp dụng bộ thành phần mới ở giai đoạn cuối, không thiết kế lại.

### 4.6 Lịch sử (Giao dịch)

- Hàng đầu: bộ chọn tháng + biểu tượng 🔍 và biểu tượng lọc (số bộ lọc đang bật làm huy hiệu). Ô tìm kiếm chỉ mở khi chạm 🔍.
- Tổng thu / chi / chênh lệch giữ, nhưng gọn thành một dòng.
- Chip lọc nhanh (Tất cả / Thu / Chi / Chuyển) giữ, chuyển thành `SegmentedControl`.
- Bảng lọc nâng cao mở thành **sheet** (không đẩy danh sách xuống).
- Mỗi nhóm ngày hiện tổng ngày đó.
- Kết quả: nội dung chính nằm trong nửa trên của màn hình đầu tiên.

### 4.7 Hôm nay (giảm bớt)

Giữ: số dư → an toàn chi → **một** thẻ "Sắp tới" (gộp `PayCycleCard` + `UpcomingExpensesCard`, chạm mở tab Sắp tới)
→ thao tác nhanh (FrequentCard) → giao dịch gần đây.
Bỏ: hai nút Thu / Chi và nút Quét (đã có nút **+** và menu của nó), thẻ "thu chi tháng" (đã ở Giao dịch / Phân tích) hoặc chuyển thành một dòng.
Lời nhắc (sao lưu / kiểm kê / phân loại): tối đa **một** thẻ cùng lúc, xếp theo ưu tiên.

### 4.8 Nhắc nhở trả sau và thông báo

- Thông báo cho sao kê trả sau phải dẫn thẳng vào `DueSheet` của đúng sao kê (không mở cả Kế hoạch). **[kiểm]** `ReminderWorker` và `ReminderActionReceiver` hiện mở gì.
- Trong Cài đặt, 7 công tắc thông báo gom thành: một công tắc tổng + nhóm "Loại nhắc" + "Giờ yên tĩnh", mỗi nhóm một thẻ.
- Cài đặt nhắc **theo từng thẻ / ví trả sau** (nhắc trước mấy ngày) đặt trong `DueSheet` ⋯ hoặc form ví, không bắt người dùng vào Cài đặt chung.

---

## 5. Bộ thành phần dùng chung (làm trước, vì mọi màn dựa vào)

Đặt trong `ui/components/`, dùng token từ `Dimens` / `JwpTheme`:

| Thành phần | Thay cho |
|---|---|
| `JwpSurface(radius)` | 4 kiểu vẽ thẻ rải rác (`Card`, `ReportCard`, `StatCard`, …) |
| `SectionHeader(title, action?)` | `Heading`, `ReportHeading`, `Muted` ở mỗi màn |
| `DueRow` / `ListRow(leading, title, subtitle, trailing)` | `ItemRow`, `DoneRow`, `CreditRow`, `ScheduleRow`, `UpcomingRow`, `ObligationRow` |
| `FormSection(title) { … }` | cột phẳng các điều khiển |
| `SwitchRow(title, hint?)` | chip dùng làm công tắc |
| `PickerField(label, value, onClick)` + `PickerSheet(options, search, recent)` | khối chip ví / danh mục dài |
| `TimeField` (chọn giờ) | ô nhập chữ giờ nhắc (đã có thư mục `timefield`, **[kiểm]** dùng lại được không) |
| `CollapsibleSection("Tuỳ chọn khác")` | tuỳ chọn kỹ thuật |
| `StickyActionBar(primary, secondary?)` | nút Lưu trôi cuối cột cuộn (`JwpSheet` nhận tham số `bottomBar`) |
| `InfoButton(text)` | các dòng chú thích dài |
| `SummaryLine(text)` | tóm tắt cấu hình phía trên nút Lưu |

Quy ước: màn không tự định nghĩa lại thẻ, tiêu đề, hàng danh sách. Thêm vào `docs/CONVENTIONS.md`.

---

## 6. Lộ trình triển khai

Mỗi giai đoạn: một nhánh, xong thì **cài được bản chạy**, có test, cập nhật `strings.xml` vi + en, ghi `docs/phases/phase-15-ux-refactor/`.
Thứ tự đi từ ít rủi ro đến nhiều rủi ro, để có thể dừng ở bất kỳ giai đoạn nào mà app vẫn nhất quán.

| # | Giai đoạn | Nội dung | Phụ thuộc | Rủi ro |
|---|---|---|---|---|
| 0 | **Khảo sát & chuẩn gốc** | Chụp ảnh các màn hiện tại trên máy thật; đếm số chạm cho 6 việc chuẩn (§7); đọc nốt `ReminderWorker`, `StatsScreen`, `AccountsScreen`; kiểm các **[kiểm]** | — | thấp |
| 1 | **Bộ thành phần** (§5) | Thêm thành phần; thay thế dần mà **chưa đổi bố cục**; xoá bản trùng ở Plan / PayCycle / Today | 0 | thấp |
| 2 | **Form** | `ScheduleFormSheet`, `EntrySheet`, `DebtFormSheet`, `EnvelopeFormSheet` theo §4.3–4.5; thanh Lưu dính đáy | 1 | trung bình (nhiều test form) |
| 3 | **`DueSheet` + `DueRow`** | Gộp `ScheduledItemSheet` + `CreditStatementSheet`; một dòng chuẩn; giữ nguyên `PlanScreen` nhưng dùng dòng mới | 1 | trung bình |
| 4 | **Màn Sắp tới** | Dựng màn mới (Danh sách + Kỳ lương), chuyển `Route.Plan` / `Route.PayCycle` trỏ vào nó; tách "Quản lý lịch định kỳ"; gộp hai thẻ ở Hôm nay | 3 | **cao** (thay màn đang dùng) |
| 5 | **Giao dịch + Hôm nay** | §4.6 và §4.7 | 1 | thấp |
| 6 | **Điều hướng** (nếu chọn A) | Tab Sắp tới, ⚙ Cài đặt, Ví gộp Nợ + Mục tiêu, màn Công cụ; cập nhật widget, lối tắt, deep link thông báo | 4, 5 | **cao** |
| 7 | **Hoàn thiện** | Thông báo (§4.8), TalkBack / cỡ chữ lớn, màn hình nhỏ, chế độ tối, bản tiếng Anh, tài liệu | tất cả | thấp |

Dữ liệu (Rust): ở giai đoạn 3–4 sẽ gộp `ScheduledItem` + `CreditStatus` + `UpcomingItem` + `Obligation` thành một kiểu `DueItem`.
Hai hướng: **(a)** ghép trong Kotlin (`DueFeed` trong tầng ViewModel), không đụng Rust; **(b)** thêm API Rust `due_feed(from, to)` trả danh sách đã gộp.
Đề xuất làm **(a) trước**, nếu thấy chậm hoặc logic trùng thì chuyển sang (b) ở giai đoạn riêng. Không thêm bảng mới, không đổi migration.

---

## 7. Cách kiểm tra đã tốt hơn chưa

**Sáu việc chuẩn**, đếm số lần chạm / số điều khiển phải đọc trước và sau (đo ở giai đoạn 0, đo lại sau mỗi giai đoạn):

1. Đánh dấu "tiền điện tháng này đã trả".
2. Xem "đến ngày lương tôi còn phải trả bao nhiêu".
3. Tạo lịch "tiền nhà 5tr ngày 1 hằng tháng".
4. Sửa số phải trả của sao kê thẻ trả sau tháng này.
5. Thêm một khoản chi 45k "ăn trưa" từ ví tiền mặt.
6. Tìm giao dịch tháng trước theo từ khoá.

**Mục tiêu:** (1) ≤ 3 chạm từ Hôm nay; (2) 1 chạm; (3) ≤ 4 thao tác, không phải cuộn; (4) ≤ 3 chạm; (5) ≤ 4 thao tác; (6) kết quả hiện trong nửa trên màn hình.
(Con số "trước" sẽ đo thật ở giai đoạn 0, không ước lượng.)

**Kiểm tự động**
- Cập nhật các test dựng màn trên DB thật (#12) theo màn mới.
- Test ViewModel cho `DueFeed` (gộp, sắp xếp, nhóm theo tuần / tháng, sao kê với số đã sửa).
- Test Rust không đổi ở hướng (a).

**Kiểm bằng tay trên máy** (bắt buộc cuối mỗi giai đoạn, vì chưa thể kết luận "dễ dùng" chỉ bằng build xanh):
màn nhỏ, cỡ chữ lớn, chế độ tối, tiếng Anh, TalkBack đọc được từng hàng.

---

## 8. Việc cần bạn quyết trước khi bắt đầu

1. **Điều hướng:** phương án A (thêm tab Sắp tới, ⚙ Cài đặt, Nợ + Mục tiêu vào Ví) hay B (giữ 5 tab, chỉ làm lại màn)? Đề xuất **A**.
2. **"Lịch":** bạn có muốn **lưới lịch tháng** (chấm trên ngày có khoản phải trả, chạm ngày xem danh sách), hay danh sách theo tuần / tháng như §4.1 là đủ? Đề xuất danh sách trước, lưới lịch là giai đoạn 4b nếu vẫn thiếu.
3. **Phân tích:** giữ là tab riêng (đề xuất), hay đưa vào trong Giao dịch dưới dạng đoạn "Danh sách · Phân tích"?
4. **Mức dám đổi:** làm hết 0–7, hay dừng sau giai đoạn 3 (form + sheet, thay đổi ít rủi ro nhất) để dùng thử rồi quyết tiếp?

## 9. Ngoài phạm vi (cố ý không làm)

- Không đổi logic Rust, migration, cách tính kỳ lương, sao kê, dự báo.
- Không đổi hệ màu / kính (`glass`, `Aurora`), chỉ dùng lại token.
- Chưa thiết kế lại Phân tích, Ví chi tiết, Sao lưu, Onboarding.
