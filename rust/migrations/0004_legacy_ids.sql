-- Mã gốc của bản ghi nhập từ app JWP cũ (id dạng chuỗi). Nhập lại cùng file hoặc file mới hơn thì
-- bản ghi đã có được nhận ra qua mã này và bỏ qua, nên không bao giờ bị nhân đôi.
-- NULL với dữ liệu tạo trực tiếp trong app mới.

ALTER TABLE accounts     ADD COLUMN legacy_id TEXT;
ALTER TABLE categories   ADD COLUMN legacy_id TEXT;
ALTER TABLE transactions ADD COLUMN legacy_id TEXT;
ALTER TABLE transfers    ADD COLUMN legacy_id TEXT;

CREATE UNIQUE INDEX idx_accounts_legacy_id     ON accounts (legacy_id)     WHERE legacy_id IS NOT NULL;
CREATE UNIQUE INDEX idx_categories_legacy_id   ON categories (legacy_id)   WHERE legacy_id IS NOT NULL;
CREATE UNIQUE INDEX idx_transactions_legacy_id ON transactions (legacy_id) WHERE legacy_id IS NOT NULL;
CREATE UNIQUE INDEX idx_transfers_legacy_id    ON transfers (legacy_id)    WHERE legacy_id IS NOT NULL;
