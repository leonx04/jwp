-- Sổ nợ: người, khoản nợ (cho vay / đi vay) và các lần ghi (trả bớt, vay thêm, tiền lãi).
-- Giao dịch ví sinh ra từ sổ nợ được đánh dấu is_adjustment = 1 để không tính vào thống kê thu chi,
-- nhưng vẫn làm đổi số dư ví.

CREATE TABLE people (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 60),
    name_key   TEXT    NOT NULL,
    phone      TEXT,
    note       TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    legacy_id  TEXT
);
CREATE UNIQUE INDEX idx_people_name_key  ON people (name_key);
CREATE UNIQUE INDEX idx_people_legacy_id ON people (legacy_id) WHERE legacy_id IS NOT NULL;

CREATE TABLE debts (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    person_id      INTEGER NOT NULL REFERENCES people (id) ON DELETE CASCADE,
    direction      TEXT    NOT NULL CHECK (direction IN ('lent', 'borrowed')),
    amount         INTEGER NOT NULL CHECK (amount >= 0),
    title          TEXT    NOT NULL DEFAULT '',
    occurred_at    INTEGER NOT NULL,
    due_date       TEXT,
    note           TEXT,
    account_id     INTEGER REFERENCES accounts (id) ON DELETE SET NULL,
    transaction_id INTEGER REFERENCES transactions (id) ON DELETE SET NULL,
    closed_at      INTEGER,
    created_at     INTEGER NOT NULL,
    updated_at     INTEGER NOT NULL,
    legacy_id      TEXT
);
CREATE INDEX idx_debts_person ON debts (person_id);
CREATE UNIQUE INDEX idx_debts_legacy_id ON debts (legacy_id) WHERE legacy_id IS NOT NULL;

CREATE TABLE debt_records (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    debt_id        INTEGER NOT NULL REFERENCES debts (id) ON DELETE CASCADE,
    type           TEXT    NOT NULL CHECK (type IN ('repay', 'increase', 'interest')),
    amount         INTEGER NOT NULL CHECK (amount >= 0),
    occurred_at    INTEGER NOT NULL,
    note           TEXT,
    account_id     INTEGER REFERENCES accounts (id) ON DELETE SET NULL,
    transaction_id INTEGER REFERENCES transactions (id) ON DELETE SET NULL,
    created_at     INTEGER NOT NULL,
    updated_at     INTEGER NOT NULL,
    legacy_id      TEXT
);
CREATE INDEX idx_debt_records_debt ON debt_records (debt_id);
