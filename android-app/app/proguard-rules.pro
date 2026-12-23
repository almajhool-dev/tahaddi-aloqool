# Keep Gson models and API DTOs
-keep class com.tahaddi.aloqool.data.model.** { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Keep Socket.IO & Engine.IO
-keep class io.socket.** { *; }
-dontwarn io.socket.**

# Keep WebRTC native JNI methods
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
