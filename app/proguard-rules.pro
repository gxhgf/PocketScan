# OpenCV Java bindings + JNI
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Keep model/data classes used through reflection-less serialization
-keepclassmembers class com.pocketscan.app.model.** { *; }
