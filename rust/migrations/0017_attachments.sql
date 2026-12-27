-- Ảnh đính kèm khoản chi / thu (biên lai, hoá đơn). DB chỉ giữ tên file; file ảnh nằm trong thư mục riêng của app.
-- Xoá khoản thì dòng này tự mất; file mồ côi được app dọn sau (xem list_attachment_files).

CREATE TABLE transaction_attachments (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    transaction_id INTEGER NOT NULL REFERENCES transactions (id) ON DELETE CASCADE,
    file_name      TEXT    NOT NULL UNIQUE CHECK (length(file_name) BETWEEN 5 AND 80),
    created_at     INTEGER NOT NULL
);

CREATE INDEX transaction_attachments_tx ON transaction_attachments (transaction_id, id);
