-- Kế hoạch trả góp cho một khoản nợ: chia đều thành nhiều kỳ theo tháng.
-- Các kỳ không lưu sẵn: tính từ (số kỳ, ngày kỳ đầu, số tiền mỗi kỳ) và số đã trả của khoản nợ.

CREATE TABLE debt_plans (
    debt_id      INTEGER PRIMARY KEY REFERENCES debts (id) ON DELETE CASCADE,
    installments INTEGER NOT NULL CHECK (installments BETWEEN 1 AND 360),
    first_due    TEXT    NOT NULL,
    amount_each  INTEGER NOT NULL CHECK (amount_each > 0),
    created_at   INTEGER NOT NULL,
    updated_at   INTEGER NOT NULL
);
