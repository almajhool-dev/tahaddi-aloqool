package com.tahaddi.aloqool.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.*
import kotlin.random.Random

/**
 * 150-Sound Organized Button & Game Interaction SFX Library (Section 4 — Pure JVM Testable Catalog!).
 *
 * 10 Categories × 15 Unique Acoustic Synthesis Presets = EXACTLY 150 Distinct Sound Effects (`sfx_001`..`sfx_150`)!
 * - Zero APK bloat (synthesizes crisp 16-bit 22.05kHz PCM on demand with lightweight LRU cache!).
 * - Built-in Overlap Guard prevents sounds stacking noisily during rapid taps!
 * - Supports Master Volume, Global Mute, per-action assignment, and Admin default preset selection!
 */
data class SfxPreset(
    val id: String,
    val number: Int, // 1..150
    val categoryId: String,
    val titleAr: String,
    val freqStartHz: Double,
    val freqEndHz: Double,
    val harmonicRatio: Double,
    val durationMs: Int,
    val decayRate: Double,
    val waveform: String, // SINE, TRI, SQUARE_SOFT, CHORD, WOOD, NOISE_CLICK
    val noiseMix: Double = 0.0,
    val secondHitDelayMs: Int = 0
)

object Sfx150Catalog {
    val categories: List<Pair<String, String>> = listOf(
        "clicks" to "أزرار ولمس (15)",
        "navigation" to "فتح الصفحات والتنقل (15)",
        "modals" to "النوافذ والتنبيهات (15)",
        "messaging" to "الرسائل والدردشة (15)",
        "victory" to "الفوز والانتصار (15)",
        "defeat" to "الخسارة والخطأ (15)",
        "domino" to "الدومنة والطاولة (15)",
        "ludo" to "اللودو والنرد (15)",
        "billiards" to "البليارد والفيزياء (15)",
        "rewards" to "النقاط والإنجازات (15)"
    )

    val assignableActions: List<Pair<String, String>> = listOf(
        "button_click" to "ضغط زر عام",
        "page_open" to "فتح صفحة",
        "modal_close" to "إغلاق نافذة",
        "msg_send" to "إرسال رسالة",
        "msg_receive" to "استقبال رسالة",
        "win" to "الفوز",
        "lose" to "الخسارة",
        "game_start" to "تشغيل لعبة",
        "dice_roll" to "رمي النرد",
        "domino_place" to "وضع حجر الدومنة",
        "pool_strike" to "ضرب كرة البليارد",
        "points_gain" to "الحصول على نقاط",
        "achievement" to "فتح إنجاز"
    )

    val all150: List<SfxPreset> by lazy { buildAll150() }

    fun byId(id: String): SfxPreset? = all150.firstOrNull { it.id == id }
    fun byCategory(categoryId: String): List<SfxPreset> =
        if (categoryId == "all") all150 else all150.filter { it.categoryId == categoryId }

    fun defaultPresetIdForAction(actionKey: String): String = when (actionKey) {
        "button_click" -> "sfx_001"
        "page_open" -> "sfx_016"
        "modal_close" -> "sfx_031"
        "msg_send" -> "sfx_046"
        "msg_receive" -> "sfx_050"
        "win" -> "sfx_061"
        "lose" -> "sfx_076"
        "game_start" -> "sfx_065"
        "dice_roll" -> "sfx_106"
        "domino_place" -> "sfx_091"
        "pool_strike" -> "sfx_121"
        "points_gain" -> "sfx_136"
        "achievement" -> "sfx_140"
        else -> "sfx_001"
    }

    /**
     * Synthesizes crisp 16-bit mono PCM samples for any of the 150 presets (pure Kotlin, JVM-testable!).
     */
    fun synthesizePcm(preset: SfxPreset, sampleRate: Int = 22050): ShortArray {
        val n = ((sampleRate * preset.durationMs) / 1000.0).toInt().coerceIn(320, sampleRate)
        val out = ShortArray(n)
        val rng = Random(preset.number * 997)
        val secondOffsetSec = preset.secondHitDelayMs / 1000.0

        for (i in 0 until n) {
            val t = i.toDouble() / sampleRate
            val prog = i.toDouble() / n.toDouble()
            val freq = preset.freqStartHz + (preset.freqEndHz - preset.freqStartHz) * prog
            val env1 = exp(-t * preset.decayRate) * (1.0 - exp(-t * 420.0))
            val env2 = if (secondOffsetSec > 0.0 && t >= secondOffsetSec) {
                val dt = t - secondOffsetSec
                exp(-dt * (preset.decayRate * 1.15)) * 0.65
            } else 0.0
            val env = (env1 + env2).coerceAtMost(1.0)

            val phase = 2.0 * PI * freq * t
            val rawTone = when (preset.waveform) {
                "TRI" -> (2.0 / PI) * asin(sin(phase)) * 0.72 + sin(phase * preset.harmonicRatio) * 0.28
                "SQUARE_SOFT" -> tanh(sin(phase) * 2.2) * 0.65 + sin(phase * preset.harmonicRatio) * 0.35
                "CHORD" -> (
                    sin(phase) * 0.45 +
                        sin(phase * 1.25) * 0.30 +
                        sin(phase * 1.50) * 0.25
                    )
                "WOOD" -> (
                    sin(phase) * 0.55 +
                        sin(phase * preset.harmonicRatio) * 0.30 +
                        sin(phase * 0.48) * 0.35
                    )
                "NOISE_CLICK" -> (
                    sin(phase) * 0.50 +
                        (rng.nextDouble() * 2.0 - 1.0) * 0.50
                    )
                else -> sin(phase) * 0.72 + sin(phase * preset.harmonicRatio) * 0.28
            }
            val noise = if (preset.noiseMix > 0.0) (rng.nextDouble() * 2.0 - 1.0) * preset.noiseMix else 0.0
            val sample = ((rawTone * (1.0 - preset.noiseMix * 0.5) + noise) * env).coerceIn(-1.0, 1.0)
            out[i] = (sample * 25500.0).toInt().toShort()
        }
        return out
    }

    private fun buildAll150(): List<SfxPreset> {
        val list = ArrayList<SfxPreset>(150)
        var num = 1

        fun addCategory(
            catId: String,
            names: List<String>,
            baseFreq: Double,
            endOffset: Double,
            durMs: Int,
            decay: Double,
            waves: List<String>,
            noise: Double = 0.0,
            secondHitMs: Int = 0
        ) {
            names.forEachIndexed { i, title ->
                val f1 = baseFreq + i * (baseFreq * 0.065)
                val f2 = (f1 + endOffset + (i % 4) * 35.0).coerceAtLeast(110.0)
                val wave = waves[i % waves.size]
                val harm = 1.45 + (i % 5) * 0.22
                val dMs = (durMs + (i % 4) * 14).coerceIn(35, 360)
                val dec = (decay + (i % 3) * 8.0).coerceAtLeast(8.0)
                list.add(
                    SfxPreset(
                        id = "sfx_%03d".format(num),
                        number = num,
                        categoryId = catId,
                        titleAr = title,
                        freqStartHz = f1,
                        freqEndHz = f2,
                        harmonicRatio = harm,
                        durationMs = dMs,
                        decayRate = dec,
                        waveform = wave,
                        noiseMix = noise,
                        secondHitDelayMs = if (secondHitMs > 0) secondHitMs + (i % 3) * 12 else 0
                    )
                )
                num++
            }
        }

        addCategory(
            "clicks",
            listOf(
                "نقرة كريستال فاخرة", "ضغطة آيفون ناعمة", "مفتاح ميكانيكي أزرق", "نقرة زجاج لامع", "لمسة نيون خفيفة",
                "زر ملكي ذهبي", "نقرة خشب دافئة", "تكة سريعة فورية", "نقرة قطرة ماء", "زر ألعاب إلكتروني",
                "نقرة معدن مصقول", "تكة كربون خفيفة", "زر ليزر ناعم", "نقرة فقاعة لطيفة", "ضغطة سيليكون هادئة"
            ),
            baseFreq = 540.0, endOffset = 220.0, durMs = 46, decay = 78.0,
            waves = listOf("SINE", "TRI", "WOOD", "NOISE_CLICK"), noise = 0.08
        )
        addCategory(
            "navigation",
            listOf(
                "انتقال صفحة هوائي", "انزلاق بطاقة سريع", "فتح قائمة جانبية", "عودة سلسة للخلف", "تبديل تبويب حديث",
                "دخول ساحة اللعب", "فتح ملف شخصي", "انتقال ليزري خفيف", "سحب بطاقة فوري", "فتح إعدادات ناعم",
                "تصفح سريع آيفون", "انتقال فضائي هادئ", "نبضة شريط سفلي", "فتح بحث فوري", "طيّ قسم بسلاسة"
            ),
            baseFreq = 340.0, endOffset = 310.0, durMs = 82, decay = 36.0,
            waves = listOf("SINE", "TRI", "CHORD"), noise = 0.04
        )
        addCategory(
            "modals",
            listOf(
                "فتح نافذة منبثقة", "إغلاق نافذة هادئ", "تأكيد إجراء ناجح", "إلغاء إجراء ناعم", "تنبيه معلومة خفيف",
                "تحذير لطيف واضح", "ظهور بطاقة تحدي", "فتح معرض القوالب", "حفظ إعدادات فوري", "إغلاق سريع أنيق",
                "فتح قائمة اختيارات", "ظهور نافذة دعوة", "تفعيل خيار ذكي", "تعطيل خيار هادئ", "إشعار تحديث جاهز"
            ),
            baseFreq = 420.0, endOffset = 180.0, durMs = 78, decay = 42.0,
            waves = listOf("CHORD", "SINE", "TRI"), secondHitMs = 28
        )
        addCategory(
            "messaging",
            listOf(
                "إرسال رسالة واتسابي", "استقبال رسالة واضحة", "إرسال ملصق مرح", "إعجاب برسالة", "قلب تفاعلي دافئ",
                "رد على تعليق", "بدء تسجيل صوتي", "إنهاء بصمة صوتية", "تثبيت رسالة مهمة", "حذف رسالة ناعم",
                "إرسال صورة سريعة", "وصول رسالة غرفة", "تنبيه ذكر اسمك", "فتح محادثة خاصة", "قراءة رسالة مؤكدة"
            ),
            baseFreq = 620.0, endOffset = 290.0, durMs = 68, decay = 48.0,
            waves = listOf("SINE", "CHORD", "TRI"), secondHitMs = 24
        )
        addCategory(
            "victory",
            listOf(
                "لحن انتصار ملكي", "فوز ذهبي ثلاثي", "كأس الأبطال الصاعد", "تتويج الماسة", "نغمة فوز حماسية",
                "احتفال إلكتروني", "إجابة صحيحة مذهلة", "سلسلة انتصارات", "فوز جولة خاطف", "نغمة نجم ساطع",
                "انتصار أسطوري", "تألق عبقري", "لحن فوز كلاسيكي", "إشارة نجاح قوية", "تصفيق نغمي صاعد"
            ),
            baseFreq = 523.0, endOffset = 460.0, durMs = 210, decay = 13.0,
            waves = listOf("CHORD", "SINE", "TRI"), secondHitMs = 75
        )
        addCategory(
            "defeat",
            listOf(
                "خسارة هادئة محترمة", "إجابة خاطئة واضحة", "انتهاء عداد الوقت", "انقطاع اتصال لطيف", "رفض حركة غير قانونية",
                "خطأ Scratch بالبليارد", "تمرير دور إجباري", "نغمة تنبيه هابطة", "محاولة أخرى قريباً", "تراجع خفيف",
                "إنذار ثانية أخيرة", "فقدان سلسلة الفوز", "نهاية جولة صعبة", "تنبيه قفل الطاولة", "إلغاء دعوة"
            ),
            baseFreq = 410.0, endOffset = -230.0, durMs = 175, decay = 16.0,
            waves = listOf("TRI", "SQUARE_SOFT", "SINE"), secondHitMs = 68
        )
        addCategory(
            "domino",
            listOf(
                "صوت حجر عاجي كلاسيك", "وضع حجر دومنة قوي", "سحب قطعة من السوق", "دبل شيش ملكي", "ترتيب قطع اليد",
                "اصطدام حجرين ناعم", "طاولة خشب فاخرة", "ضربة دومنة حاسمة", "انزلاق قطعة سلس", "التفاف زاوية الطاولة",
                "قلب قطعة دومنة", "فتح جولة جديدة", "قفل الطاولة", "توزيع 7 قطع سريع", "نقر عاجي خفيف"
            ),
            baseFreq = 1150.0, endOffset = -320.0, durMs = 66, decay = 82.0,
            waves = listOf("WOOD", "NOISE_CLICK"), noise = 0.22, secondHitMs = 18
        )
        addCategory(
            "ludo",
            listOf(
                "رجّ النرد الخشبي", "سقوط النرد العادل", "قفزة قطعة لودو", "ظهور الرقم 6 الذهبي", "إقصاء قطعة خصم",
                "وصول مربع الأمان", "دخول المثلث الملكي", "خروج من المنزل", "تخطي ثلاث ستات", "حركة سريعة متتالية",
                "تحديد قطعة متوهجة", "دور جديد للاعب", "تقدم عمود المنزل", "فوز بالقطعة الرابعة", "نرد كريستالي رنان"
            ),
            baseFreq = 480.0, endOffset = 340.0, durMs = 88, decay = 46.0,
            waves = listOf("WOOD", "SINE", "NOISE_CLICK", "CHORD"), noise = 0.14, secondHitMs = 36
        )
        addCategory(
            "billiards",
            listOf(
                "ضربة عصا قوية", "ضربة عصا ناعمة", "تصادم كرات فينوليك", "كسر مثلث الافتتاح", "ارتداد حافة الطاولة",
                "سقوط كرة بالجيب", "إسقاط الكرة 8 الذهبية", "ضبط دوران Spin", "تثبيت الكرة البيضاء", "توجيه زاوية دقيقة",
                "سحب عصا للاستعداد", "ارتداد مزدوج سريع", "نقرة طباشير العصا", "إسقاط متتالي رائع", "رصّ الكرات الـ15"
            ),
            baseFreq = 1950.0, endOffset = -450.0, durMs = 58, decay = 95.0,
            waves = listOf("WOOD", "SINE", "NOISE_CLICK"), noise = 0.16, secondHitMs = 22
        )
        addCategory(
            "rewards",
            listOf(
                "جمع نقاط XP", "ارتفاع مستوى جديد", "فتح وسام برونزي", "فتح وسام ذهبي", "فتح وسام ماسي",
                "هدية يومية جاهزة", "دعوة صديق واردة", "قبول تحدي مباشر", "صعود في الترتيب", "كسر رقم قياسي",
                "مكافأة سلسلة ذكاء", "شارة توثيق فاخرة", "ترقية لقب أسطوري", "إنجاز 100 انتصار", "بريق مكافأة سريع"
            ),
            baseFreq = 587.0, endOffset = 520.0, durMs = 195, decay = 15.0,
            waves = listOf("CHORD", "SINE", "TRI"), secondHitMs = 64
        )

        return list
    }
}

/**
 * Runtime 150-SFX Playback Engine with Overlap Guard, Master Volume, Mute, & Custom Action Mapping.
 */
class Sfx150Engine(private val context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_sfx150_v11", Context.MODE_PRIVATE)
    private val sampleRate = 22050
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "tahaddi-sfx150-worker").apply { isDaemon = true }
    }
    private val pcmCache = object : LinkedHashMap<String, ShortArray>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ShortArray>?): Boolean = size > 30
    }
    private val lastPlayMs = AtomicLong(0L)
    @Volatile private var activeTrack: AudioTrack? = null

    var masterVolume: Float
        get() = prefs.getFloat("master_volume", 0.85f).coerceIn(0f, 1f)
        set(v) = prefs.edit().putFloat("master_volume", v.coerceIn(0f, 1f)).apply()

    var sfxEnabled: Boolean
        get() = prefs.getBoolean("sfx_enabled", true)
        set(v) = prefs.edit().putBoolean("sfx_enabled", v).apply()

    fun getAssignedPresetId(actionKey: String): String =
        prefs.getString("action_$actionKey", null) ?: Sfx150Catalog.defaultPresetIdForAction(actionKey)

    fun assignPresetToAction(actionKey: String, presetId: String) {
        if (Sfx150Catalog.byId(presetId) != null) {
            prefs.edit().putString("action_$actionKey", presetId).apply()
        }
    }

    fun resetDefaults() {
        val ed = prefs.edit()
        Sfx150Catalog.assignableActions.forEach { (k, _) -> ed.remove("action_$k") }
        ed.putFloat("master_volume", 0.85f)
        ed.putBoolean("sfx_enabled", true)
        ed.apply()
    }

    fun playAction(actionKey: String) {
        if (!sfxEnabled || masterVolume <= 0.01f) return
        playPresetById(getAssignedPresetId(actionKey))
    }

    fun playPresetById(presetId: String, ignoreDebounce: Boolean = false) {
        if (!ignoreDebounce && (!sfxEnabled || masterVolume <= 0.01f)) return
        val now = System.currentTimeMillis()
        // Overlap protection: prevent noisy audio stacking during rapid taps!
        if (!ignoreDebounce && now - lastPlayMs.get() < 48L) return
        lastPlayMs.set(now)

        val preset = Sfx150Catalog.byId(presetId) ?: return
        val vol = masterVolume.coerceIn(0.1f, 1.0f)
        runCatching {
            executor.execute {
                runCatching {
                    val pcm = synchronized(pcmCache) {
                        pcmCache.getOrPut(preset.id) { Sfx150Catalog.synthesizePcm(preset, sampleRate) }
                    }
                    // Cleanly stop any prior SFX still ringing to guarantee crisp non-overlapping playback
                    activeTrack?.let { prev ->
                        runCatching { prev.stop() }
                        runCatching { prev.release() }
                        activeTrack = null
                    }
                    val track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(sampleRate)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes((pcm.size * 2).coerceAtLeast(2048))
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    activeTrack = track
                    track.write(pcm, 0, pcm.size)
                    track.setVolume(vol)
                    track.play()
                    val sleepMs = ((pcm.size * 1000L) / sampleRate) + 25L
                    Thread.sleep(sleepMs.coerceAtMost(420L))
                    if (activeTrack === track) {
                        runCatching { track.stop() }
                        runCatching { track.release() }
                        activeTrack = null
                    }
                }
            }
        }
    }

    fun release() {
        activeTrack?.let { runCatching { it.stop(); it.release() } }
        activeTrack = null
        runCatching { executor.shutdownNow() }
    }
}
