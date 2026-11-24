# UniFFI gọi vào Rust bằng JNA qua phản chiếu: không được đổi tên hay xoá các lớp này.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.* { public *; }
-keep class uniffi.** { *; }
-dontwarn java.awt.**

# WorkManager dùng Room và tạo lớp qua phản chiếu: không được xoá hàm dựng không tham số
# (thiếu thì app crash ngay khi khởi động: NoSuchMethodException WorkDatabase_Impl.<init>).
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# ML Kit tìm bộ nhận dạng chữ qua các lớp đăng ký (registrar) bằng phản chiếu: R8 xoá / đổi tên làm quét biên lai
# báo NullPointerException ở MultiFlavorDetectorCreator trên bản release.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-keep class com.google.android.odml.** { *; }
-dontwarn com.google.mlkit.**
