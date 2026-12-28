# OpenCV Java bindings are accessed from native code by name.
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# ML Kit text recognition
-keep class com.google.mlkit.vision.text.** { *; }
-dontwarn com.google.mlkit.vision.text.**

# Room generated implementations
-keep class * extends androidx.room.RoomDatabase { *; }
