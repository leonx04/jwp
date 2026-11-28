-- "Phong bì" mỗi kỳ lương: số tiền để riêng ngay khi lương về (gửi mẹ, tiết kiệm...).
-- Gắn danh mục thì tiền chi trong danh mục đó được tính vào phong bì.

CREATE TABLE pay_envelopes (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 60),
    amount      INTEGER NOT NULL CHECK (amount > 0),
    category_id INTEGER REFERENCES categories (id) ON DELETE SET NULL,
    sort_order  INTEGER NOT NULL DEFAULT 0,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

-- Mỗi danh mục chỉ thuộc một phong bì, để không đếm tiền hai lần.
CREATE UNIQUE INDEX pay_envelopes_category ON pay_envelopes (category_id) WHERE category_id IS NOT NULL;
