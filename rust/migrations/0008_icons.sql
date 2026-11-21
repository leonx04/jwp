-- Biểu tượng cho ví và danh mục: khoá chữ trong bảng biểu tượng của giao diện (vd "restaurant").
-- NULL = dùng biểu tượng mặc định theo loại ví / khoá danh mục.
ALTER TABLE accounts   ADD COLUMN icon TEXT;
ALTER TABLE categories ADD COLUMN icon TEXT;
