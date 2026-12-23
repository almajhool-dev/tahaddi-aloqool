# Keep Gson models and API DTOs
-keep class com.tahaddi.aloqool.data.model.** { *; }
-keep class com.tahaddi.aloqool.data.local.LocalQuestion { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Keep Socket.IO & Engine.IO
-keep class io.socket.** { *; }
-dontwarn io.socket.**

# Keep WebRTC native JNI methods
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Strip all debug/info/verbose Android Log calls in Release builds for security
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}

# Keep OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
