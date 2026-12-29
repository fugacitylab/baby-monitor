# Keep model classes and protocol structures intact
-keep class com.babymonitor.app.model.** { *; }
-keep class com.babymonitor.app.network.** { *; }

# Keep ZXing core
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
