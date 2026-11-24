# Phase 9: Sổ nợ, máy tính khoản vay, đối chiếu, kiểm tra dữ liệu, ví trả sau

> Trạng thái: **lõi Rust đã test (257 test)**; phần giao diện Kotlin **mới viết, chưa build và chưa chạy trên máy** (theo yêu cầu "chưa cần build"). Lần build tới có thể còn lỗi biên dịch nhỏ cần sửa.

## Mục tiêu
Theo dõi cho vay / đi vay, tính lịch trả nợ, đối chiếu số dư với ngân hàng, dọn dữ liệu lẫn lộn, và theo dõi sao kê thẻ / ví trả sau.

## Đã làm
**Lõi Rust** (migration 0010)
- `features/debts`: người, khoản nợ (cho vay `Lent` / đi vay `Borrowed`), các lần ghi (trả bớt, vay thêm, cộng lãi). Còn nợ = gốc + thêm + lãi − đã trả; tự tất toán khi về 0 và mở lại nếu nợ tăng; không cho trả quá số còn nợ. Chọn ví thì ghi giao dịch ví tương ứng (cho vay đi ra, đi vay vào, trả nợ ngược lại), đánh dấu `is_adjustment` để **không tính vào thống kê thu chi**; xoá lần ghi / khoản nợ thì xoá luôn giao dịch ví. Tổng hợp theo chiều, đếm quá hạn.
- `features/loans`: lịch trả nợ — niên kim, gốc đều, lãi phẳng, chỉ trả lãi; ân hạn gốc, phí mỗi kỳ, lãi suất đổi theo giai đoạn, lãi theo tháng hoặc theo ngày thực tế / 365. Kỳ cuối bù sai số làm tròn nên dư nợ luôn về 0.
- `features/reconcile`: gợi ý nguyên nhân lệch số dư (ghi trùng, nhầm loại thu/chi, nhầm ví, phí ngân hàng chưa ghi, hoặc "chưa rõ" → điều chỉnh số dư).
- `features/dataquality`: ngày sai, nghi nhập trùng, số tiền bất thường so với các lần cùng tiêu đề, chưa phân loại, nhãn không dùng.
- `features/credit`: ngày chốt sao kê, số phát sinh trong kỳ, đã trả từ ngày chốt, còn phải trả, hạn thanh toán, % hạn mức, cảnh báo dùng ≥ 80%.

**Giao diện (Kotlin, chưa build)**
- Cài đặt → Công cụ: Sổ nợ, Máy tính khoản vay, Kiểm tra dữ liệu.
- `feature/debts/{list,form,detail}`, `feature/loans/calculator`, `feature/datacheck`, `feature/reconcile`, `feature/credit`.
- Chi tiết ví: thẻ tình trạng sao kê (ví trả sau) và nút Đối chiếu.
- Dòng giao dịch có tiêu đề riêng không còn bị gắn nhãn "Điều chỉnh số dư".

## Chưa làm
Lịch trả nợ gắn vào khoản nợ (điều khoản vay lưu trong DB), gợi ý nợ từ lịch sử, trả góp (installment), hoá đơn thẻ hiện thành kỳ trong màn Kế hoạch.

## Kịch bản kiểm thử
| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P9-01 | Hai khoản nợ cùng tên khác dấu/hoa | tạo | dùng chung một người |
| P9-02 | Cho vay 300k có chọn ví | tạo | số dư ví giảm 300k; giao dịch không tính vào thống kê chi |
| P9-03 | Đi vay 200k có chọn ví | tạo | số dư ví tăng 200k |
| P9-04 | Khoản nợ không chọn ví | tạo | số dư ví không đổi |
| P9-05 | Cho vay 300k | trả bớt 100k rồi 200k (có ví) | còn 200k rồi 0; khoản nợ tất toán; ví thu về đúng |
| P9-06 | Còn nợ 100 | trả 101 | `InvalidInput` |
| P9-07 | Khoản nợ đã tất toán | cộng lãi 10 hoặc vay thêm 40 | mở lại, còn nợ đúng; lãi không động vào ví |
| P9-08 | Khoản đã trả hết có giao dịch ví | xoá lần ghi | còn nợ lại, mở lại, ví về trạng thái trước |
| P9-09 | Khoản nợ có nhiều lần ghi và giao dịch ví | xoá khoản nợ | mọi giao dịch ví liên quan bị xoá, số dư về cũ |
| P9-10 | Hạn trả 20/11 (hôm nay 21/11) | xem | quá hạn; đúng hôm nay thì chưa; trả hết thì hết quá hạn |
| P9-11 | Nhiều khoản | liệt kê | quá hạn lên đầu, lọc còn nợ / tất toán / tất cả đúng |
| P9-12 | Ví không tồn tại / đã lưu trữ | tạo nợ | `not_found` / `InvalidInput`, không tạo người |
| P9-13 | 100tr, 12%/năm, 12 tháng niên kim | tính | ~8.884.879 mỗi kỳ, tổng lãi ~6.618.548, dư nợ cuối 0 |
| P9-14 | Gốc đều, lãi phẳng, chỉ trả lãi | tính | gốc đều 8.333.333 / lãi phẳng 12.000.000 / gốc trả cuối kỳ |
| P9-15 | Ân hạn 2 tháng, phí 50k/kỳ | tính | 2 kỳ đầu chỉ lãi; phí cộng mỗi kỳ |
| P9-16 | Lãi suất đổi từ kỳ 7 | tính | lãi kỳ 7 cao hơn kỳ 6, dư nợ vẫn về 0 |
| P9-17 | Bắt đầu 31/1 | tính | ngày đến hạn kẹp cuối tháng |
| P9-18 | Lãi theo ngày thực tế | tính | 31 ngày: 1.019.178; 28 ngày: 920.548 |
| P9-19 | Mọi phương pháp, kỳ hạn 1–240 tháng | tính | tổng gốc đúng bằng số vay, dư nợ cuối 0 |
| P9-20 | Số vay 0, lãi âm / NaN, kỳ hạn 0 hoặc > 600, ân hạn ≥ kỳ hạn, ngày sai | tính | `InvalidInput` |
| P9-21 | App thiếu 50k, một khoản chi 50k ghi hai lần | đối chiếu | gợi ý ghi trùng ở khoản đầu |
| P9-22 | Chênh lệch bằng hai lần một khoản | đối chiếu | gợi ý nhầm loại thu/chi |
| P9-23 | Khoản thu cùng số tiền ở ví khác | đối chiếu | gợi ý nhầm ví |
| P9-24 | App thừa 11.000 | đối chiếu | gợi ý phí ngân hàng chưa ghi |
| P9-25 | Không khớp nguyên nhân nào | đối chiếu | gợi ý điều chỉnh số dư |
| P9-26 | Giao dịch năm 2010 hoặc 5 ngày sau | kiểm tra dữ liệu | báo ngày sai |
| P9-27 | Hai khoản giống hệt cách nhau 5 phút | kiểm tra dữ liệu | báo nghi trùng; cách nhau một ngày thì không |
| P9-28 | 5 lần "phở" ~50k và một lần 5tr | kiểm tra dữ liệu | báo số tiền bất thường; chỉ 3 mẫu thì không kết luận |
| P9-29 | Giao dịch không danh mục, nhãn chưa dùng, khoản điều chỉnh | kiểm tra dữ liệu | báo chưa phân loại, nhãn không dùng; bỏ qua khoản điều chỉnh |
| P9-30 | Thẻ chốt ngày 20, đến hạn ngày 5 | xem ngày 25/11 | chốt 20/11, hạn 5/12, còn 10 ngày |
| P9-31 | Chi trong kỳ, hoàn tiền, chi sau ngày chốt | xem sao kê | chỉ tính trong kỳ (chi − hoàn); khoản sau chốt thuộc kỳ sau |
| P9-32 | Chuyển tiền vào thẻ sau ngày chốt | xem còn phải trả | trừ phần đã trả, không âm |
| P9-33 | Dùng 8,5tr / hạn mức 10tr | xem | dùng 85%, còn 1,5tr, cảnh báo cao |
| P9-34 | Ngày chốt 31 ở tháng ngắn | xem | kẹp cuối tháng |
| P9-35 | (máy) Cài đặt → Sổ nợ → Thêm "An" cho vay 300k | lưu | hiện trong danh sách "Còn nợ", tổng "Người khác nợ tôi" 300k |
| P9-36 | (máy) Chạm khoản nợ | ghi trả bớt 100k | còn 200k, lịch sử có một dòng |
| P9-37 | (máy) Cài đặt → Máy tính khoản vay | nhập 100tr, 12%, 12 tháng → Tính | thấy tổng lãi và 12 kỳ |
| P9-38 | (máy) Chi tiết ví → Đối chiếu | nhập số dư thật khác | thấy chênh lệch và gợi ý |
| P9-39 | (máy) Cài đặt → Kiểm tra dữ liệu | mở | thấy các nhóm vấn đề; chạm giao dịch mẫu mở form sửa |
| P9-40 | (máy) Chi tiết ví thẻ tín dụng | mở | thấy thẻ sao kê, hạn mức, hạn thanh toán |

## Bổ sung: trả góp, gợi ý nợ, kỳ thanh toán thẻ
- **Trả góp** (`debts/plan`, migration 0013): chia khoản nợ thành N kỳ theo tháng; kỳ nào đã trả đủ tính theo tổng đã trả luỹ kế; kỳ cuối gom phần còn lại; ngày cuối tháng giữ đúng ngày gốc (31 → 28 → 31).
- **Gợi ý nợ** (`debts/suggest`): giao dịch có tiêu đề như "cho Hùng mượn", "vay mẹ" chưa gắn vào sổ nợ; "Thêm vào sổ nợ" biến giao dịch đó thành khoản đầu của khoản nợ (số dư ví giữ nguyên, không còn tính vào thống kê chi); "Bỏ qua" thì không gợi ý lại.
- **Kỳ thanh toán thẻ / ví trả sau** hiện trong Kế hoạch và trong thẻ "Cần chi đến kỳ lương".

| ID | Cho trước | Khi | Thì |
|---|---|---|---|
| P9-I01 | Nợ 1.000, 3 kỳ, mỗi kỳ 400 | dựng kỳ | 400, 400, 200 |
| P9-I02 | Nợ 900, 10 kỳ, mỗi kỳ 500 | dựng kỳ | dừng sớm: 500, 400 |
| P9-I03 | Đã trả 500, kỳ 400 / 400 / 400 | xem trạng thái | kỳ 1 đã trả, kỳ 2 và 3 chưa; quá hạn nếu hạn đã qua |
| P9-I04 | Kỳ đầu 31/1 | dựng kỳ | 31/1, 28/2, 31/3 |
| P9-I05 | Số kỳ 0 hoặc > 360, số tiền 0, ngày sai, nợ đã tất toán | lập kế hoạch | `InvalidInput` |
| P9-I06 | Khoản nợ đi vay có kế hoạch | "cần chi đến kỳ lương" | kỳ chưa trả có hạn đến mốc được tính; khoản cho vay thì không |
| P9-S01 | "Cho vay Hùng", "cho Anh Văn vay", "Vay mẹ", "mượn của Hùng" | nhận diện | đúng chiều và tên |
| P9-S02 | "Phở bò", "vay", "vay 500k mua xe", câu quá dài | nhận diện | không gợi ý |
| P9-S03 | Cho vay nhưng giao dịch là thu | gợi ý | bỏ qua (chiều tiền không khớp) |
| P9-S04 | Chấp nhận gợi ý | thêm vào sổ nợ | số dư ví không đổi, giao dịch thành điều chỉnh, không gợi ý lại |
| P9-S05 | (máy) Sổ nợ có giao dịch kiểu "cho vay X" | mở | hiện thẻ gợi ý; "Thêm vào sổ nợ" tạo khoản nợ |
| P9-C01 | Thẻ còn phải trả, có hạn trước mốc lương | xem Hôm nay | có dòng "Thanh toán <thẻ>" |
