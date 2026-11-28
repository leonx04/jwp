-- Từng món trong một khoản chi (hoá đơn mua hàng). Khoản chi giữ tổng tiền thực trả; các món chỉ là chi tiết,
-- nên tổng các món được phép lệch (thuế, giảm giá, làm tròn).

CREATE TABLE transaction_items (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    transaction_id INTEGER NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    name           TEXT    NOT NULL CHECK (length(name) BETWEEN 1 AND 80),
    name_key       TEXT    NOT NULL,
    quantity_milli INTEGER NOT NULL DEFAULT 1000 CHECK (quantity_milli > 0),
    amount         INTEGER NOT NULL CHECK (amount >= 0),
    position       INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX transaction_items_tx ON transaction_items (transaction_id, position);
CREATE INDEX transaction_items_name ON transaction_items (name_key);
