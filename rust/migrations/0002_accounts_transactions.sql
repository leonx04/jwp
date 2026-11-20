-- Ví, danh mục, giao dịch thu/chi. Tiền là số nguyên đồng; thời gian là UTC mili-giây.

CREATE TABLE accounts (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    name             TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 60),
    kind             TEXT    NOT NULL CHECK (kind IN ('cash', 'bank', 'ewallet', 'credit', 'other')),
    initial_balance  INTEGER NOT NULL DEFAULT 0,
    color            TEXT,
    include_in_total INTEGER NOT NULL DEFAULT 1 CHECK (include_in_total IN (0, 1)),
    archived         INTEGER NOT NULL DEFAULT 0 CHECK (archived IN (0, 1)),
    sort_order       INTEGER NOT NULL DEFAULT 0,
    created_at       INTEGER NOT NULL,
    updated_at       INTEGER NOT NULL
);

-- Danh mục mặc định có `key` (UI dịch theo key); danh mục người dùng tạo có `name`.
CREATE TABLE categories (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    key        TEXT UNIQUE,
    name       TEXT CHECK (name IS NULL OR length(name) BETWEEN 1 AND 40),
    kind       TEXT    NOT NULL CHECK (kind IN ('income', 'expense')),
    color      TEXT,
    archived   INTEGER NOT NULL DEFAULT 0 CHECK (archived IN (0, 1)),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (key IS NOT NULL OR name IS NOT NULL)
);

CREATE TABLE transactions (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id  INTEGER NOT NULL REFERENCES accounts (id) ON DELETE RESTRICT,
    category_id INTEGER REFERENCES categories (id) ON DELETE RESTRICT,
    kind        TEXT    NOT NULL CHECK (kind IN ('income', 'expense')),
    amount      INTEGER NOT NULL CHECK (amount > 0),
    note        TEXT    CHECK (note IS NULL OR length(note) <= 500),
    occurred_at INTEGER NOT NULL,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE INDEX idx_transactions_account_time ON transactions (account_id, occurred_at DESC);
CREATE INDEX idx_transactions_time ON transactions (occurred_at DESC);
CREATE INDEX idx_transactions_category ON transactions (category_id);

INSERT INTO categories (key, kind, sort_order, created_at, updated_at) VALUES
    ('food',          'expense', 1, 0, 0),
    ('transport',     'expense', 2, 0, 0),
    ('shopping',      'expense', 3, 0, 0),
    ('bills',         'expense', 4, 0, 0),
    ('housing',       'expense', 5, 0, 0),
    ('health',        'expense', 6, 0, 0),
    ('entertainment', 'expense', 7, 0, 0),
    ('education',     'expense', 8, 0, 0),
    ('other_expense', 'expense', 9, 0, 0),
    ('salary',        'income',  1, 0, 0),
    ('bonus',         'income',  2, 0, 0),
    ('gift',          'income',  3, 0, 0),
    ('other_income',  'income',  4, 0, 0);
