//! Chiều của dòng tiền: thu hoặc chi. Dùng chung cho danh mục và giao dịch.

use super::sql_enum::sql_enum;

sql_enum! {
    /// Chiều dòng tiền.
    #[derive(Debug, Clone, Copy, PartialEq, Eq, Hash, uniffi::Enum)]
    pub enum Flow {
        Income => "income",
        Expense => "expense",
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used)] // test được phép unwrap
mod tests {
    use super::*;
    use rusqlite::Connection;

    #[test]
    fn roundtrips_through_sqlite_text() {
        let conn = Connection::open_in_memory().unwrap();
        for flow in Flow::ALL {
            let back: Flow = conn.query_row("SELECT ?1", [flow], |r| r.get(0)).unwrap();
            assert_eq!(back, *flow);
        }
    }

    #[test]
    fn unknown_text_is_rejected() {
        let conn = Connection::open_in_memory().unwrap();
        let result: rusqlite::Result<Flow> = conn.query_row("SELECT 'nope'", [], |r| r.get(0));
        assert!(result.is_err());
    }
}
