# Aggressive R8 Full-Mode Obfuscation & Shrinking
-repackageclasses 'x'
-allowaccessmodification
-optimizationpasses 5
-renamesourcefileattribute SourceFile

# Keep Gson / Firestore data models & local question deserialization
-keep class com.tahaddi.aloqool.data.model.** { *; }
-keep class com.tahaddi.aloqool.data.local.LocalQuestion { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Keep Socket.IO & Engine.IO
-keep class io.socket.** { *; }
-dontwarn io.socket.**

# Keep WebRTC native JNI bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Strip ALL Android Log calls in Release builds (zero telemetry/debug leakage)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Keep OkHttp / Kotlin Coroutines
-dontwarn okhttp3.**
-dontwarn okio.**
