/// Số dòng của một bảng trong file sao lưu.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TableCount {
    pub name: String,
    pub rows: u32,
}

/// Xem trước một file sao lưu trước khi khôi phục.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct SnapshotPreview {
    /// Phiên bản DB lúc sao lưu.
    pub schema_version: i64,
    /// Thời điểm sao lưu, UTC ms.
    pub exported_at: i64,
    pub tables: Vec<TableCount>,
    pub total_rows: u32,
}

/// Kết quả khôi phục.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct RestoreReport {
    /// Tổng số dòng đã khôi phục.
    pub restored_rows: u32,
    /// Bảng trong file mà bản này không biết (bị bỏ qua).
    pub ignored_tables: Vec<String>,
}
