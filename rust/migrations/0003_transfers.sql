-- Chuyển tiền giữa các ví (kèm phí) và đánh dấu giao dịch điều chỉnh số dư.

-- Giao dịch sinh ra khi người dùng "điều chỉnh số dư": thống kê có thể bỏ qua loại này.
ALTER TABLE transactions
    ADD COLUMN is_adjustment INTEGER NOT NULL DEFAULT 0 CHECK (is_adjustment IN (0, 1));

-- Một dòng = một lần chuyển, nên không thể chỉ trừ ví này mà quên cộng ví kia.
-- Ví nguồn bị trừ `amount + fee`, ví đích được cộng `amount`.
CREATE TABLE transfers (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    from_account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    to_account_id   INTEGER NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    amount          INTEGER NOT NULL CHECK (amount > 0),
    fee             INTEGER NOT NULL DEFAULT 0 CHECK (fee >= 0),
    note            TEXT    CHECK (note IS NULL OR length(note) <= 500),
    occurred_at     INTEGER NOT NULL,
    created_at      INTEGER NOT NULL,
    updated_at      INTEGER NOT NULL,
    CHECK (from_account_id <> to_account_id)
);

CREATE INDEX idx_transfers_from ON transfers (from_account_id, occurred_at DESC);
CREATE INDEX idx_transfers_to ON transfers (to_account_id, occurred_at DESC);
CREATE INDEX idx_transfers_time ON transfers (occurred_at DESC);
