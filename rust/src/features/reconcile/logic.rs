//! Đoán nguyên nhân lệch số dư. Thuần, chỉ gợi ý: người dùng quyết định sửa thế nào.

use super::model::{HintKind, ReconcileHint};
use crate::core::flow::Flow;

/// Giao dịch dùng để đoán.
#[derive(Debug, Clone)]
pub struct ReconTx {
    pub id: i64,
    pub account_id: i64,
    pub kind: Flow,
    pub amount: i64,
    pub occurred_at: i64,
}

/// Các mức phí ngân hàng hay gặp (đồng): chuyển nhanh, SMS banking, duy trì tài khoản...
const COMMON_FEES: [i64; 17] = [
    1_000, 1_100, 2_000, 2_200, 3_300, 4_400, 5_000, 5_500, 6_600, 7_700, 8_800, 9_900, 10_000,
    11_000, 16_500, 22_000, 33_000,
];

const DAY_MS: i64 = 86_400_000;

/// Hai khoản trùng nếu cách nhau không quá ngần này.
const DUPLICATE_WINDOW_MS: i64 = 2 * DAY_MS;

/// Gợi ý nguyên nhân cho chênh lệch `diff` (= số dư thật − số dư app) của ví `account_id`.
pub fn hints(diff: i64, account_id: i64, txs: &[ReconTx]) -> Vec<ReconcileHint> {
    if diff == 0 {
        return Vec::new();
    }
    let abs = diff.abs();
    let mut out = Vec::new();
    let mine: Vec<&ReconTx> = txs.iter().filter(|t| t.account_id == account_id).collect();

    // 1. Ghi trùng: app thiếu tiền → trùng khoản chi; app thừa tiền → trùng khoản thu
    let dup_kind = if diff > 0 {
        Flow::Expense
    } else {
        Flow::Income
    };
    let same: Vec<&ReconTx> = mine
        .iter()
        .copied()
        .filter(|t| t.kind == dup_kind && t.amount == abs)
        .collect();
    for a in &same {
        let near = |b: &&ReconTx| {
            b.id != a.id && (b.occurred_at - a.occurred_at).abs() <= DUPLICATE_WINDOW_MS
        };
        // Mỗi cặp chỉ báo một lần: ở khoản có mã nhỏ hơn
        if same.iter().filter(|b| near(b)).any(|_| true)
            && same.iter().filter(|b| near(b)).all(|b| a.id < b.id)
        {
            out.push(ReconcileHint {
                kind: HintKind::Duplicate,
                transaction_id: Some(a.id),
                amount: abs,
            });
        }
    }

    // 2. Ghi nhầm loại: chênh lệch bằng hai lần một khoản (thu ↔ chi)
    for t in &mine {
        let wrong_way =
            (diff > 0 && t.kind == Flow::Expense) || (diff < 0 && t.kind == Flow::Income);
        if wrong_way && t.amount * 2 == abs {
            out.push(ReconcileHint {
                kind: HintKind::WrongType,
                transaction_id: Some(t.id),
                amount: t.amount,
            });
        }
    }

    // 3. Ghi nhầm ví: khoản cùng số tiền ở ví khác, cùng chiều với phần app đang thiếu
    let missing_kind = if diff > 0 {
        Flow::Income
    } else {
        Flow::Expense
    };
    for t in txs {
        if t.account_id != account_id && t.kind == missing_kind && t.amount == abs {
            out.push(ReconcileHint {
                kind: HintKind::WrongWallet,
                transaction_id: Some(t.id),
                amount: abs,
            });
        }
    }

    // 4. Phí ngân hàng chưa ghi: app thừa tiền và chênh lệch đúng một mức phí hay gặp
    if diff < 0 && COMMON_FEES.contains(&abs) {
        out.push(ReconcileHint {
            kind: HintKind::Fee,
            transaction_id: None,
            amount: abs,
        });
    }

    if out.is_empty() {
        out.push(ReconcileHint {
            kind: HintKind::Missing,
            transaction_id: None,
            amount: abs,
        });
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn tx(id: i64, account: i64, kind: Flow, amount: i64, at: i64) -> ReconTx {
        ReconTx {
            id,
            account_id: account,
            kind,
            amount,
            occurred_at: at,
        }
    }

    fn kinds(h: &[ReconcileHint]) -> Vec<HintKind> {
        h.iter().map(|x| x.kind).collect()
    }

    #[test]
    fn no_difference_means_no_hints() {
        assert!(hints(0, 1, &[tx(1, 1, Flow::Expense, 5, 0)]).is_empty());
    }

    #[test]
    fn duplicate_expense_explains_missing_money() {
        let txs = vec![
            tx(1, 1, Flow::Expense, 50_000, 0),
            tx(2, 1, Flow::Expense, 50_000, 1000),
        ];
        let h = hints(50_000, 1, &txs);
        assert_eq!(kinds(&h), vec![HintKind::Duplicate]);
        assert_eq!(h[0].transaction_id, Some(1)); // chỉ báo khoản đầu của cặp
    }

    #[test]
    fn duplicate_income_explains_surplus() {
        let txs = vec![
            tx(1, 1, Flow::Income, 70_000, 0),
            tx(2, 1, Flow::Income, 70_000, DAY_MS),
        ];
        assert_eq!(kinds(&hints(-70_000, 1, &txs)), vec![HintKind::Duplicate]);
    }

    #[test]
    fn same_amount_far_apart_is_not_duplicate() {
        let txs = vec![
            tx(1, 1, Flow::Expense, 50_000, 0),
            tx(2, 1, Flow::Expense, 50_000, 30 * DAY_MS),
        ];
        assert!(!kinds(&hints(50_000, 1, &txs)).contains(&HintKind::Duplicate));
    }

    #[test]
    fn wrong_type_when_difference_is_double_an_entry() {
        let txs = vec![tx(1, 1, Flow::Expense, 40_000, 0)];
        let h = hints(80_000, 1, &txs);
        assert_eq!(kinds(&h), vec![HintKind::WrongType]);
        assert_eq!(h[0].amount, 40_000);
        // chiều ngược lại không khớp
        assert_eq!(kinds(&hints(-80_000, 1, &txs)), vec![HintKind::Missing]);
    }

    #[test]
    fn wrong_wallet_when_matching_income_sits_elsewhere() {
        let txs = vec![tx(9, 2, Flow::Income, 300_000, 0)];
        let h = hints(300_000, 1, &txs);
        assert_eq!(kinds(&h), vec![HintKind::WrongWallet]);
        assert_eq!(h[0].transaction_id, Some(9));
        // khoản thu cùng số nhưng app đang thừa: không liên quan
        assert_eq!(kinds(&hints(-300_000, 1, &txs)), vec![HintKind::Missing]);
    }

    #[test]
    fn common_bank_fee_is_suggested_when_app_has_extra() {
        let h = hints(-11_000, 1, &[]);
        assert_eq!(kinds(&h), vec![HintKind::Fee]);
        assert_eq!(h[0].amount, 11_000);
        // app thiếu tiền: không phải phí chưa ghi
        assert_eq!(kinds(&hints(11_000, 1, &[])), vec![HintKind::Missing]);
    }

    #[test]
    fn unexplained_difference_suggests_adjustment() {
        let h = hints(123_456, 1, &[tx(1, 1, Flow::Expense, 5, 0)]);
        assert_eq!(kinds(&h), vec![HintKind::Missing]);
        assert_eq!(h[0].amount, 123_456);
    }
}
