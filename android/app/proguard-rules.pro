# UniFFI gọi vào Rust bằng JNA qua phản chiếu: không được đổi tên hay xoá các lớp này.
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.* { public *; }
-keep class uniffi.** { *; }
-dontwarn java.awt.**
