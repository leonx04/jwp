# Đối chiếu tính năng với app JWP cũ (Expo)

Mục tiêu: app mới có **đủ tính năng của app cũ** (`../JWP`), nhẹ và mượt hơn.
Nguồn đối chiếu: các route trong `JWP/src/app`, thư mục `JWP/src/features`, và `JWP/docs/PLAN.md`.
Trạng thái: ✅ xong · 🟡 một phần · ⬜ chưa làm. Cột "Phase" là phase dự kiến làm.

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
| Tìm kiếm không dấu, lọc theo ví/danh mục/thời gian | 🟡 tìm không dấu, lọc nhãn và số tiền xong; lọc ví/danh mục/ngày ở lõi, chưa có giao diện | 6 |
| Tag nhiều-nhiều, gợi ý tag, dọn tag | 🟡 nhãn nhiều-nhiều, quản lý, lọc xong; chưa gợi ý nhãn tự động | 6 |
| Gợi ý thông minh (tiêu đề, danh mục, tag theo lịch sử và số tiền tương tự) | 🟡 gợi ý tiêu đề (kèm số tiền, ví, danh mục lần gần nhất) xong | 6 |
| Nhập nhanh bằng câu ("cafe 35k hôm qua momo") | 🟡 số tiền, tiêu đề, thu/chi; chưa hiểu ngày và ví | 6 |
| Đổ xăng (giá/lít, gợi ý lần trước) | 🟡 giá/lít, gợi ý lần trước, thống kê ở lõi; form có ô giá xăng (giao diện chưa build); chưa màn thống kê | 11 |

## B. Phân tích
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Ngân sách theo danh mục/ví, chu kỳ theo ngày lương, thanh tiến độ, cảnh báo | 🟡 xong ngân sách, kỳ riêng, quy tắc cuối tuần, tiến độ, dự báo; chưa cảnh báo sau khi lưu giao dịch | 7 |
| Thống kê: biểu đồ danh mục, theo tháng, so sánh kỳ trước | ✅ | 7 |
| Báo cáo tháng + khoản chi lớn | ⬜ | 7 |
| Dòng chảy đồng lương (Sankey) | ⬜ | 7 |
| Tổng kết kỳ "Wrapped" | ⬜ | 7 |
| Tab Phân tích (insights) / Kế hoạch (plan) | 🟡 tab Phân tích xong; Kế hoạch ở phase 8 | 7–8 |
| Hôm nay được tiêu (số còn tiêu được mỗi ngày) | ✅ | 8 |
| Hỏi app bằng tiếng Việt ("tháng này ăn uống hết bao nhiêu?") | ⬜ | 13 |

## C. Lịch và nhắc nhở
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Lịch thu/chi định kỳ (ngày/tuần/tháng/năm, cuối tháng, luật cuối tuần, kết thúc theo ngày/số lần, ước tính) | ✅ | 8 |
| Kỳ của lịch: thanh toán / bỏ qua / dời ngày; tự ghi nhận | ✅ | 8 |
| Dòng tiền dự kiến + cảnh báo âm tiền | ✅ | 8 |
| Phát hiện khoản lặp hằng tháng để gợi ý tạo lịch | ✅ | 8 |
| Thông báo nhắc trước hạn/quá hạn, báo cáo buổi sáng, giờ yên lặng, nút hành động | ⬜ | 8 |

## D. Nợ và tín dụng
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Sổ nợ: người, cho vay/đi vay, trả từng phần, vay thêm, lãi, kỳ hạn | 🟡 người, cho vay/đi vay, trả từng phần, vay thêm, lãi, liên kết ví xong (giao diện chưa build); chưa kỳ hạn gắn khoản nợ | 9 |
| Gợi ý nợ từ lịch sử, trả góp (installment) | ⬜ | 9 |
| Bill ví trả sau → kỳ thanh toán ảo, cảnh báo dùng trả sau quá tay | 🟡 sao kê, hạn trả, cảnh báo hạn mức xong; chưa hiện thành kỳ trong Kế hoạch | 9 |
| Máy tính khoản vay | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |
| Đối chiếu số dư (đoán nguyên nhân lệch) | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |
| Kiểm tra dữ liệu (trùng, ngày sai, số bất thường, chưa phân loại) | 🟡 lõi + màn hình xong (giao diện chưa build) | 9 |

## E. Dữ liệu
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Sao lưu/khôi phục JSON (thay thế, gộp), xem trước | 🟡 sao lưu, xem trước, khôi phục thay thế xong (giao diện chưa build); chưa kiểu gộp | 10 |
| Xuất CSV, chia sẻ file | 🟡 xuất CSV xong (giao diện chưa build); chưa chia sẻ | 10 |
| Tự sao lưu vào thư mục đã chọn + nhắc bật | 🟡 tự sao lưu hằng ngày vào thư mục chọn xong (giao diện chưa build); chưa nhắc bật | 10 |
| Nhập từ app JWP cũ (đọc file sao lưu) | ✅ ví, danh mục, giao dịch, chuyển tiền, nhãn, ngân sách, lịch (kèm kỳ đã trả), người và khoản nợ; nhập lại không nhân đôi; chưa nhập mục tiêu | 10 |
| Nhập từ Ivy Wallet (UTF-16BE) | 🟡 ví, danh mục, giao dịch, chuyển tiền, nhãn, khoản vay xong; chưa ngân sách / lịch | 10 |

## F. Mục tiêu và mô phỏng
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Quỹ / mục tiêu tiết kiệm | 🟡 xong lõi + màn hình (giao diện chưa build); chưa hiệu ứng ăn mừng | 11 |
| Quỹ Tết & thưởng cuối năm (lịch âm) | 🟡 xong lõi + màn hình (giao diện chưa build) | 11 |
| Mô phỏng tăng lương | 🟡 xong lõi + màn hình cơ bản (giao diện chưa build) | 11 |

## G. Hệ thống
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Chủ đề Sáng/Tối/AMOLED/Hệ thống | ✅ | 4 |
| Màu chủ đạo chọn được (11 màu) | ✅ (đã kiểm trên máy thật) | 12 |
| Ẩn số dư | ✅ | 4 |
| Đa ngôn ngữ vi/en | ✅ | 4 |
| Khoá app: vân tay / khuôn mặt / PIN | 🟡 PIN 6 số + vân tay / khuôn mặt, khoá lại sau 15 giây, tạm khoá khi sai 5 lần (chưa kiểm trên máy) | 12 |
| Widget màn hình chính (hôm nay được tiêu, ngân sách) | ⬜ | 12 |
| Onboarding dữ liệu khởi đầu | ⬜ | 12 |
| Cài đặt cá nhân bằng JSON (profile) | 🟡 xuất / nhập giao diện, tiền tệ, thông báo; không gồm PIN (chưa kiểm trên máy) | 12 |
| Lọc giao dịch theo tháng, tổng thu / chi của kỳ, bộ lọc ví / danh mục / nhãn / số tiền | 🟡 xong (chưa kiểm trên máy) | 12 |
| Ảnh biểu tượng tự chọn cho ví (logo ngân hàng, ví điện tử) | 🟡 xong (chưa kiểm trên máy); ảnh không nằm trong file sao lưu | 12 |
| Cần chi từ nay đến kỳ nhận lương kế tiếp (danh sách khoản chi định kỳ) | 🟡 thẻ ở màn Hôm nay (chưa kiểm trên máy) | 12 |
| Cài đặt thông báo, hồ sơ, giao diện đầy đủ | 🟡 bật / tắt nhắc, khoản chi, khoản thu, quá hạn; chưa có giờ yên lặng, báo cáo buổi sáng | 12 |

## H. Tự động hoá
| Tính năng | Trạng thái | Phase |
|---|---|---|
| Quét biên lai (OCR) | ⬜ | 13 |
| Tự đọc thông báo ngân hàng + quy tắc phân loại + hộp thư đến (inbox) | ⬜ | 13 |

## Ghi chú thiết kế khác với app cũ
- Mã (id) bản ghi là số nguyên tự tăng thay vì chuỗi; `legacy_id` giữ mã cũ để nhập lại không nhân đôi.
- Số dư ban đầu của ví lưu riêng (app cũ chỉ tính từ giao dịch); điều chỉnh số dư vẫn là giao dịch đánh dấu riêng.
- Logic thuần (gợi ý, lặp lịch, dự báo, parse câu...) viết bằng Rust và test ở đó, giao diện chỉ hiển thị.
