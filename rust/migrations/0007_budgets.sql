-- Ngân sách chi tiêu theo kỳ. Kỳ bắt đầu từ `start_day` mỗi tháng (NULL = mùng 1);
-- nếu ngày đó rơi vào cuối tuần thì dời theo `weekend_rule` (none / before = lùi về thứ Sáu / after = sang thứ Hai).
-- Không gắn danh mục / ví nào = tính mọi khoản chi / mọi ví.

CREATE TABLE budgets (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 60),
    amount       INTEGER NOT NULL CHECK (amount >= 0),
    start_day    INTEGER CHECK (start_day IS NULL OR start_day BETWEEN 1 AND 31),
    weekend_rule TEXT    NOT NULL DEFAULT 'none' CHECK (weekend_rule IN ('none', 'before', 'after')),
    created_at   INTEGER NOT NULL,
    updated_at   INTEGER NOT NULL,
    legacy_id    TEXT
);
CREATE UNIQUE INDEX idx_budgets_legacy_id ON budgets (legacy_id) WHERE legacy_id IS NOT NULL;

CREATE TABLE budget_categories (
    budget_id   INTEGER NOT NULL REFERENCES budgets (id) ON DELETE CASCADE,
    category_id INTEGER NOT NULL REFERENCES categories (id) ON DELETE CASCADE,
    PRIMARY KEY (budget_id, category_id)
);

CREATE TABLE budget_accounts (
    budget_id  INTEGER NOT NULL REFERENCES budgets (id) ON DELETE CASCADE,
    account_id INTEGER NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    PRIMARY KEY (budget_id, account_id)
);
