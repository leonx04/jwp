use crate::core::sql_enum::sql_enum;

sql_enum! {
    /// Loại ví.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
    pub enum AccountKind {
        Cash => "cash",
        Bank => "bank",
        Ewallet => "ewallet",
        Credit => "credit",
        Other => "other",
    }
}

/// Ví kèm số dư hiện tại. Tiền là số đồng.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct Account {
    pub id: i64,
    pub name: String,
    pub kind: AccountKind,
    pub initial_balance: i64,
    /// Số dư hiện tại = số dư ban đầu + thu − chi + chuyển đến − (chuyển đi + phí).
    pub balance: i64,
    pub color: Option<String>,
    pub include_in_total: bool,
    pub archived: bool,
    /// Hạn mức (đồng) của ví trả sau / thẻ tín dụng.
    pub credit_limit: Option<i64>,
    /// Ngày chốt sao kê trong tháng (1–31).
    pub statement_day: Option<i64>,
    /// Ngày đến hạn thanh toán trong tháng (1–31).
    pub due_day: Option<i64>,
    /// Ví thường dùng để trả bill của ví này.
    pub payment_account_id: Option<i64>,
    /// Khoá biểu tượng; `None` = mặc định theo loại ví.
    pub icon: Option<String>,
}

/// Dữ liệu tạo hoặc sửa ví.
#[derive(Debug, Clone, uniffi::Record)]
pub struct AccountInput {
    pub name: String,
    pub kind: AccountKind,
    #[uniffi(default = 0)]
    pub initial_balance: i64,
    #[uniffi(default = None)]
    pub color: Option<String>,
    #[uniffi(default = true)]
    pub include_in_total: bool,
    #[uniffi(default = None)]
    pub credit_limit: Option<i64>,
    #[uniffi(default = None)]
    pub statement_day: Option<i64>,
    #[uniffi(default = None)]
    pub due_day: Option<i64>,
    #[uniffi(default = None)]
    pub payment_account_id: Option<i64>,
    #[uniffi(default = None)]
    pub icon: Option<String>,
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use rusqlite::Connection;

    #[test]
    fn kind_roundtrips_through_sqlite_text() {
        let conn = Connection::open_in_memory().unwrap();
        for kind in AccountKind::ALL {
            let back: AccountKind = conn.query_row("SELECT ?1", [kind], |r| r.get(0)).unwrap();
            assert_eq!(back, *kind);
        }
    }

    #[test]
    fn kind_text_matches_database_check_constraint() {
        let texts: Vec<_> = AccountKind::ALL.iter().map(|k| k.as_str()).collect();
        assert_eq!(texts, ["cash", "bank", "ewallet", "credit", "other"]);
    }
}
