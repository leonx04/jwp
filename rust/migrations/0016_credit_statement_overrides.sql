-- Số phải trả của một kỳ sao kê do người dùng tự nhập (thay số tính từ giao dịch).
-- Khoá theo ngày chốt: sang kỳ sao kê mới thì số tự nhập của kỳ cũ không còn áp dụng.

CREATE TABLE credit_statement_overrides (
    account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    close_date TEXT    NOT NULL,
    amount     INTEGER NOT NULL CHECK (amount >= 0),
    updated_at INTEGER NOT NULL,
    PRIMARY KEY (account_id, close_date)
);
