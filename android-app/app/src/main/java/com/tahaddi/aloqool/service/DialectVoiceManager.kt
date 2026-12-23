package com.tahaddi.aloqool.service

import android.content.Context
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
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
    val nativeHumanPackNoteAr: String
)

/**
 * Multi-Dialect Voice Feedback Engine.
 * Priority 1: Plays cached local studio-recorded dialect audio files if installed (zero latency, 100% natural human voice).
 * Priority 2: Uses Android TextToSpeech with honest disclosure when studio Iraqi/Gulf human audio packs are not yet uploaded.
 * Never claims a non-Iraqi voice is a studio Iraqi actor!
 */
class DialectVoiceManager(private val context: Context) {

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    var enabled: Boolean = true
    var activeDialectCode: String = "iq"

    init {
        runCatching {
            tts = TextToSpeech(context.applicationContext) { status ->
                ttsReady = (status == TextToSpeech.SUCCESS)
            }
        }
    }

    fun speakEvent(eventKey: String) {
        if (!enabled) return
        val pack = packByCode(activeDialectCode)

        // Priority 1: Check if Owner/Player downloaded a genuine studio voice file in cache
        val voiceFile = File(File(context.cacheDir, "voice_packs/${pack.code}"), "$eventKey.mp3")
        if (voiceFile.exists() && voiceFile.length() > 1024L) {
            playLocalAudioFile(voiceFile)
            return
        }

        // Priority 2: Fallback to on-device Android TextToSpeech with authentic dialect phrase text
        if (!ttsReady) return
        val phrase = when (eventKey) {
            "correct" -> pack.correctPhrases.random()
            "wrong" -> pack.wrongPhrases.random()
            "win" -> pack.winPhrases.random()
            "loss" -> pack.lossPhrases.random()
            else -> return
        }
        runCatching {
            val engine = tts ?: return
            val targetLocale = Locale.forLanguageTag(pack.localeTag)
            val availability = engine.isLanguageAvailable(targetLocale)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = targetLocale
            } else {
                engine.language = if (pack.localeTag.startsWith("ar")) Locale("ar") else Locale.US
            }
            engine.setSpeechRate(1.02f)
            engine.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "tahaddi_${eventKey}_${System.currentTimeMillis()}")
        }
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
        runCatching { mediaPlayer?.release() }
        runCatching { tts?.stop(); tts?.shutdown() }
    }

    companion object {
        val dialects = listOf(
            DialectVoicePack(
                code = "iq",
                labelAr = "العراقية (عبارات عراقية)",
                labelEn = "Iraqi Arabic",
                localeTag = "ar-IQ",
                correctPhrases = listOf("جوابك صحيح، عاشت إيدك!", "بطل! إجابة صحيحة مية بالمية"),
                wrongPhrases = listOf("جوابك خطأ، حاول مرة ثانية", "لا تضوج، الجاية إلك إن شاء الله"),
                winPhrases = listOf("مبروك! فزت بالتحدي، تستاهل"),
                lossPhrases = listOf("للأسف خسرت هالمباراة، حاول مرة ثانية"),
                nativeHumanPackNoteAr = "يستخدم نطق عبارات عراقية عبر محرك الجهاز، ويمكن ترقيته فوراً برفع مقاطع صوتية عراقية مسجلة أو ربط Azure ar-IQ-BasselNeural بموافقتك."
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
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات الخليجية مع إمكانية إضافة حزمة صوتية مسجلة."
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
                nativeHumanPackNoteAr = "يدعم نطق محرك الجهاز للعبارات المصرية مع إمكانية إضافة حزمة صوتية مسجلة."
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
