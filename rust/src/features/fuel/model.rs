/// Thông tin đổ xăng của một giao dịch chi.
#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FuelLog {
    pub transaction_id: i64,
    /// Giá mỗi lít (đồng).
    pub price_per_liter: i64,
    /// Số lít, tính bằng một phần nghìn lít (2.810 = 2,81 lít); 0 nếu chưa biết.
    pub milli_liters: i64,
    /// Số km trên công tơ mét lúc đổ, nếu có nhập.
    pub odometer_km: Option<i64>,
}

/// Dữ liệu ghi nhật ký đổ xăng.
#[derive(Debug, Clone, uniffi::Record)]
pub struct FuelInput {
    pub price_per_liter: i64,
    /// Số lít (một phần nghìn lít); bỏ trống thì tính từ số tiền và giá.
    #[uniffi(default = None)]
    pub milli_liters: Option<i64>,
    #[uniffi(default = None)]
    pub odometer_km: Option<i64>,
}

/// Lần đổ xăng gần nhất có ghi giá.
#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Record)]
pub struct LastFuel {
    pub price_per_liter: i64,
    /// Thời điểm của giao dịch, UTC ms.
    pub occurred_at: i64,
}

/// Số liệu đổ xăng trong một khoảng thời gian.
#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct FuelStats {
    /// Số lần đổ.
    pub fills: u32,
    /// Tổng tiền (đồng).
    pub total_amount: i64,
    /// Tổng số lít (một phần nghìn lít).
    pub total_milli_liters: i64,
    /// Giá trung bình mỗi lít (đồng), theo tổng tiền / tổng lít; `None` nếu chưa có số lít.
    pub average_price: Option<i64>,
    /// Số km đã đi giữa lần đổ đầu và cuối có nhập công tơ mét; `None` nếu chưa đủ dữ liệu.
    pub distance_km: Option<i64>,
    /// Tiền xăng trung bình mỗi 100 km; `None` nếu chưa tính được.
    pub cost_per_100km: Option<i64>,
    /// Lít trung bình mỗi 100 km (một phần nghìn lít); `None` nếu chưa tính được.
    pub milli_liters_per_100km: Option<i64>,
}
