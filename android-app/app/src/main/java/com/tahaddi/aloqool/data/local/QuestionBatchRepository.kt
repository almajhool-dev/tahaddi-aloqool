package com.tahaddi.aloqool.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Abstract paginated batch loader for a locked category (`batchIndex = 0, 1, 2, ...`).
 * Pure Kotlin interface so [PaginatedQuestionEngine] can be stress-tested on JVM with
 * 1,000+ unique questions per category across arbitrary batch counts!
 */
interface QuestionBatchSource {
    fun loadBatch(categoryId: String, batchIndex: Int): List<LocalQuestion>
}

/**
 * Persistent cross-session Question History contract (implemented by `SessionStore` on Android
 * and by restartable disk/memory stores in unit tests).
 */
interface QuestionHistoryStore {
    fun getSeenIds(): Set<String>
    fun getSeenFingerprints(): Set<String>
    fun getSeenSemanticTokenSets(): List<Set<String>>
    fun recordSeen(record: QuestionHistoryRecord)
}

/**
 * Pure Kotlin Unlimited Paginated Question Engine (v10.0.0 — Zero 100-Question Cap!).
 *
 * Guarantees:
 * 1. **Strict Category Lock**: Every batch is filtered on ingest so a foreign category can NEVER leak.
 * 2. **Zero 100-Question Cap**: Automatically paginates `batch_0 -> batch_1 -> ... -> batch_N`
 *    whenever unseen candidates run out inside the locked category.
 * 3. **Permanent Cross-Restart Non-Repetition**: Blocks by Question ID, normalized Arabic SHA-256
 *    fingerprint, AND stemmed semantic similarity token set!
 * 4. **3 Calibrated Tiers (`easy` / `medium` / `hard`) + Legacy 6-Tier Compatibility**:
 *    Never gives easy questions when `medium` or `hard` is selected!
 */
class PaginatedQuestionEngine(
    private val batchSource: QuestionBatchSource,
    private val historyStore: QuestionHistoryStore,
    private val maxAutoBatchesPerCategory: Int = 50
) {
    private val pools = ConcurrentHashMap<String, MutableList<LocalQuestion>>()
    private val seenPoolIds = ConcurrentHashMap<String, MutableSet<String>>()
    private val nextBatchIndex = ConcurrentHashMap<String, Int>()
    private val remoteExhausted = ConcurrentHashMap<String, Boolean>()

    fun loadedPoolFor(rawCategoryId: String): List<LocalQuestion> {
        val cat = QuestionEngineLogic.resolveCategoryAlias(rawCategoryId)
        ensureAtLeastBatchZero(cat)
        return pools[cat]?.toList().orEmpty()
    }

    fun loadedBatchesCount(rawCategoryId: String): Int {
        val cat = QuestionEngineLogic.resolveCategoryAlias(rawCategoryId)
        return nextBatchIndex[cat] ?: 0
    }

    private fun ensureAtLeastBatchZero(cat: String) {
        if ((nextBatchIndex[cat] ?: 0) == 0) {
            loadNextBatch(cat)
        }
    }

    /**
     * Pulls the next paginated batch (`batch_0`, `batch_1`, ...) for `cat`, strictly filtering by
     * `cat` and deduplicating by ID. Returns number of new questions added (0 => source exhausted).
     */
    @Synchronized
    fun loadNextBatch(rawCategoryId: String): Int {
        val cat = QuestionEngineLogic.resolveCategoryAlias(rawCategoryId)
        if (remoteExhausted[cat] == true) return 0
        val idx = nextBatchIndex[cat] ?: 0
        if (idx >= maxAutoBatchesPerCategory) {
            remoteExhausted[cat] = true
            return 0
        }
        val fetched = runCatching { batchSource.loadBatch(cat, idx) }.getOrDefault(emptyList())
        if (fetched.isEmpty()) {
            // Only mark exhausted after batch 0 is checked; batch 0 might simply be empty for a custom cat
            if (idx > 0) remoteExhausted[cat] = true
            nextBatchIndex[cat] = idx + 1
            return 0
        }
        val pool = pools.getOrPut(cat) { mutableListOf() }
        val idSet = seenPoolIds.getOrPut(cat) { mutableSetOf() }
        var added = 0
        for (q in fetched) {
            // STRICT CATEGORY ISOLATION: reject any question that doesn't match this locked category!
            if (QuestionEngineLogic.resolveCategoryAlias(q.categoryId) != cat) continue
            if (q.id.isBlank() || !idSet.add(q.id)) continue
            pool.add(q)
            added++
        }
        nextBatchIndex[cat] = idx + 1
        return added
    }

    /**
     * Draws a strictly fresh, non-repeating question from `lockedCategoryId` at `requestedDifficulty`,
     * automatically paginating additional batches whenever needed!
     */
    fun drawStrictFreshQuestion(
        lockedCategoryId: String,
        requestedDifficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: MutableSet<String>,
        preferredCountryIso: String = "GLOBAL",
        userId: String = "",
        language: String = "ar",
        rng: Random = Random
    ): QuestionDrawResult {
        val cat = QuestionEngineLogic.resolveCategoryAlias(lockedCategoryId)
        ensureAtLeastBatchZero(cat)

        val seenIds = historyStore.getSeenIds()
        val seenFps = historyStore.getSeenFingerprints()
        val seenSem = historyStore.getSeenSemanticTokenSets()

        var candidate = selectFromPool(
            cat = cat,
            requestedDifficulty = requestedDifficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = seenIds,
            seenFps = seenFps,
            seenSem = seenSem,
            preferredCountryIso = preferredCountryIso,
            rng = rng
        )

        // Automatically paginate batch_1, batch_2, ... until a fresh unseen question is found or source truly ends!
        while (candidate == null && remoteExhausted[cat] != true) {
            val added = loadNextBatch(cat)
            if (added <= 0) break
            candidate = selectFromPool(
                cat = cat,
                requestedDifficulty = requestedDifficulty,
                isTieBreaker = isTieBreaker,
                usedInMatchIds = usedInMatchIds,
                seenIds = seenIds,
                seenFps = seenFps,
                seenSem = seenSem,
                preferredCountryIso = preferredCountryIso,
                rng = rng
            )
        }

        if (candidate != null) {
            usedInMatchIds.add(candidate.id)
            historyStore.recordSeen(
                QuestionHistoryRecord(
                    questionId = candidate.id,
                    userId = userId,
                    seenAt = java.time.Instant.now().toString(),
                    categoryId = cat,
                    difficulty = candidate.difficulty,
                    language = language,
                    countryIso = preferredCountryIso,
                    wasCorrect = null,
                    seenCount = 1,
                    textFingerprint = QuestionEngineLogic.normalizeFingerprint(candidate.textAr),
                    semanticSignature = QuestionEngineLogic.extractSemanticTokens(candidate.textAr).toList()
                )
            )
            return QuestionDrawResult.Found(QuestionEngineLogic.shuffleOptions(candidate, rng))
        }

        return QuestionDrawResult.Exhausted(
            categoryId = cat,
            difficulty = requestedDifficulty,
            messageAr = "أكملتَ جميع الأسئلة الجديدة غير المكررة في هذا التصنيف والمستوى! لن يتم خلط تصنيف آخر دون موافقتك.",
            messageEn = "You completed every unseen question in '$cat' at this difficulty! We will NEVER leak another category without your consent."
        )
    }

    private fun selectFromPool(
        cat: String,
        requestedDifficulty: String,
        isTieBreaker: Boolean,
        usedInMatchIds: Set<String>,
        seenIds: Set<String>,
        seenFps: Set<String>,
        seenSem: List<Set<String>>,
        preferredCountryIso: String,
        rng: Random
    ): LocalQuestion? {
        val currentPool = pools[cat]?.toList().orEmpty()
        if (currentPool.isEmpty()) return null
        return QuestionEngineLogic.selectFreshCandidate(
            pool = currentPool,
            requestedDifficulty = requestedDifficulty,
            isTieBreaker = isTieBreaker,
            usedInMatchIds = usedInMatchIds,
            seenIds = seenIds,
            seenFingerprints = seenFps,
            seenSemanticSets = seenSem,
            preferredCountryIso = preferredCountryIso,
            lockedCategoryId = cat,
            rng = rng
        )
    }
}

/**
 * Production Android Hybrid Batch Source:
 * - `batch 0`: Instant offline read from bundled `assets/questions/{categoryId}.json`.
 * - `batch >= 1`: Local disk cache (`filesDir/q_batches/{cat}_b{n}.json`) with automatic GitHub Pages
 *   static JSON CDN fetch (`https://almajhool-dev.github.io/tahaddi-aloqool/questions/{cat}/batch_{n}.json`)
 *   — 0 Firebase reads, unlimited free scaling!
 */
class HybridAndroidQuestionBatchSource(
    private val context: Context,
    private val cdnBaseUrl: String = "https://almajhool-dev.github.io/tahaddi-aloqool/questions"
) : QuestionBatchSource {
    private val gson = Gson()
    private val listType = object : TypeToken<List<LocalQuestion>>() {}.type
    private val cacheDir: File by lazy {
        File(context.filesDir, "q_batches").apply { if (!exists()) mkdirs() }
    }

    override fun loadBatch(categoryId: String, batchIndex: Int): List<LocalQuestion> {
        val cat = QuestionEngineLogic.resolveCategoryAlias(categoryId)
        if (batchIndex == 0) {
            return runCatching {
                val raw = context.assets.open("questions/$cat.json").bufferedReader().use { it.readText() }
                val parsed = gson.fromJson<List<LocalQuestion>>(raw, listType) ?: emptyList()
                parsed.filter { QuestionEngineLogic.resolveCategoryAlias(it.categoryId) == cat }
            }.getOrDefault(emptyList())
        }

        // Check persistent local disk cache first
        val cachedFile = File(cacheDir, "${cat}_b${batchIndex}.json")
        if (cachedFile.exists() && cachedFile.length() > 2L) {
            val cached = runCatching {
                gson.fromJson<List<LocalQuestion>>(cachedFile.readText(Charsets.UTF_8), listType) ?: emptyList()
            }.getOrDefault(emptyList())
            if (cached.isNotEmpty()) {
                com.tahaddi.aloqool.service.PerformanceMonitor.recordCacheHit()
                return cached.filter { QuestionEngineLogic.resolveCategoryAlias(it.categoryId) == cat }
            }
        }
        com.tahaddi.aloqool.service.PerformanceMonitor.recordCacheMiss()

        // Never run blocking HTTP on Android Main Thread; background prefetch populates cachedFile safely!
        val isMainThread = runCatching {
            android.os.Looper.myLooper() != null && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()
        }.getOrDefault(false)
        if (isMainThread) return emptyList()

        // Fetch static paginated JSON batch from GitHub Pages CDN (fast timeout, never blocks offline!)
        return runCatching {
            val conn = (URL("$cdnBaseUrl/$cat/batch_$batchIndex.json").openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 3500
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = gson.fromJson<List<LocalQuestion>>(body, listType) ?: emptyList()
                    val clean = parsed.filter { QuestionEngineLogic.resolveCategoryAlias(it.categoryId) == cat }
                    if (clean.isNotEmpty()) {
                        runCatching { cachedFile.writeText(gson.toJson(clean), Charsets.UTF_8) }
                    }
                    clean
                } else emptyList()
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyList())
    }
}
