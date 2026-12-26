# Aggressive R8 Full-Mode Obfuscation & Shrinking
-repackageclasses 'x'
-allowaccessmodification
-optimizationpasses 5
-renamesourcefileattribute SourceFile

# Keep Gson / Firestore data models & local vault deserialization (ZERO field-renaming crashes across updates!)
-keep class com.tahaddi.aloqool.data.model.** { *; }
-keep class com.tahaddi.aloqool.data.local.LocalQuestion { *; }
-keep class com.tahaddi.aloqool.data.local.QuestionHistoryRecord { *; }
-keep class com.tahaddi.aloqool.data.local.PlayLearnCardProgress { *; }
-keep class com.tahaddi.aloqool.data.local.SavedStudentLesson { *; }
-keep class com.tahaddi.aloqool.data.local.LessonMetadata { *; }
-keep class com.tahaddi.aloqool.data.local.DominoTile { *; }
-keep class com.tahaddi.aloqool.data.local.DominoState { *; }
-keep class com.tahaddi.aloqool.data.local.DominoMove { *; }
-keep class com.tahaddi.aloqool.data.local.DominoEnd { *; }
-keep class com.tahaddi.aloqool.data.local.LudoState { *; }
-keep class com.tahaddi.aloqool.data.local.LudoDiceStyle { *; }
-keep class com.tahaddi.aloqool.data.local.PoolBall { *; }
-keep class com.tahaddi.aloqool.data.local.PoolShotCommand { *; }
-keep class com.tahaddi.aloqool.data.local.BilliardsState { *; }
-keep class com.tahaddi.aloqool.data.local.LicensedAudioTrack { *; }
-keep class com.tahaddi.aloqool.data.local.ListenSessionDto { *; }
-keep class com.tahaddi.aloqool.data.local.StreamAvailability { *; }
-keep class com.tahaddi.aloqool.data.local.AudioSourceId { *; }
-keep class com.tahaddi.aloqool.data.local.AudioRejectionReason { *; }
-keep class com.tahaddi.aloqool.data.local.AudioSourceHealth { *; }
-keep class com.tahaddi.aloqool.data.local.AudioSearchTelemetrySnapshot { *; }
-keep class com.tahaddi.aloqool.data.local.AudioStreamValidationResult { *; }
-keep class com.tahaddi.aloqool.data.local.AudioQueryIntent { *; }
-keep class com.tahaddi.aloqool.data.local.KnownAudioEntity { *; }
-keep class com.tahaddi.aloqool.data.local.ParsedAudioQuery { *; }
-keep class com.tahaddi.aloqool.data.local.AudioMatchEvaluation { *; }
-keep class com.tahaddi.aloqool.data.local.AudioDiscoveryResult { *; }
-keep class com.tahaddi.aloqool.data.local.ArtistAlbumGroup { *; }
-keep class com.tahaddi.aloqool.data.local.ArtistProfileBundle { *; }
-keep class com.tahaddi.aloqool.data.local.ProviderBatch { *; }
-keep class com.tahaddi.aloqool.service.UserAudioPlaylist { *; }
-keep class com.tahaddi.aloqool.service.AudioRepeatMode { *; }
-keep class com.tahaddi.aloqool.service.GlobalAudioUiState { *; }
-keep class com.tahaddi.aloqool.service.HealthEventRecord { *; }
-keep class com.tahaddi.aloqool.service.CrashSnapshot { *; }
-keepattributes Signature
-keepattributes *Annotation*

# Keep Socket.IO & Engine.IO
-keep class io.socket.** { *; }
-dontwarn io.socket.**

# Keep WebRTC native JNI bindings
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# Keep Tesseract 5 LSTM & Leptonica native JNI bindings
-keep class com.googlecode.tesseract.** { *; }
-keep class com.googlecode.leptonica.** { *; }
-dontwarn com.googlecode.tesseract.**
-dontwarn com.googlecode.leptonica.**

# Keep PDFBox-Android text extraction
-keep class com.tom_roush.pdfbox.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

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
