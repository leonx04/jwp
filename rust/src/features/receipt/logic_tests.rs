//! Test của `logic`.
#![allow(clippy::unwrap_used)] // test được phép unwrap

use super::*;

/// 22/11/2026 08:00 giờ Việt Nam.
fn now() -> i64 {
    local_start_ms(Date { year: 2026, month: 11, day: 22 }) + 8 * 3_600_000
}

fn at(y: i32, m: u32, d: u32, h: u32, min: u32) -> i64 {
    local_start_ms(Date { year: y, month: m, day: d }) + i64::from(h * 60 + min) * 60_000
}

const TRANSFER: &str = "Chuyển tiền thành công
- 150.000 VND
Số tiền 150.000 VND
Người nhận NGUYEN VAN AN
Ngân hàng nhận Vietcombank
Nội dung Tien com trua
Mã giao dịch FT26324123456
Thời gian 21/11/2026 15:42
Phí giao dịch Miễn phí
Số dư 3.500.000 VND";

#[test]
fn bare_number_without_unit_is_still_read_as_amount() {
    let r = parse("Chuyen khoan\n50000\nAn trua", now());
    assert_eq!(r.amount, Some(50_000), "{r:?}");
    assert_eq!(r.counterparty, None);
    let r = parse("Ma GD 123456789012\nSo du 5000000\n250000", now());
    assert_eq!(r.amount, Some(250_000), "{r:?}");
}

#[test]
fn reads_a_bank_transfer() {
    let r = parse(TRANSFER, now());
    assert_eq!(r.amount, Some(150_000));
    assert_eq!(r.kind, Some(Flow::Expense));
    assert_eq!(r.counterparty.as_deref(), Some("Nguyen Van An"));
    assert_eq!(r.content.as_deref(), Some("Tien com trua"));
    assert_eq!(r.transaction_ref.as_deref(), Some("FT26324123456"));
    assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 15, 42)));
    assert_eq!(r.fee, Some(0));
    assert!(r.confidence >= 85, "confidence = {}", r.confidence);
}

#[test]
fn balance_and_words_are_never_the_amount() {
    let r = parse("Số dư 9.999.999 VND\nSố tiền 200.000 VND\nSố tiền bằng chữ Hai trăm nghìn đồng", now());
    assert_eq!(r.amount, Some(200_000));
}

#[test]
fn fee_is_read_separately() {
    let r = parse("Số tiền 500.000 VND\nPhí giao dịch 3.300 VND", now());
    assert_eq!((r.amount, r.fee), (Some(500_000), Some(3_300)));
}

#[test]
fn plus_sign_means_income() {
    let r = parse("Nhận tiền thành công\n+ 2.000.000 VND\nNgười chuyển TRAN THI B\nNội dung luong thang 11", now());
    assert_eq!(r.kind, Some(Flow::Income));
    assert_eq!(r.amount, Some(2_000_000));
    assert_eq!(r.counterparty.as_deref(), Some("Tran Thi B"));
}

#[test]
fn ocr_digit_mistakes_are_repaired() {
    let r = parse("Số tiền l50.ooo VND\nThời gian 21/11/2O26", now());
    assert_eq!(r.amount, Some(150_000));
    assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 12, 0)));
}

#[test]
fn stacked_label_and_value_rows() {
    let r = parse("Số tiền\n85.000 VND\nNgười nhận\nQUÁN CƠM ABC\nNội dung\nMua banh mi", now());
    assert_eq!(r.amount, Some(85_000));
    assert_eq!(r.counterparty.as_deref(), Some("Quán Cơm Abc"));
    assert_eq!(r.content.as_deref(), Some("Mua banh mi"));
}

#[test]
fn account_and_reference_numbers_are_not_money() {
    let r = parse("Số tài khoản 1234567890\nMã giao dịch 99887766\nSố tiền 40.000 VND", now());
    assert_eq!(r.amount, Some(40_000));
}

#[test]
fn dates_in_various_formats_and_future_dates_rejected() {
    assert_eq!(parse("Ngày 05-11-2026 09:30\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 9, 30)));
    assert_eq!(parse("Ngày 2026-11-05\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 12, 0)));
    assert_eq!(parse("Ngày 05/11/26\nSố tiền 10.000 VND", now()).occurred_at, Some(at(2026, 11, 5, 12, 0)));
    // 31/02 không có; 25/12/2026 chưa tới
    assert_eq!(parse("Ngày 31/02/2026\nSố tiền 10.000 VND", now()).occurred_at, None);
    assert_eq!(parse("Ngày 25/12/2026\nSố tiền 10.000 VND", now()).occurred_at, None);
}

#[test]
fn pay_later_and_top_up_flags() {
    assert!(parse("Thanh toán bằng SPayLater\nSố tiền 10.000 VND", now()).pay_later);
    assert!(parse("Nạp tiền vào ví\nSố tiền 100.000 VND", now()).top_up);
    let plain = parse("Số tiền 10.000 VND", now());
    assert!(!plain.pay_later && !plain.top_up);
}

#[test]
fn source_text_comes_from_the_source_row() {
    let r = parse("Số tiền 10.000 VND\nNguồn tiền Techcombank", now());
    assert_eq!(r.source_text.as_deref(), Some("Techcombank"));
}

#[test]
fn plain_receipt_with_total_line() {
    let r = parse("SIEU THI WINMART\nTổng cộng 88.500\nTiền khách đưa 100.000\nTiền thừa 11.500", now());
    assert_eq!(r.amount, Some(88_500));
}

#[test]
fn nothing_readable_gives_empty_draft() {
    let r = parse("", now());
    assert_eq!((r.amount, r.kind, r.confidence), (None, None, 0));
    let r = parse("xin chao khong co so tien", now());
    assert_eq!(r.amount, None);
}

#[test]
fn matches_wallet_by_whole_name() {
    let wallets = vec![(1, "MB".to_owned()), (2, "MB bank".to_owned()), (3, "Momo".to_owned()), (4, "Tiền mặt".to_owned())];
    assert_eq!(match_account("Ví MoMo", &wallets), Some(3));
    assert_eq!(match_account("MB Bank - 0123", &wallets), Some(2)); // tên dài nhất thắng
    assert_eq!(match_account("Techcombank", &wallets), None);
    assert_eq!(match_account("", &wallets), None);
    // "TPBank" trên biên lai ↔ ví đặt tên "TP Bank"
    let tp = vec![(9, "TP Bank".to_owned()), (3, "Momo".to_owned())];
    assert_eq!(match_account("TPBank", &tp), Some(9));
    // "MB" chỉ 2 ký tự: quá ngắn để khớp một mình
    assert_eq!(match_account("MB", &wallets), None);
}

#[test]
fn huge_numbers_are_rejected() {
    let r = parse("Số tiền 99.999.999.999.999 VND", now());
    assert_eq!(r.amount, None);
}

// ---- Ảnh mẫu thật (docs/testing): SMS ngân hàng, MoMo chuyển tiền, MoMo trả quán ----

#[test]
fn real_bank_balance_sms() {
    let r = parse(
        "Thông báo biến động số dư
TK 03xxx999|GD: +500,000VND 21/11/26 22:40 |SD:
503,492VND|TU: TRAN VAN BINH -
10000000002|ND: TRAN VAN BINH chuyen tien
I2R9YYSI/371487",
        now(),
    );
    assert_eq!(r.amount, Some(500_000), "{r:?}");
    assert_eq!(r.kind, Some(Flow::Income), "{r:?}");
    assert_eq!(r.occurred_at, Some(at(2026, 11, 21, 22, 40)), "{r:?}");
    assert!(r.counterparty.as_deref().is_some_and(|c| c.contains("Tran Van Binh")), "{r:?}");
}

#[test]
fn real_momo_transfer_to_person() {
    let r = parse(
        "Chi Tiết Giao Dịch
THANH TOÁN CHO PHAM THI
HOA (TPBANK)
-75.000đ
Trạng thái Thành công
Thời gian 14:19 - 22/11/2026
Quá trình giao dịch
Mã giao dịch 100000000001
Tài khoản/thẻ Túi Thần Tài *
Tổng Miễn phí
Danh mục Di chuyển
*Tiền từ Túi Thần Tài sẽ được rút về Ví và thanh toán từ Ví
Số thẻ/TK 10000000001
Ngân hàng Ngân hàng TMCP Tiên Phong
Người nhận PHAM THI HOA
Số tiền 75.000đ
Tin nhắn TRAN VAN BINH chuyen tien qua MoMo",
        now(),
    );
    assert_eq!(r.amount, Some(75_000), "{r:?}");
    assert_eq!(r.kind, Some(Flow::Expense), "{r:?}");
    assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 14, 19)), "{r:?}");
    assert_eq!(r.transaction_ref.as_deref(), Some("100000000001"), "{r:?}");
    assert_eq!(r.fee, Some(0), "{r:?}");
    assert!(r.counterparty.as_deref().is_some_and(|c| c.contains("Pham Thi Hoa")), "{r:?}");
}

#[test]
fn real_momo_merchant_payment() {
    let r = parse(
        "Chi Tiết Giao Dịch
EM NƯỚNG
-1.092.500đ
Trạng thái Thành công
Thời gian 20:36 - 22/11/2026
Quá trình giao dịch
Mã giao dịch 100000000002
Tài khoản/thẻ TPBank
Tổng Miễn phí
Danh mục Ăn uống
Dịch vụ EM NƯỚNG
Cửa hàng EM NƯỚNG
Nội dung 51EKEZKSBXGN7TD204NI
Mã đơn hàng 51EKEZKSBXGN7TD204NI",
        now(),
    );
    assert_eq!(r.amount, Some(1_092_500), "{r:?}");
    assert_eq!(r.kind, Some(Flow::Expense), "{r:?}");
    assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 20, 36)), "{r:?}");
    assert_eq!(r.transaction_ref.as_deref(), Some("100000000002"), "{r:?}");
    assert!(r.counterparty.as_deref().is_some_and(|c| c.to_lowercase().contains("em n")), "{r:?}");
    assert_eq!(r.source_text.as_deref().map(str::to_lowercase).as_deref(), Some("tpbank"), "{r:?}");
}

#[test]
fn real_restaurant_bill_total_and_time() {
    let text = "PHIỂU TẠM TÍNH\nMã HÐ: #NZTD2\nBàn: 8T5- KHU TRONG NHA   GIò vào::18:30   TN: Thu ngán   Ngày: 22/11/2026\nGIờ ra: 20:35\nSTT   Tèn món   SL   Don   Thanh\n1 Trà sâm dứa (ca)   2 20,000   40,000\n3   Nam Em Nuong   5 72,500   362,500\nThành tièn:   1,092,500d\nTổng tiên:   1,092,500 d\nNhận chuyến khoản qua mọl ứng dụng\nMã QR chl ton tạl trong 60 phút (dến 21:35).\nEM NUỚNG";
    let r = parse(text, now() + 7 * 86_400_000);
    assert_eq!(r.amount, Some(1_092_500), "{r:?}");
    assert_eq!(r.occurred_at, Some(at(2026, 11, 22, 20, 35)), "{r:?}");
    assert_eq!(r.kind, None, "{r:?}");
}
