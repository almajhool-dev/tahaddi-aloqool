package com.tahaddi.aloqool.service

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.speech.tts.TextToSpeech
import android.util.Base64
import java.io.File
import java.util.Locale

data class DialectVoicePack(
    val code: String,
    val labelAr: String,
    val labelEn: String,
    val localeTag: String,
    val correctPhrases: List<String>,
    val wrongPhrases: List<String>,
    val winPhrases: List<String>,
    val lossPhrases: List<String>,
    val matchStartPhrases: List<String>,
    val levelUpPhrases: List<String>,
    val nativeHumanPackNoteAr: String
)

/**
 * Multi-Dialect Voice Feedback Engine with 100% Honesty Guarantee.
 * Priority 1: Plays genuine studio-recorded human dialect audio clips (`.m4a`/`.mp3`) synced from Owner Voice Studio.
 * Priority 2: Falls back to on-device Android TTS reading authentic dialect phrases — NEVER claims generic MSA TTS
 * is an authentic Iraqi human actor!
 */
class DialectVoiceManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    var enabled: Boolean = true
    var activeDialectCode: String = "iq"

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
            }
        }
    }

    fun voicePackDir(dialectCode: String = activeDialectCode): File =
        File(context.cacheDir, "voice_packs/${dialectCode.lowercase()}").apply { mkdirs() }

    fun findRecordedClip(dialectCode: String, eventKey: String): File? {
        val dir = voicePackDir(dialectCode)
        val m4a = File(dir, "$eventKey.m4a")
        if (m4a.exists() && m4a.length() > 800L) return m4a
        val mp3 = File(dir, "$eventKey.mp3")
        if (mp3.exists() && mp3.length() > 800L) return mp3
        return null
    }

    fun installedClipCount(dialectCode: String = activeDialectCode): Int =
        ALL_EVENT_KEYS.count { findRecordedClip(dialectCode, it) != null }

    fun hasAuthenticHumanPack(dialectCode: String = activeDialectCode): Boolean =
        installedClipCount(dialectCode) > 0

    fun honestStatusBadgeAr(dialectCode: String = activeDialectCode): String {
        val count = installedClipCount(dialectCode)
        return if (count > 0) {
            "صوت بشري مسجّل مفعّل ($count/${ALL_EVENT_KEYS.size} مقاطع أصلية من استوديو المالك)"
        } else if (dialectCode == "iq") {
            "محرك نطق الجهاز (عبارات عراقية عبر TTS فصحى — ليس صوتاً عراقياً بشرياً أصلياً بعد؛ يمكنك تسجيل/رفع صوت عراقي حقيقي من استوديو المالك أو ربط Azure ar-IQ بموافقتك)"
        } else {
            packByCode(dialectCode).nativeHumanPackNoteAr
        }
    }

    fun speakEvent(eventKey: String) {
        if (!enabled) return
        val pack = packByCode(activeDialectCode)

        // Priority 1: Genuine studio-recorded human dialect clip (zero latency, 100% authentic Iraqi accent!)
        val recorded = findRecordedClip(pack.code, eventKey)
        if (recorded != null) {
            playLocalAudioFile(recorded)
            return
        }

        // Priority 2: On-device Android TTS fallback reading the exact dialect phrase
        if (!ttsReady) return
        val phrase = phraseForEvent(pack, eventKey) ?: return
        speakWithTts(phrase, pack.localeTag, "tahaddi_${eventKey}_${System.currentTimeMillis()}")
    }

    fun speakWinnerAnnouncement(winnerName: String, phoneticOverride: String? = null) {
        if (!enabled) return
        val safeName = sanitizeSpeakableName(phoneticOverride?.takeIf { it.isNotBlank() } ?: winnerName)
        // If no safe speakable name and an authentic recorded win clip exists, play the human clip!
        if (safeName == null) {
            val recorded = findRecordedClip(activeDialectCode, "win")
            if (recorded != null) {
                playLocalAudioFile(recorded)
                return
            }
        }
        if (!ttsReady) return
        val pack = packByCode(activeDialectCode)
        val phrase = if (safeName != null) {
            if (activeDialectCode == "en") "Congratulations, $safeName won the challenge!"
            else "مبروك، فاز $safeName بالتحدي"
        } else {
            pack.winPhrases.first()
        }
        speakWithTts(phrase, pack.localeTag, "tahaddi_win_${System.currentTimeMillis()}")
    }

    private fun speakWithTts(phrase: String, localeTag: String, utteranceId: String) {
        runCatching {
            val engine = tts ?: return
            val targetLocale = Locale.forLanguageTag(localeTag)
            val availability = engine.isLanguageAvailable(targetLocale)
            engine.language = if (availability >= TextToSpeech.LANG_AVAILABLE) {
                targetLocale
            } else {
                if (localeTag.startsWith("ar")) Locale("ar") else Locale.US
            }
            engine.setSpeechRate(1.01f)
            engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        }
    }

    fun startStudioRecording(dialectCode: String, eventKey: String): Boolean {
        stopStudioRecording(discard = true)
        return runCatching {
            val outFile = File(voicePackDir(dialectCode), "${eventKey}_rec.m4a")
            recordingFile = outFile
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(24000)
            mr.setAudioEncodingBitRate(48000)
            mr.setMaxDuration(8000) // Cap studio clips at 8 seconds (~48 KB)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            true
        }.getOrDefault(false)
    }

    /**
     * Stops recording and returns Base64-encoded M4A clip ready for Firestore `voice_packs/{dialect}`,
     * while also installing it locally as the active clip!
     */
    fun stopStudioRecording(discard: Boolean = false, targetDialect: String = activeDialectCode, eventKey: String = "correct"): String? {
        val mr = recorder
        recorder = null
        val file = recordingFile
        recordingFile = null
        runCatching { mr?.stop() }
        runCatching { mr?.release() }
        if (discard || file == null || !file.exists() || file.length() < 800L) {
            runCatching { file?.delete() }
            return null
        }
        val dest = File(voicePackDir(targetDialect), "$eventKey.m4a")
        file.copyTo(dest, overwrite = true)
        runCatching { file.delete() }
        return runCatching {
            val bytes = dest.readBytes()
            if (bytes.size > 120_000) return null // Keep Firestore voice pack document compact
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun playLocalAudioFile(file: File) {
        runCatching {
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { it.release() }
                prepare()
                start()
            }
        }
    }

    fun release() {
        stopStudioRecording(discard = true)
        runCatching { mediaPlayer?.release() }
        runCatching { tts?.stop(); tts?.shutdown() }
    }

    companion object {
        val ALL_EVENT_KEYS = listOf("correct", "wrong", "win", "loss", "match_start", "level_up")

        fun eventLabelAr(eventKey: String): String = when (eventKey) {
            "correct" -> "إجابة صحيحة — «جوابك صحيح، عاشت إيدك»"
            "wrong" -> "إجابة خاطئة — «جوابك غلط، حاول مرة ثانية»"
            "win" -> "الفوز — «مبروك، فزت بالتحدي»"
            "loss" -> "الخسارة — «للأسف خسرت هالمرة، حاول مرة ثانية»"
            "match_start" -> "بداية المباراة — «يلا نبدأ التحدي»"
            "level_up" -> "ترقية المستوى — «مبروك عليك، ارتفع مستواك»"
            else -> eventKey
        }

        fun phraseForEvent(pack: DialectVoicePack, eventKey: String): String? = when (eventKey) {
            "correct" -> pack.correctPhrases.firstOrNull()
            "wrong" -> pack.wrongPhrases.firstOrNull()
            "win" -> pack.winPhrases.firstOrNull()
            "loss" -> pack.lossPhrases.firstOrNull()
            "match_start" -> pack.matchStartPhrases.firstOrNull()
            "level_up" -> pack.levelUpPhrases.firstOrNull()
            else -> null
        }

        fun sanitizeSpeakableName(raw: String): String? {
            val cleaned = raw.trim().replace(Regex("[^\\p{L}\\s]"), " ").replace(Regex("\\s+"), " ").trim()
            if (cleaned.length < 2 || cleaned.length > 30) return null
            val hasArabic = cleaned.any { it in '\u0600'..'\u06FF' }
            val hasLatin = cleaned.any { it in 'a'..'z' || it in 'A'..'Z' }
            if (hasArabic && hasLatin) return null
            if (hasLatin && cleaned.none { it.lowercaseChar() in setOf('a', 'e', 'i', 'o', 'u', 'y') }) return null
            return cleaned
        }

        val dialects = listOf(
            DialectVoicePack(
                code = "iq",
                labelAr = "العراقية (عبارات عراقية)",
                labelEn = "Iraqi Arabic",
                localeTag = "ar-IQ",
                correctPhrases = listOf("جوابك صحيح، عاشت إيدك", "بطل! إجابة صحيحة مية بالمية"),
                wrongPhrases = listOf("جوابك غلط، حاول مرة ثانية", "لا تضوج، الجاية إلك إن شاء الله"),
                winPhrases = listOf("مبروك، فزت بالتحدي، تستاهل"),
                lossPhrases = listOf("للأسف خسرت هالمرة، حاول مرة ثانية"),
                matchStartPhrases = listOf("يلا نبدأ التحدي"),
                levelUpPhrases = listOf("مبروك عليك، ارتفع مستواك"),
                nativeHumanPackNoteAr = "يقرأ العبارات العراقية عبر محرك الجهاز (TTS فصحى)، ويمكن للمالك تسجيل/نشر صوت عراقي بشري حقيقي من لوحة التحكم أو ربط Azure ar-IQ-BasselNeural بموافقتك."
            ),
            DialectVoicePack(
                code = "sa",
                labelAr = "السعودية والخليجية",
                labelEn = "Saudi / Gulf Arabic",
                localeTag = "ar-SA",
                correctPhrases = listOf("كفو! جوابك صحيح", "أحسنت يا بطل، إجابة صحيحة"),
                wrongPhrases = listOf("إجابة خاطئة، حاول المرة الجاية"),
                winPhrases = listOf("ألف مبروك الفوز! تستاهل الكأس"),
                lossPhrases = listOf("هاردلك، الجايات أحلى بإذن الله"),
                matchStartPhrases = listOf("يلا نبدأ التحدي يا أبطال"),
                levelUpPhrases = listOf("مبروك! ارتفع مستواك"),
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات الخليجية مع إمكانية إضافة حزمة صوتية بشرية مسجلة."
            ),
            DialectVoicePack(
                code = "eg",
                labelAr = "المصرية",
                labelEn = "Egyptian Arabic",
                localeTag = "ar-EG",
                correctPhrases = listOf("برافو عليك! إجابتك صح مية في المية"),
                wrongPhrases = listOf("للأسف إجابة غلط، جرب تاني"),
                winPhrases = listOf("مبروك يا بطل! كسبت التحدي"),
                lossPhrases = listOf("معلش، تتعوض في المباراة الجاية"),
                matchStartPhrases = listOf("يلا بينا نبدأ التحدي"),
                levelUpPhrases = listOf("مبروك عليك! مستواك ارتفع"),
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات المصرية مع إمكانية إضافة حزمة صوتية بشرية مسجلة."
            ),
            DialectVoicePack(
                code = "jo",
                labelAr = "الأردنية والشامية",
                labelEn = "Jordanian / Levantine",
                localeTag = "ar-JO",
                correctPhrases = listOf("يسعد دينك! جوابك صح"),
                wrongPhrases = listOf("إجابة مش صحيحة، جرب مرة ثانية"),
                winPhrases = listOf("مبروك الفوز يا نشمي!"),
                lossPhrases = listOf("خيرها بغيرها، المرة الجاية إلك"),
                matchStartPhrases = listOf("يلا نبلش التحدي"),
                levelUpPhrases = listOf("مبروك! ارتفع مستواك"),
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات الشامية."
            ),
            DialectVoicePack(
                code = "ma",
                labelAr = "المغاربية",
                labelEn = "Maghrebi Arabic",
                localeTag = "ar-MA",
                correctPhrases = listOf("تبارك الله عليك! جواب صحيح"),
                wrongPhrases = listOf("جواب خاطئ، حاول مرة أخرى"),
                winPhrases = listOf("مبروك عليك الفوز!"),
                lossPhrases = listOf("ماشي مشكل، المرة الجاية تربح"),
                matchStartPhrases = listOf("يلا نبدأ التحدي"),
                levelUpPhrases = listOf("مبروك! ارتفع مستواك"),
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات المغاربية."
            ),
            DialectVoicePack(
                code = "en",
                labelAr = "الإنجليزية (English)",
                labelEn = "English (Natural)",
                localeTag = "en-US",
                correctPhrases = listOf("Correct answer! Great job!"),
                wrongPhrases = listOf("Wrong answer, try again next round."),
                winPhrases = listOf("Congratulations! You won the challenge!"),
                lossPhrases = listOf("Tough match! Better luck next time."),
                matchStartPhrases = listOf("Let's start the challenge!"),
                levelUpPhrases = listOf("Congratulations! You leveled up!"),
                nativeHumanPackNoteAr = "Uses native English TTS engine."
            )
        )

        fun packByCode(code: String?): DialectVoicePack =
            dialects.find { it.code.equals(code, ignoreCase = true) } ?: dialects.first()

        fun defaultDialectForCountry(countryIso: String?): String = when (countryIso?.uppercase()) {
            "IQ" -> "iq"
            "SA", "AE", "KW", "QA", "BH", "OM" -> "sa"
            "EG", "SD" -> "eg"
            "JO", "SY", "LB", "PS" -> "jo"
            "MA", "DZ", "TN", "LY" -> "ma"
            else -> "en"
        }
    }
}
