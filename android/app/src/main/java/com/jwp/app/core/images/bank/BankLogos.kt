package com.jwp.app.core.images.bank

import androidx.annotation.DrawableRes
import com.jwp.app.R

/** Một logo ngân hàng / ví điện tử đóng gói sẵn trong app. */
data class BankLogo(val code: String, val name: String, @DrawableRes val resId: Int, val isWallet: Boolean) {
    /** Khoá biểu tượng lưu trong DB: `bank:<mã>`. */
    val key: String get() = BankLogos.PREFIX + code
}

/**
 * Logo ngân hàng và ví điện tử Việt Nam. Ví dùng logo có khoá `bank:<mã>` (vd `bank:tpb`).
 * Danh sách này khai báo tĩnh bằng `R.drawable` để trình rút gọn tài nguyên không xoá ảnh.
 */
object BankLogos {
    const val PREFIX = "bank:"

    val all: List<BankLogo> = listOf(
        BankLogo("abb", "ABBANK", R.drawable.bank_abb, false),
        BankLogo("acb", "ACB", R.drawable.bank_acb, false),
        BankLogo("vba", "Agribank", R.drawable.bank_vba, false),
        BankLogo("bab", "Bac A Bank", R.drawable.bank_bab, false),
        BankLogo("bvb", "BaoViet Bank", R.drawable.bank_bvb, false),
        BankLogo("bidv", "BIDV", R.drawable.bank_bidv, false),
        BankLogo("vccb", "BVBank", R.drawable.bank_vccb, false),
        BankLogo("cake", "Cake", R.drawable.bank_cake, false),
        BankLogo("eib", "Eximbank", R.drawable.bank_eib, false),
        BankLogo("hdb", "HDBank", R.drawable.bank_hdb, false),
        BankLogo("hsbc", "HSBC", R.drawable.bank_hsbc, false),
        BankLogo("klb", "KienLongBank", R.drawable.bank_klb, false),
        BankLogo("lpb", "LPBank", R.drawable.bank_lpb, false),
        BankLogo("mb", "MB Bank", R.drawable.bank_mb, false),
        BankLogo("momo", "MoMo", R.drawable.bank_momo, true),
        BankLogo("msb", "MSB", R.drawable.bank_msb, false),
        BankLogo("nab", "Nam A Bank", R.drawable.bank_nab, false),
        BankLogo("ncb", "NCB", R.drawable.bank_ncb, false),
        BankLogo("ocb", "OCB", R.drawable.bank_ocb, false),
        BankLogo("pvcb", "PVcomBank", R.drawable.bank_pvcb, false),
        BankLogo("stb", "Sacombank", R.drawable.bank_stb, false),
        BankLogo("scb", "SCB", R.drawable.bank_scb, false),
        BankLogo("seab", "SeABank", R.drawable.bank_seab, false),
        BankLogo("shb", "SHB", R.drawable.bank_shb, false),
        BankLogo("shbvn", "Shinhan Bank", R.drawable.bank_shbvn, false),
        BankLogo("shopeepay", "ShopeePay", R.drawable.bank_shopeepay, true),
        BankLogo("scvn", "Standard Chartered", R.drawable.bank_scvn, false),
        BankLogo("tcb", "Techcombank", R.drawable.bank_tcb, false),
        BankLogo("timo", "Timo", R.drawable.bank_timo, false),
        BankLogo("tpb", "TPBank", R.drawable.bank_tpb, false),
        BankLogo("ubank", "Ubank", R.drawable.bank_ubank, false),
        BankLogo("uob", "UOB", R.drawable.bank_uob, false),
        BankLogo("vib", "VIB", R.drawable.bank_vib, false),
        BankLogo("vietbank", "VietBank", R.drawable.bank_vietbank, false),
        BankLogo("vcb", "Vietcombank", R.drawable.bank_vcb, false),
        BankLogo("icb", "VietinBank", R.drawable.bank_icb, false),
        BankLogo("viettelmoney", "Viettel Money", R.drawable.bank_viettelmoney, true),
        BankLogo("vikki", "Vikki", R.drawable.bank_vikki, false),
        BankLogo("vnptmoney", "VNPT Money", R.drawable.bank_vnptmoney, true),
        BankLogo("vpb", "VPBank", R.drawable.bank_vpb, false),
        BankLogo("wvn", "Woori", R.drawable.bank_wvn, false),
        BankLogo("zalopay", "ZaloPay", R.drawable.bank_zalopay, true),
    )

    private val byCode: Map<String, BankLogo> = all.associateBy { it.code }

    /** Logo của khoá `bank:<mã>`; `null` nếu khoá không phải logo hoặc mã không có. */
    fun of(icon: String?): BankLogo? = icon?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX)?.let(byCode::get)
}
