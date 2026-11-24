//! Báo cáo: báo cáo tháng, dòng chảy đồng lương (Sankey) và tổng kết kỳ ("Wrapped").
//! Chỉ đọc dữ liệu; mọi hàm bỏ qua khoản điều chỉnh số dư và ví không tính vào tổng.

pub(crate) mod logic;
pub mod model;
pub(crate) mod repo;
