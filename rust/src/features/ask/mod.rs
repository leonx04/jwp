//! Hỏi app bằng tiếng Việt: "tháng này ăn uống hết bao nhiêu?", "số dư momo", "ai nợ tôi?".
//! Hiểu câu hỏi bằng luật (không cần mạng hay mô hình AI) rồi trả lời bằng dữ liệu có cấu trúc;
//! giao diện dịch ra câu chữ theo ngôn ngữ đang dùng.

pub(crate) mod logic;
pub mod model;
pub(crate) mod repo;
