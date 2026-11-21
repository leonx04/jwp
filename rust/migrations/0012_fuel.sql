-- Nhật ký đổ xăng: giá mỗi lít (đồng), số lít (nghìn lít để giữ 3 chữ số thập phân) và số km công tơ mét (tuỳ chọn),
-- gắn với một giao dịch chi. Xoá giao dịch thì xoá luôn dòng nhật ký.
CREATE TABLE fuel_logs (
    transaction_id  INTEGER PRIMARY KEY REFERENCES transactions (id) ON DELETE CASCADE,
    price_per_liter INTEGER NOT NULL CHECK (price_per_liter > 0),
    milli_liters    INTEGER NOT NULL DEFAULT 0 CHECK (milli_liters >= 0),
    odometer_km     INTEGER CHECK (odometer_km IS NULL OR odometer_km >= 0)
);
