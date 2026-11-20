-- Tiêu đề riêng khỏi ghi chú, khoá tìm kiếm không dấu, và các trường của ví trả sau / thẻ tín dụng.

-- Tiêu đề giao dịch (vd "Phở bò") tách khỏi ghi chú dài. `title_key` là tiêu đề đã bỏ dấu, viết thường,
-- dùng để gom nhóm và gợi ý theo lịch sử. `search_key` là tiêu đề + ghi chú đã bỏ dấu, dùng để tìm kiếm.
-- Hai cột *_key do code Rust điền (xem core::text); dòng cũ được điền lại khi mở DB.
ALTER TABLE transactions ADD COLUMN title      TEXT NOT NULL DEFAULT '' CHECK (length(title) <= 120);
ALTER TABLE transactions ADD COLUMN title_key  TEXT NOT NULL DEFAULT '';
ALTER TABLE transactions ADD COLUMN search_key TEXT NOT NULL DEFAULT '';
CREATE INDEX idx_transactions_title_key ON transactions (title_key);

ALTER TABLE transfers ADD COLUMN title TEXT NOT NULL DEFAULT '' CHECK (length(title) <= 120);

-- Ví trả sau / thẻ tín dụng: hạn mức, ngày chốt sao kê, ngày đến hạn, ví thường dùng để trả bill.
ALTER TABLE accounts ADD COLUMN credit_limit       INTEGER CHECK (credit_limit IS NULL OR credit_limit >= 0);
ALTER TABLE accounts ADD COLUMN statement_day      INTEGER CHECK (statement_day IS NULL OR statement_day BETWEEN 1 AND 31);
ALTER TABLE accounts ADD COLUMN due_day            INTEGER CHECK (due_day IS NULL OR due_day BETWEEN 1 AND 31);
ALTER TABLE accounts ADD COLUMN payment_account_id INTEGER REFERENCES accounts (id) ON DELETE SET NULL;
