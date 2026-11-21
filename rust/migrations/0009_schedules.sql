-- Lịch thu/chi định kỳ. Ngày lưu dạng 'YYYY-MM-DD' (lịch giờ Việt Nam).
-- Kỳ tương lai KHÔNG lưu sẵn: tính từ quy tắc. Chỉ lưu kỳ đã thanh toán / bỏ qua / dời ngày.

CREATE TABLE schedules (
    id                 INTEGER PRIMARY KEY AUTOINCREMENT,
    kind               TEXT    NOT NULL CHECK (kind IN ('income', 'expense')),
    amount             INTEGER NOT NULL CHECK (amount >= 0),
    is_estimate        INTEGER NOT NULL DEFAULT 0,
    account_id         INTEGER NOT NULL REFERENCES accounts (id),
    category_id        INTEGER REFERENCES categories (id) ON DELETE SET NULL,
    title              TEXT    NOT NULL DEFAULT '' CHECK (length(title) <= 80),
    title_key          TEXT    NOT NULL DEFAULT '',
    note               TEXT,
    start_date         TEXT    NOT NULL,
    frequency          TEXT    NOT NULL CHECK (frequency IN ('once', 'daily', 'weekly', 'monthly', 'yearly')),
    interval_n         INTEGER NOT NULL DEFAULT 1 CHECK (interval_n >= 1),
    weekdays           TEXT,
    month_day          INTEGER CHECK (month_day IS NULL OR month_day = -1 OR month_day BETWEEN 1 AND 31),
    weekend_rule       TEXT    NOT NULL DEFAULT 'none' CHECK (weekend_rule IN ('none', 'before', 'after')),
    end_type           TEXT    NOT NULL DEFAULT 'never' CHECK (end_type IN ('never', 'until', 'count')),
    end_date           TEXT,
    end_count          INTEGER,
    auto_post          INTEGER NOT NULL DEFAULT 0,
    remind_days_before INTEGER NOT NULL DEFAULT 1 CHECK (remind_days_before BETWEEN 0 AND 30),
    remind_time        TEXT    NOT NULL DEFAULT '09:00',
    active             INTEGER NOT NULL DEFAULT 1,
    created_at         INTEGER NOT NULL,
    updated_at         INTEGER NOT NULL,
    legacy_id          TEXT
);
CREATE UNIQUE INDEX idx_schedules_legacy_id ON schedules (legacy_id) WHERE legacy_id IS NOT NULL;
CREATE INDEX idx_schedules_title_key ON schedules (title_key);

CREATE TABLE schedule_occurrences (
    schedule_id    INTEGER NOT NULL REFERENCES schedules (id) ON DELETE CASCADE,
    due_date       TEXT    NOT NULL,
    status         TEXT    NOT NULL CHECK (status IN ('paid', 'skipped', 'rescheduled')),
    new_date       TEXT,
    amount         INTEGER,
    transaction_id INTEGER REFERENCES transactions (id) ON DELETE SET NULL,
    updated_at     INTEGER NOT NULL,
    PRIMARY KEY (schedule_id, due_date)
);
CREATE INDEX idx_occurrences_new_date ON schedule_occurrences (new_date);
