-- Cài đặt dạng khoá-giá trị (ngôn ngữ, theme, ẩn số dư...).
CREATE TABLE app_settings (
    key   TEXT PRIMARY KEY NOT NULL,
    value TEXT NOT NULL,
    updated_at INTEGER NOT NULL -- UTC, mili-giây
);
