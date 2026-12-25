package com.tahaddi.aloqool.service

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File
import java.io.FileOutputStream

/**
 * Pure Kotlin Event Registry for VOICE STUDIO (Section 3 — Personal Voice Clips, JVM Unit-Testable).
 * Covers all 11 requested game/social events + per-game scopes (ALL, QUIZ, DOMINO, LUDO, BILLIARDS).
 * Strictly preserves the user's REAL recorded or uploaded voice (ZERO forced AI voice conversion!).
 */
data class VoiceStudioEventSpec(
    val id: String,
    val titleAr: String,
    val exampleAr: String
)

object VoiceStudioCatalog {
    val supportedExtensions = setOf("mp3", "wav", "m4a", "aac", "ogg", "3gp")

    val gameScopes: List<Pair<String, String>> = listOf(
        "ALL" to "جميع الألعاب (افتراضي)",
        "QUIZ" to "تحدّي الأسئلة",
        "DOMINO" to "الدومنة PRO",
        "LUDO" to "اللودو PRO",
        "BILLIARDS" to "البليارد 8-Ball"
    )

    val events: List<VoiceStudioEventSpec> = listOf(
        VoiceStudioEventSpec("correct_answer", "إجابة صحيحة", "مثال: «جوابك صحيح، عاشت إيدك!»"),
        VoiceStudioEventSpec("wrong_answer", "إجابة خاطئة", "مثال: «جوابك خطأ، حاول مرة ثانية»"),
        VoiceStudioEventSpec("match_win", "الفوز بالمباراة", "مثال: «مبروك، أنت الفائز البطل!»"),
        VoiceStudioEventSpec("match_lose", "الخسارة بالمباراة", "مثال: «للأسف خسرت، حظ أوفر بالجاية»"),
        VoiceStudioEventSpec("match_start", "بداية المباراة", "مثال: «بسم الله، بدأ التحدي!»"),
        VoiceStudioEventSpec("match_end", "نهاية المباراة", "مثال: «انتهت الجولة — أحسنتم جميعاً»"),
        VoiceStudioEventSpec("friend_joined", "دخول صديق", "مثال: «يا هلا بصديقك نورت الغرفة!»"),
        VoiceStudioEventSpec("friend_left", "خروج صديق", "مثال: «غادر صديقك الغرفة»"),
        VoiceStudioEventSpec("achievement_unlocked", "الحصول على إنجاز", "مثال: «إنجاز أسطوري جديد!»"),
        VoiceStudioEventSpec("level_up", "ارتفاع المستوى", "مثال: «ارتفع مستواك — بطل!»"),
        VoiceStudioEventSpec("invite_received", "استقبال دعوة", "مثال: «عندك دعوة تحدي جديدة!»")
    )

    fun isSupportedAudioFormat(fileNameOrMime: String?): Boolean {
        val low = fileNameOrMime.orEmpty().lowercase()
        if (low.startsWith("audio/")) return true
        val ext = low.substringAfterLast('.', "")
        return ext in supportedExtensions
    }

    fun clipKey(gameScope: String, eventId: String): String =
        "${gameScope.uppercase().ifBlank { "ALL" }}_${eventId.lowercase().trim()}"
}

/**
 * VOICE STUDIO Runtime Manager (Android):
 * - Record real voice directly from device microphone (AAC/M4A 44.1kHz).
 * - Import audio files (MP3, WAV, M4A, AAC, OGG) from device storage.
 * - Per-account isolated storage under `filesDir/voice_studio/{uid}/`.
 * - Single-player overlap prevention so personal clips never talk over each other!
 */
class VoiceStudioManager(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_voice_studio_v11", Context.MODE_PRIVATE)
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var recordingMeta: Triple<String, String, String>? = null // uid, scope, event
    private var activePlayer: MediaPlayer? = null

    private fun userDir(uid: String): File {
        val safeUid = uid.ifBlank { "local_guest" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(File(context.filesDir, "voice_studio"), safeUid).apply { if (!exists()) mkdirs() }
    }

    private fun prefKey(uid: String, gameScope: String, eventId: String): String =
        "clip_${uid.ifBlank { "local_guest" }}_${VoiceStudioCatalog.clipKey(gameScope, eventId)}"

    fun getClipPath(uid: String, gameScope: String, eventId: String): String? {
        val path = prefs.getString(prefKey(uid, gameScope, eventId), null) ?: return null
        return if (File(path).exists() && File(path).length() > 128L) path else null
    }

    fun hasCustomClip(uid: String, gameScope: String, eventId: String): Boolean =
        getClipPath(uid, gameScope, eventId) != null

    fun listConfiguredCount(uid: String): Int {
        var count = 0
        for ((scope, _) in VoiceStudioCatalog.gameScopes) {
            for (ev in VoiceStudioCatalog.events) {
                if (hasCustomClip(uid, scope, ev.id)) count++
            }
        }
        return count
    }

    fun startRecording(uid: String, gameScope: String, eventId: String): Boolean {
        stopRecording(save = false)
        stopPlayback()
        return runCatching {
            val outFile = File(userDir(uid), "${VoiceStudioCatalog.clipKey(gameScope, eventId)}_${System.currentTimeMillis()}.m4a")
            val rec = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(44100)
                setAudioEncodingBitRate(96000)
                setMaxDuration(15_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            recordingFile = outFile
            recordingMeta = Triple(uid, gameScope, eventId)
            true
        }.getOrDefault(false)
    }

    fun stopRecording(save: Boolean = true): String? {
        val rec = recorder
        val file = recordingFile
        val meta = recordingMeta
        recorder = null
        recordingFile = null
        recordingMeta = null
        runCatching { rec?.stop() }
        runCatching { rec?.release() }
        if (!save || file == null || meta == null || !file.exists() || file.length() < 256L) {
            runCatching { file?.delete() }
            return null
        }
        val (uid, scope, eventId) = meta
        // Clean up any previous file for this exact slot
        getClipPath(uid, scope, eventId)?.let { old -> if (old != file.absolutePath) runCatching { File(old).delete() } }
        prefs.edit().putString(prefKey(uid, scope, eventId), file.absolutePath).apply()
        return file.absolutePath
    }

    fun importAudioFromUri(uid: String, gameScope: String, eventId: String, uri: Uri): Result<String> = runCatching {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val ext = when {
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("wav") -> "wav"
            mime.contains("aac") -> "aac"
            mime.contains("ogg") -> "ogg"
            else -> "m4a"
        }
        if (mime.isNotBlank() && !VoiceStudioCatalog.isSupportedAudioFormat(mime)) {
            error("صيغة الملف غير مدعومة — استخدم MP3 أو WAV أو M4A أو AAC")
        }
        val dest = File(userDir(uid), "${VoiceStudioCatalog.clipKey(gameScope, eventId)}_${System.currentTimeMillis()}.$ext")
        context.contentResolver.openInputStream(uri)?.use { input ->
            val maxBytes = 8 * 1024 * 1024 // 8 MB safety cap
            var copied = 0L
            FileOutputStream(dest).use { out ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    copied += n
                    if (copied > maxBytes) {
                        out.close()
                        dest.delete()
                        error("حجم الملف الصوتي كبير جداً (الحد الأقصى 8 ميجابايت)")
                    }
                    out.write(buf, 0, n)
                }
            }
        } ?: error("تعذّر قراءة الملف الصوتي من الجهاز")

        if (dest.length() < 128L) {
            dest.delete()
            error("الملف الصوتي فارغ أو تالف")
        }
        getClipPath(uid, gameScope, eventId)?.let { old -> if (old != dest.absolutePath) runCatching { File(old).delete() } }
        prefs.edit().putString(prefKey(uid, gameScope, eventId), dest.absolutePath).apply()
        dest.absolutePath
    }

    fun deleteClip(uid: String, gameScope: String, eventId: String) {
        getClipPath(uid, gameScope, eventId)?.let { runCatching { File(it).delete() } }
        prefs.edit().remove(prefKey(uid, gameScope, eventId)).apply()
    }

    fun resetAllForUser(uid: String) {
        for ((scope, _) in VoiceStudioCatalog.gameScopes) {
            for (ev in VoiceStudioCatalog.events) {
                deleteClip(uid, scope, ev.id)
            }
        }
    }

    /**
     * Plays the user's personal custom voice clip for `(gameScope, eventId)` — falls back to `("ALL", eventId)`.
     * Returns `true` if a personal clip was found & played, `false` if caller should use default audio.
     */
    fun playForEvent(uid: String, eventId: String, gameScope: String = "ALL", volume: Float = 1.0f): Boolean {
        val path = getClipPath(uid, gameScope, eventId)
            ?: getClipPath(uid, "ALL", eventId)
            ?: return false
        return playPath(path, volume)
    }

    fun previewSlot(uid: String, gameScope: String, eventId: String): Boolean {
        val path = getClipPath(uid, gameScope, eventId) ?: return false
        return playPath(path, 1.0f)
    }

    fun playPath(path: String, volume: Float = 1.0f): Boolean {
        val file = File(path)
        if (!file.exists() || file.length() < 128L) return false
        stopPlayback()
        return runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                val v = volume.coerceIn(0.05f, 1.0f)
                setVolume(v, v)
                setOnCompletionListener {
                    runCatching { it.release() }
                    if (activePlayer === it) activePlayer = null
                }
                setOnErrorListener { p, _, _ ->
                    runCatching { p.release() }
                    if (activePlayer === p) activePlayer = null
                    true
                }
                prepare()
                start()
            }
            activePlayer = mp
            true
        }.getOrDefault(false)
    }

    fun stopPlayback() {
        runCatching { activePlayer?.stop() }
        runCatching { activePlayer?.release() }
        activePlayer = null
    }

    fun release() {
        stopRecording(save = false)
        stopPlayback()
    }
}
