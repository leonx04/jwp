-- Tag nhiều-nhiều cho giao dịch. `name_key` là tên đã bỏ dấu, viết thường: chặn trùng kiểu
-- "Du lịch" / "du lich" (xem core::text).

CREATE TABLE tags (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 40),
    name_key   TEXT    NOT NULL,
    color      TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    legacy_id  TEXT
);
CREATE UNIQUE INDEX idx_tags_name_key  ON tags (name_key);
CREATE UNIQUE INDEX idx_tags_legacy_id ON tags (legacy_id) WHERE legacy_id IS NOT NULL;

CREATE TABLE transaction_tags (
    transaction_id INTEGER NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    tag_id         INTEGER NOT NULL REFERENCES tags (id) ON DELETE CASCADE,
    PRIMARY KEY (transaction_id, tag_id)
);
CREATE INDEX idx_transaction_tags_tag ON transaction_tags (tag_id);
