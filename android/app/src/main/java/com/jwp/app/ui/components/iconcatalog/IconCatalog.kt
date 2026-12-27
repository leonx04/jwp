package com.jwp.app.ui.components.iconcatalog

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector

private fun e(key: String, group: IconGroup, vector: ImageVector, keywords: String) =
    IconEntry(key, group, vector, keywords)

/**
 * Bảng biểu tượng cho ví và danh mục. Khoá (cột đầu) được lưu trong DB nên KHÔNG đổi tên;
 * muốn bỏ biểu tượng thì giữ khoá và chỉ đổi hình. Khoá lạ (vd từ app khác) hiện biểu tượng mặc định.
 */
val ICON_CATALOG: List<IconEntry> = listOf(
    // Ăn uống
    e("restaurant", IconGroup.FOOD, Icons.Outlined.Restaurant, "an uong com quan an nha hang bun pho bua an food restaurant meal"),
    e("fastfood", IconGroup.FOOD, Icons.Outlined.Fastfood, "do an nhanh banh mi ga ran burger an vat fast food snack"),
    e("cafe", IconGroup.FOOD, Icons.Outlined.LocalCafe, "ca phe cafe coffee tra"),
    e("drink", IconGroup.FOOD, Icons.Outlined.EmojiFoodBeverage, "tra sua do uong nuoc ngot sinh to nuoc ep drink bubble tea"),
    e("bar", IconGroup.FOOD, Icons.Outlined.LocalBar, "bia ruou nhau bar beer wine party"),
    e("pizza", IconGroup.FOOD, Icons.Outlined.LocalPizza, "pizza do an tay"),
    e("icecream", IconGroup.FOOD, Icons.Outlined.Icecream, "kem trang mieng che banh ngot ice cream dessert"),
    e("cake", IconGroup.FOOD, Icons.Outlined.Cake, "banh sinh nhat cake birthday"),
    e("ramen", IconGroup.FOOD, Icons.Outlined.RamenDining, "mi pho bun hu tieu noodle ramen"),
    e("groceries", IconGroup.FOOD, Icons.Outlined.LocalGroceryStore, "di cho thuc pham rau thit cho market grocery sieu thi"),
    // Đi lại
    e("gas", IconGroup.TRANSPORT, Icons.Outlined.LocalGasStation, "xang xe do xang petrol fuel gas station"),
    e("car", IconGroup.TRANSPORT, Icons.Outlined.DirectionsCar, "o to xe hoi oto car"),
    e("taxi", IconGroup.TRANSPORT, Icons.Outlined.LocalTaxi, "grab taxi be gojek goi xe ride"),
    e("motorbike", IconGroup.TRANSPORT, Icons.Outlined.TwoWheeler, "xe may xe dien motorbike scooter"),
    e("bike", IconGroup.TRANSPORT, Icons.Outlined.DirectionsBike, "xe dap bicycle bike"),
    e("bus", IconGroup.TRANSPORT, Icons.Outlined.DirectionsBus, "xe buyt xe khach bus"),
    e("train", IconGroup.TRANSPORT, Icons.Outlined.Train, "tau hoa metro tau dien train subway"),
    e("flight", IconGroup.TRANSPORT, Icons.Outlined.Flight, "may bay ve may bay chuyen bay flight airplane"),
    e("parking", IconGroup.TRANSPORT, Icons.Outlined.LocalParking, "gui xe do xe parking"),
    e("car_repair", IconGroup.TRANSPORT, Icons.Outlined.CarRepair, "bao duong sua xe thay nhot rua xe maintenance repair"),
    e("toll", IconGroup.TRANSPORT, Icons.Outlined.Toll, "phi cau duong tram thu phi bot etc toll road"),
    // Nhà cửa
    e("home", IconGroup.HOME, Icons.Outlined.Home, "nha thue nha tro tien nha home rent house"),
    e("apartment", IconGroup.HOME, Icons.Outlined.Apartment, "chung cu can ho apartment"),
    e("electric", IconGroup.HOME, Icons.Outlined.Bolt, "dien tien dien electric power"),
    e("water", IconGroup.HOME, Icons.Outlined.WaterDrop, "nuoc tien nuoc water"),
    e("wifi", IconGroup.HOME, Icons.Outlined.Wifi, "wifi internet mang"),
    e("phone", IconGroup.HOME, Icons.Outlined.PhoneAndroid, "dien thoai nap tien phone mobile"),
    e("tv", IconGroup.HOME, Icons.Outlined.Tv, "tivi truyen hinh tv cap"),
    e("furniture", IconGroup.HOME, Icons.Outlined.Chair, "noi that do dung furniture"),
    e("cleaning", IconGroup.HOME, Icons.Outlined.CleaningServices, "don dep ve sinh giup viec cleaning"),
    e("repair", IconGroup.HOME, Icons.Outlined.Build, "sua chua do nghe repair tools"),
    e("bill", IconGroup.HOME, Icons.Outlined.Receipt, "hoa don bill phi receipt"),
    e("insurance", IconGroup.HOME, Icons.Outlined.Shield, "bao hiem insurance an ninh"),
    e("subscription", IconGroup.HOME, Icons.Outlined.Subscriptions, "dang ky goi thang netflix spotify icloud youtube subscription"),
    e("garden", IconGroup.HOME, Icons.Outlined.Yard, "cay canh lam vuon hoa garden plants"),
    // Mua sắm
    e("shopping_bag", IconGroup.SHOPPING, Icons.Outlined.ShoppingBag, "mua sam shopping tui"),
    e("cart", IconGroup.SHOPPING, Icons.Outlined.ShoppingCart, "gio hang cart online shopee lazada tiki"),
    e("store", IconGroup.SHOPPING, Icons.Outlined.Storefront, "cua hang store shop"),
    e("clothes", IconGroup.SHOPPING, Icons.Outlined.Checkroom, "quan ao thoi trang clothes fashion"),
    e("watch", IconGroup.SHOPPING, Icons.Outlined.Watch, "dong ho watch"),
    e("diamond", IconGroup.SHOPPING, Icons.Outlined.Diamond, "trang suc vang kim cuong jewelry gold"),
    e("laptop", IconGroup.SHOPPING, Icons.Outlined.Laptop, "may tinh laptop cong nghe computer"),
    e("headphones", IconGroup.SHOPPING, Icons.Outlined.Headphones, "tai nghe am thanh headphones"),
    e("camera", IconGroup.SHOPPING, Icons.Outlined.CameraAlt, "may anh camera chup anh"),
    e("beauty", IconGroup.SHOPPING, Icons.Outlined.Spa, "lam dep my pham spa beauty cosmetic"),
    e("haircut", IconGroup.SHOPPING, Icons.Outlined.ContentCut, "cat toc salon haircut"),
    e("laundry", IconGroup.SHOPPING, Icons.Outlined.LocalLaundryService, "giat ui laundry"),
    // Sức khoẻ, gia đình
    e("hospital", IconGroup.HEALTH, Icons.Outlined.LocalHospital, "benh vien kham benh y te hospital doctor"),
    e("medicine", IconGroup.HEALTH, Icons.Outlined.Medication, "thuoc nha thuoc medicine pharmacy"),
    e("fitness", IconGroup.HEALTH, Icons.Outlined.FitnessCenter, "gym the duc the thao fitness"),
    e("sport", IconGroup.HEALTH, Icons.Outlined.SportsSoccer, "bong da the thao soccer sport"),
    e("school", IconGroup.HEALTH, Icons.Outlined.School, "hoc phi truong lop hoc school tuition"),
    e("book", IconGroup.HEALTH, Icons.Outlined.MenuBook, "sach hoc tap book study"),
    e("kids", IconGroup.HEALTH, Icons.Outlined.ChildCare, "con cai tre em em be kids baby"),
    e("pets", IconGroup.HEALTH, Icons.Outlined.Pets, "thu cung cho meo pets dog cat"),
    e("family", IconGroup.HEALTH, Icons.Outlined.Groups, "gia dinh ban be nhom family friends"),
    e("elderly", IconGroup.HEALTH, Icons.Outlined.Elderly, "bo me ong ba nguoi gia elderly parents"),
    e("tutor", IconGroup.HEALTH, Icons.Outlined.Class, "hoc them gia su khoa hoc lop tutor course class"),
    e("checkup", IconGroup.HEALTH, Icons.Outlined.HealthAndSafety, "kham suc khoe bao hiem y te checkup health insurance"),
    // Giải trí
    e("movie", IconGroup.FUN, Icons.Outlined.Movie, "phim xem phim rap movie cinema"),
    e("game", IconGroup.FUN, Icons.Outlined.SportsEsports, "game choi game giai tri esports"),
    e("music", IconGroup.FUN, Icons.Outlined.MusicNote, "nhac am nhac spotify music"),
    e("travel", IconGroup.FUN, Icons.Outlined.BeachAccess, "du lich nghi mat bien travel beach"),
    e("hotel", IconGroup.FUN, Icons.Outlined.Hotel, "khach san nha nghi hotel"),
    e("celebration", IconGroup.FUN, Icons.Outlined.Celebration, "tiec le hoi sinh nhat party celebration"),
    e("gift", IconGroup.FUN, Icons.Outlined.CardGiftcard, "qua tang mung tuoi li xi gift"),
    e("charity", IconGroup.FUN, Icons.Outlined.VolunteerActivism, "tu thien quyen gop tu thien charity donate"),
    e("temple", IconGroup.FUN, Icons.Outlined.TempleBuddhist, "chua cung le thap huong ram thang gieng temple pagoda"),
    e("wedding", IconGroup.FUN, Icons.Outlined.Church, "dam cuoi dam hoi hieu hi phong bi wedding funeral"),
    e("park", IconGroup.FUN, Icons.Outlined.Park, "cong vien da ngoai park outdoor"),
    e("art", IconGroup.FUN, Icons.Outlined.Palette, "ve nghe thuat so thich art hobby"),
    // Công việc, thu nhập
    e("work", IconGroup.WORK, Icons.Outlined.Work, "cong viec luong viec lam work job"),
    e("business", IconGroup.WORK, Icons.Outlined.Business, "cong ty kinh doanh business company"),
    e("salary", IconGroup.WORK, Icons.Outlined.Payments, "luong tien luong salary payments"),
    e("bonus", IconGroup.WORK, Icons.Outlined.Redeem, "thuong bonus"),
    e("freelance", IconGroup.WORK, Icons.Outlined.Laptop, "lam them freelance job phu"),
    e("trending_up", IconGroup.WORK, Icons.Outlined.TrendingUp, "dau tu lai co phieu tang invest profit"),
    e("sell", IconGroup.WORK, Icons.Outlined.Sell, "ban hang ban do sell"),
    e("shipping", IconGroup.WORK, Icons.Outlined.LocalShipping, "van chuyen giao hang ship delivery"),
    e("inventory", IconGroup.WORK, Icons.Outlined.Inventory2, "hang hoa kho inventory"),
    // Tiền, ví
    e("wallet", IconGroup.MONEY, Icons.Outlined.AccountBalanceWallet, "vi tien wallet"),
    e("cash", IconGroup.MONEY, Icons.Outlined.Payments, "tien mat cash"),
    e("money", IconGroup.MONEY, Icons.Outlined.Paid, "tien money coin"),
    e("bank", IconGroup.MONEY, Icons.Outlined.AccountBalance, "ngan hang the ngan hang bank atm"),
    e("credit_card", IconGroup.MONEY, Icons.Outlined.CreditCard, "the tin dung tra sau credit card"),
    e("savings", IconGroup.MONEY, Icons.Outlined.Savings, "tiet kiem heo dat savings piggy"),
    e("loan", IconGroup.MONEY, Icons.Outlined.RequestQuote, "vay no cho vay loan debt"),
    e("percent", IconGroup.MONEY, Icons.Outlined.Percent, "lai suat phan tram percent interest"),
    e("fee", IconGroup.MONEY, Icons.Outlined.CurrencyExchange, "phi ngan hang phi chuyen khoan doi tien ty gia fee exchange"),
    e("tax", IconGroup.MONEY, Icons.Outlined.RequestPage, "thue nop thue thue thu nhap tax"),
    e("loyalty", IconGroup.MONEY, Icons.Outlined.Loyalty, "tich diem uu dai loyalty voucher"),
    e("security", IconGroup.MONEY, Icons.Outlined.Lock, "bao mat khoa an toan lock security"),
    // Khác
    e("category", IconGroup.OTHER, Icons.Outlined.Category, "khac danh muc other category"),
    e("more", IconGroup.OTHER, Icons.Outlined.MoreHoriz, "khac more other"),
    e("star", IconGroup.OTHER, Icons.Outlined.Star, "ngoi sao yeu thich star favorite"),
    e("heart", IconGroup.OTHER, Icons.Outlined.FavoriteBorder, "yeu thich tinh yeu heart love"),
    e("flag", IconGroup.OTHER, Icons.Outlined.Flag, "muc tieu co flag goal"),
    e("lightbulb", IconGroup.OTHER, Icons.Outlined.Lightbulb, "y tuong lightbulb idea"),
)
