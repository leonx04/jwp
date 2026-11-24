# Đối chiếu tính năng với app JWP cũ (Expo)

Mục tiêu: app mới có **đủ tính năng của app cũ** (`../JWP`), nhẹ và mượt hơn.
Nguồn đối chiếu: các route trong `JWP/src/app`, thư mục `JWP/src/features`, và `JWP/docs/PLAN.md`.
Trạng thái: ✅ xong · 🟡 một phần · ⬜ chưa làm · ❌ bỏ (theo yêu cầu). Cột "Phase" là phase dự kiến làm.

## A. Ví, danh mục, giao dịch (lõi)
| Tính năng app cũ | Trạng thái | Phase |
|---|---|---|
| Nhiều ví, màu, thứ tự, lưu trữ, "không tính vào tổng" | ✅ | 5 |
| Ví trả sau / thẻ tín dụng: hạn mức, ngày chốt sao kê, ngày đến hạn, ví thanh toán | ✅ nhập và hiển thị; bill/kỳ thanh toán ở phase 9 | 5 |
| Danh mục tự tạo, màu, biểu tượng, sắp xếp, ẩn | ✅ | 5b |
| Giao dịch thu/chi: tiêu đề + ghi chú, ngày giờ, sửa, xoá | ✅ | 5 |
| Chuyển tiền giữa ví + phí; sửa; xoá; cặp ví hay dùng | ✅ | 5 |
| Điều chỉnh số dư | ✅ | 5 |
| Chi tiết ví (số dư, lịch sử riêng) | ✅ | 5 |
| Tìm kiếm không dấu, lọc theo ví/danh mục/thời gian | ✅ tìm không dấu; lọc theo tháng, ví, danh mục, nhãn, khoảng số tiền (xem Phase 12; chưa kiểm trên máy với bộ lọc ví / danh mục) | 6 |
| Tag nhiều-nhiều, gợi ý tag, dọn tag | ✅ nhãn nhiều-nhiều, quản lý, lọc, gợi ý nhãn theo tiêu đề (chưa kiểm trên máy) | 6 |
| Gợi ý thông minh (tiêu đề, danh mục, tag theo lịch sử và số tiền tương tự) | 🟡 gợi ý tiêu đề (kèm số tiền, ví, danh mục lần gần nhất) xong | 6 |
| Nhập nhanh bằng câu ("cafe 35k hôm qua momo") | ✅ số tiền, tiêu đề, thu/chi, ngày (hôm qua, ngày 5, 5/11, thứ hai) và ví (chưa kiểm trên máy) | 6 |
| Đổ xăng (giá/lít, gợi ý lần trước) | ✅ giá/lít, gợi ý lần trước, màn thống kê theo kỳ (chưa kiểm trên máy) | 11 |

## B. Phân tích
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Ngân sách theo danh mục/ví, chu kỳ theo ngày lương, thanh tiến độ, cảnh báo | ✅ kể cả cảnh báo ngay sau khi lưu khoản chi làm ngân sách sắp hết / vượt (chưa kiểm trên máy) | 7 |
| Thống kê: biểu đồ danh mục, theo tháng, so sánh kỳ trước | ✅ | 7 |
| Báo cáo tháng + khoản chi lớn | ✅ (chưa kiểm trên máy) | 7 |
| Dòng chảy đồng lương (Sankey) | ✅ (chưa kiểm trên máy) | 7 |
| Tổng kết kỳ "Wrapped" | ✅ (chưa kiểm trên máy) | 7 |
| Tab Phân tích (insights) / Kế hoạch (plan) | ✅ | 7–8 |
| Hôm nay được tiêu (số còn tiêu được mỗi ngày) | ✅ | 8 |
| Hỏi app bằng tiếng Việt ("tháng này ăn uống hết bao nhiêu?") | ✅ hiểu bằng luật, chạy trên máy: chi / thu theo kỳ, danh mục, ví, từ khoá, số dư, còn được chi, nợ (chưa kiểm trên máy) | 13 |

## C. Lịch và nhắc nhở
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Lịch thu/chi định kỳ (ngày/tuần/tháng/năm, cuối tháng, luật cuối tuần, kết thúc theo ngày/số lần, ước tính) | ✅ | 8 |
| Kỳ của lịch: thanh toán / bỏ qua / dời ngày; tự ghi nhận | ✅ | 8 |
| Dòng tiền dự kiến + cảnh báo âm tiền | ✅ | 8 |
| Phát hiện khoản lặp hằng tháng để gợi ý tạo lịch | ✅ | 8 |
| Thông báo nhắc trước hạn/quá hạn, báo cáo buổi sáng, giờ yên lặng, nút hành động | ✅ (chưa kiểm trên máy) | 8 |

## D. Nợ và tín dụng
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Sổ nợ: người, cho vay/đi vay, trả từng phần, vay thêm, lãi, kỳ hạn | ✅ đã kiểm trên máy với dữ liệu thật (nhập từ app cũ) | 9 |
| Gợi ý nợ từ lịch sử, trả góp (installment) | ✅ gợi ý từ tiêu đề giao dịch; trả góp theo kỳ tháng, hiện trong "Cần chi đến kỳ lương" (chưa kiểm trên máy) | 9 |
| Bill ví trả sau → kỳ thanh toán ảo, cảnh báo dùng trả sau quá tay | ✅ hiện trong Kế hoạch và "Cần chi đến kỳ lương" (chưa kiểm trên máy) | 9 |
| Máy tính khoản vay | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |
| Đối chiếu số dư (đoán nguyên nhân lệch) | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |
| Kiểm tra dữ liệu (trùng, ngày sai, số bất thường, chưa phân loại) | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |

## E. Dữ liệu
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Sao lưu/khôi phục JSON (thay thế, gộp), xem trước | 🟡 sao lưu, xem trước, khôi phục thay thế xong; chưa có kiểu gộp (đã có "nhập từ app cũ" không nhân đôi) | 10 |
| Xuất CSV, chia sẻ file | ✅ xuất ra file và chia sẻ qua hệ thống (chưa kiểm trên máy phần chia sẻ) | 10 |
| Tự sao lưu vào thư mục đã chọn + nhắc bật | ✅ có thẻ nhắc bật ở màn Hôm nay (chưa kiểm trên máy) | 10 |
| Nhập từ app JWP cũ (đọc file sao lưu) | ✅ ví, danh mục, giao dịch, chuyển tiền, nhãn, ngân sách, lịch (kèm kỳ đã trả), người và khoản nợ; nhập lại không nhân đôi; chưa nhập mục tiêu | 10 |
| Nhập từ Ivy Wallet (UTF-16BE) | 🟡 ví, danh mục, giao dịch, chuyển tiền, nhãn, khoản vay xong; chưa ngân sách / lịch (chưa có file Ivy thật để đối chiếu) | 10 |

## F. Mục tiêu và mô phỏng
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Quỹ / mục tiêu tiết kiệm | ✅ kể cả hiệu ứng ăn mừng khi vừa đạt (chưa kiểm trên máy) | 11 |
| Quỹ Tết & thưởng cuối năm (lịch âm) | ✅ (chưa kiểm trên máy) | 11 |
| Mô phỏng tăng lương | ✅ (chưa kiểm trên máy) | 11 |

## G. Hệ thống
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Chủ đề Sáng/Tối/AMOLED/Hệ thống | ✅ | 4 |
| Màu chủ đạo chọn được (11 màu) | ✅ (đã kiểm trên máy thật) | 12 |
| Ẩn số dư | ✅ | 4 |
| Đa ngôn ngữ vi/en | ✅ | 4 |
| Khoá app: vân tay / khuôn mặt / PIN | ✅ PIN 6 số + vân tay / khuôn mặt, khoá lại sau 15 giây, tạm khoá khi sai 5 lần (chưa kiểm trên máy) | 12 |
| Widget màn hình chính (hôm nay được tiêu, ngân sách) | ✅ (chưa kiểm trên máy) | 12 |
| Onboarding dữ liệu khởi đầu | ✅ chọn ví khởi đầu và số dư; chỉ hiện cho người chưa có ví (chưa kiểm trên máy) | 12 |
| Cài đặt cá nhân bằng JSON (profile) | ✅ xuất / nhập giao diện, tiền tệ, thông báo; không gồm PIN (chưa kiểm trên máy) | 12 |
| Lọc giao dịch theo tháng, tổng thu / chi của kỳ, bộ lọc ví / danh mục / nhãn / số tiền | ✅ đã thấy chạy trên máy (tháng, tổng, bảng lọc) | 12 |
| Ảnh biểu tượng tự chọn cho ví (logo ngân hàng, ví điện tử) | 🟡 xong (chưa kiểm trên máy); ảnh không nằm trong file sao lưu | 12 |
| Cần chi từ nay đến kỳ nhận lương kế tiếp (danh sách khoản chi định kỳ) | ✅ thẻ ở màn Hôm nay, gồm lịch định kỳ, kỳ trả góp và kỳ thanh toán thẻ (đã thấy chạy trên máy với lịch định kỳ) | 12 |
| Cài đặt thông báo, hồ sơ, giao diện đầy đủ | ✅ bật / tắt từng loại, báo cáo buổi sáng, giờ yên lặng (chưa kiểm trên máy) | 12 |

## H. Tự động hoá
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Quét biên lai (OCR) | ✅ ML Kit trên máy; đọc số tiền, chiều, người nhận, nội dung, ngày giờ, mã giao dịch, phí, ví nguồn; chống nhập trùng (chưa kiểm trên máy) | 13 |
| Tự đọc thông báo ngân hàng + quy tắc phân loại + hộp thư đến (inbox) | ❌ bỏ theo yêu cầu | 13 |

## Ghi chú thiết kế khác với app cũ
- Mã (id) bản ghi là số nguyên tự tăng thay vì chuỗi; `legacy_id` giữ mã cũ để nhập lại không nhân đôi.
- Số dư ban đầu của ví lưu riêng (app cũ chỉ tính từ giao dịch); điều chỉnh số dư vẫn là giao dịch đánh dấu riêng.
- Logic thuần (gợi ý, lặp lịch, dự báo, parse câu...) viết bằng Rust và test ở đó, giao diện chỉ hiển thị.
