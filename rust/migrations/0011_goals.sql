-- Quỹ / mục tiêu tiết kiệm. Gắn ví thì tiến độ = số dư ví (không âm); không gắn thì tiến độ là số đã góp tay.
CREATE TABLE goals (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    name          TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 60),
    target_amount INTEGER NOT NULL CHECK (target_amount > 0),
    account_id    INTEGER REFERENCES accounts (id) ON DELETE SET NULL,
    saved_amount  INTEGER NOT NULL DEFAULT 0 CHECK (saved_amount >= 0),
    deadline      TEXT,
    icon          TEXT,
    color         TEXT,
    note          TEXT,
    sort_order    INTEGER NOT NULL DEFAULT 0,
    created_at    INTEGER NOT NULL,
    updated_at    INTEGER NOT NULL,
    legacy_id     TEXT
);
CREATE UNIQUE INDEX idx_goals_legacy_id ON goals (legacy_id) WHERE legacy_id IS NOT NULL;
