# The Kotlin API/data classes carry no reflective serialization. Keep R8 on
# for release builds and preserve the entry point and HTTP API DTO fields.
-keep class com.eventlowop.zerotier_magisk_app.MainActivity { *; }
-keep class com.eventlowop.zerotier_magisk_app.data.** { *; }
-dontwarn org.conscrypt.**
