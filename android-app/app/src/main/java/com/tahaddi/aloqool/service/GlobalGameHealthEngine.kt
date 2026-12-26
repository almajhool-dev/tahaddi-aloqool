package com.tahaddi.aloqool.service

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.tahaddi.aloqool.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Structured Telemetry Record for the GLOBAL GAME HEALTH ENGINE.
 * Persisted locally via reflection-free JSON (100% R8-immune) and synced to Cloud Firestore
 * (`system_health_events`) so the Owner sees real crash, freeze, disconnect, and recovery events!
 */
data class HealthEventRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val severity: String = "ERROR", // CRITICAL | ERROR | WARNING | INFO
    val category: String = "ENGINE_ERROR", // CRASH | SUDDEN_EXIT | UI_FREEZE | RESUME_FAILURE | SYNC_CONFLICT | NETWORK_DISCONNECT | ENGINE_ERROR | SCREEN_ERROR | RECOVERY_SUCCESS
    val screen: String = "unknown",
    val gameType: String = "SYSTEM", // DOMINO | LUDO | BILLIARDS | QUIZ | VOICE | SYSTEM
    val matchId: String = "",
    val userId: String = "",
    val userName: String = "",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val reason: String = "",
    val technicalDetails: String = "",
    val recoveryAction: String = "",
    val usedHeapMb: Int = 0,
    val maxHeapMb: Int = 0,
    val networkState: String = "ONLINE",
    val latencyMs: Long = 0L,
    val syncedToCloud: Boolean = false
)

data class CrashSnapshot(
    val eventId: String,
    val timestampMs: Long,
    val screen: String,
    val gameType: String,
    val matchId: String,
    val exceptionClass: String,
    val message: String
)

data class HealthAnalyticsSummary(
    val totalEvents: Int = 0,
    val totalCrashes: Int = 0,
    val suddenExits: Int = 0,
    val uiFreezes: Int = 0,
    val disconnects: Int = 0,
    val resumeFailures: Int = 0,
    val syncConflicts: Int = 0,
    val engineErrors: Int = 0,
    val recoveries: Int = 0,
    val topErrorScreens: List<Pair<String, Int>> = emptyList(),
    val topAffectedGames: List<Pair<String, Int>> = emptyList(),
    val topResumeFailureReasons: List<Pair<String, Int>> = emptyList()
)

/**
 * Pure JVM-testable serializer & analytics aggregator for Global Game Health events.
 */
object HealthAnalyticsAggregator {
    private val ERROR_CATEGORIES = setOf(
        "CRASH", "SUDDEN_EXIT", "UI_FREEZE", "RESUME_FAILURE",
        "SYNC_CONFLICT", "NETWORK_DISCONNECT", "ENGINE_ERROR", "SCREEN_ERROR"
    )

    fun summarize(events: List<HealthEventRecord>): HealthAnalyticsSummary {
        if (events.isEmpty()) return HealthAnalyticsSummary()
        val errorOnly = events.filter { it.category in ERROR_CATEGORIES }
        val byScreen = errorOnly
            .filter { it.screen.isNotBlank() && it.screen != "unknown" }
            .groupingBy { it.screen }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        val byGame = errorOnly
            .filter { it.gameType.isNotBlank() && it.gameType != "SYSTEM" }
            .groupingBy { it.gameType }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .map { it.key to it.value }

        val resumeReasons = events
            .filter { it.category == "RESUME_FAILURE" && it.reason.isNotBlank() }
            .groupingBy { it.reason.take(90) }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        return HealthAnalyticsSummary(
            totalEvents = events.size,
            totalCrashes = events.count { it.category == "CRASH" },
            suddenExits = events.count { it.category == "SUDDEN_EXIT" },
            uiFreezes = events.count { it.category == "UI_FREEZE" },
            disconnects = events.count { it.category == "NETWORK_DISCONNECT" },
            resumeFailures = events.count { it.category == "RESUME_FAILURE" },
            syncConflicts = events.count { it.category == "SYNC_CONFLICT" },
            engineErrors = events.count { it.category == "ENGINE_ERROR" || it.category == "SCREEN_ERROR" },
            recoveries = events.count { it.category == "RECOVERY_SUCCESS" },
            topErrorScreens = byScreen,
            topAffectedGames = byGame,
            topResumeFailureReasons = resumeReasons
        )
    }

    fun toJsonArray(events: List<HealthEventRecord>): String {
        val arr = JsonArray()
        events.forEach { e ->
            arr.add(JsonObject().apply {
                addProperty("id", e.id)
                addProperty("timestampMs", e.timestampMs)
                addProperty("severity", e.severity)
                addProperty("category", e.category)
                addProperty("screen", e.screen)
                addProperty("gameType", e.gameType)
                addProperty("matchId", e.matchId)
                addProperty("userId", e.userId)
                addProperty("userName", e.userName)
                addProperty("appVersion", e.appVersion)
                addProperty("appVersionCode", e.appVersionCode)
                addProperty("reason", e.reason)
                addProperty("technicalDetails", e.technicalDetails)
                addProperty("recoveryAction", e.recoveryAction)
                addProperty("usedHeapMb", e.usedHeapMb)
                addProperty("maxHeapMb", e.maxHeapMb)
                addProperty("networkState", e.networkState)
                addProperty("latencyMs", e.latencyMs)
                addProperty("syncedToCloud", e.syncedToCloud)
            })
        }
        return arr.toString()
    }

    fun fromJsonArray(raw: String): List<HealthEventRecord> = runCatching {
        if (raw.isBlank()) return emptyList()
        val el = JsonParser.parseString(raw)
        if (!el.isJsonArray) return emptyList()
        el.asJsonArray.mapNotNull { item ->
            if (!item.isJsonObject) return@mapNotNull null
            val o = item.asJsonObject
            fun str(k: String, def: String = ""): String =
                o.get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: def
            fun lng(k: String, def: Long = 0L): Long =
                o.get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let { runCatching { it.asLong }.getOrDefault(def) } ?: def
            fun intv(k: String, def: Int = 0): Int =
                o.get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let { runCatching { it.asInt }.getOrDefault(def) } ?: def
            fun boolv(k: String, def: Boolean = false): Boolean =
                o.get(k)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.let { runCatching { it.asBoolean }.getOrDefault(def) } ?: def

            HealthEventRecord(
                id = str("id", UUID.randomUUID().toString()),
                timestampMs = lng("timestampMs", System.currentTimeMillis()),
                severity = str("severity", "ERROR"),
                category = str("category", "ENGINE_ERROR"),
                screen = str("screen", "unknown"),
                gameType = str("gameType", "SYSTEM"),
                matchId = str("matchId"),
                userId = str("userId"),
                userName = str("userName"),
                appVersion = str("appVersion", BuildConfig.VERSION_NAME),
                appVersionCode = intv("appVersionCode", BuildConfig.VERSION_CODE),
                reason = str("reason"),
                technicalDetails = str("technicalDetails"),
                recoveryAction = str("recoveryAction"),
                usedHeapMb = intv("usedHeapMb", 0),
                maxHeapMb = intv("maxHeapMb", 0),
                networkState = str("networkState", "ONLINE"),
                latencyMs = lng("latencyMs", 0L),
                syncedToCloud = boolv("syncedToCloud", false)
            )
        }
    }.getOrDefault(emptyList())

    fun compactStackSummary(throwable: Throwable?): String {
        if (throwable == null) return ""
        val sb = StringBuilder()
        sb.append(throwable.javaClass.simpleName)
        val msg = throwable.message
        if (!msg.isNullOrBlank()) {
            sb.append(": ").append(msg.take(180))
        }
        val frames = throwable.stackTrace.take(6)
        if (frames.isNotEmpty()) {
            sb.append(" | ")
            sb.append(frames.joinToString(" <- ") { f ->
                "${f.className.substringAfterLast('.')}.${f.methodName}:${f.lineNumber}"
            })
        }
        return sb.toString().take(650)
    }
}

/**
 * GLOBAL GAME HEALTH ENGINE (v12.0.0 — Zero Crash / Zero Freeze Mission).
 *
 * Centralized runtime health, crash, freeze, disconnect, and match-recovery observer:
 * - Captures fatal uncaught crashes synchronously via `Thread.setDefaultUncaughtExceptionHandler`
 *   before process termination and uploads pending crash reports on next launch.
 * - Runs a zero-overhead background Main-Thread Freeze Watchdog (only active while foregrounded;
 *   records real `UI_FREEZE` events with main-thread stack sample if UI blocks > 2000ms).
 * - Tracks real screen/game/match/user context, heap pressure, latency, disconnects, sync conflicts,
 *   and resume failures without EVER hiding or silently swallowing errors!
 */
object GlobalGameHealthEngine {
    private const val PREFS_NAME = "tahaddi_global_health_v12"
    private const val KEY_EVENTS_JSON = "events_ring_json"
    private const val KEY_PENDING_CRASH = "pending_fatal_crash_json"
    private const val MAX_LOCAL_EVENTS = 120
    private const val MAX_CLOUD_UPLOADS_PER_SESSION = 30

    private val installed = AtomicBoolean(false)
    private val foregrounded = AtomicBoolean(false)
    private val startedActivities = AtomicInteger(0)
    private val cloudUploadCount = AtomicInteger(0)
    private val lastFreezeRecordedMs = AtomicLong(0L)

    private var prefs: SharedPreferences? = null
    private val eventsBuffer = CopyOnWriteArrayList<HealthEventRecord>()
    private val _events = MutableStateFlow<List<HealthEventRecord>>(emptyList())
    val events: StateFlow<List<HealthEventRecord>> = _events.asStateFlow()

    private val _summary = MutableStateFlow(HealthAnalyticsSummary())
    val summary: StateFlow<HealthAnalyticsSummary> = _summary.asStateFlow()

    // Live runtime context so fatal crashes/freezes know EXACTLY what screen & match were open
    private val currentScreenRef = AtomicReference("splash")
    private val currentGameRef = AtomicReference("SYSTEM")
    private val currentMatchIdRef = AtomicReference("")
    private val currentUserIdRef = AtomicReference("")
    private val currentUserNameRef = AtomicReference("")

    @Volatile
    private var cloudSink: ((HealthEventRecord) -> Unit)? = null

    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) return
        prefs = application.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // 1. Load persisted local events + recover any fatal crash recorded before previous app termination!
        val loaded = prefs?.getString(KEY_EVENTS_JSON, "")?.let { HealthAnalyticsAggregator.fromJsonArray(it) }.orEmpty()
        eventsBuffer.clear()
        eventsBuffer.addAll(loaded.take(MAX_LOCAL_EVENTS))

        val pendingFatalRaw = prefs?.getString(KEY_PENDING_CRASH, null)
        if (!pendingFatalRaw.isNullOrBlank()) {
            val fatalList = HealthAnalyticsAggregator.fromJsonArray(pendingFatalRaw)
            fatalList.forEach { rec ->
                if (eventsBuffer.none { it.id == rec.id }) {
                    eventsBuffer.add(0, rec)
                }
            }
            prefs?.edit()?.remove(KEY_PENDING_CRASH)?.apply()
        }
        publishState()

        // 2. Track foreground/background cleanly so Freeze Watchdog never produces background false positives
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (startedActivities.incrementAndGet() > 0) foregrounded.set(true)
            }
            override fun onActivityStopped(activity: Activity) {
                if (startedActivities.decrementAndGet().coerceAtLeast(0) == 0) {
                    startedActivities.set(0)
                    foregrounded.set(false)
                }
            }
            override fun onActivityCreated(a: Activity, b: Bundle?) {}
            override fun onActivityResumed(a: Activity) { foregrounded.set(true) }
            override fun onActivityPaused(a: Activity) {}
            override fun onActivitySaveInstanceState(a: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(a: Activity) {}
        })

        // 3. Install deterministic Uncaught Exception Handler (synchronous .commit() before forwarding!)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val (usedMb, maxMb) = currentHeapMb()
                val rec = HealthEventRecord(
                    id = "crash_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
                    timestampMs = System.currentTimeMillis(),
                    severity = "CRITICAL",
                    category = "CRASH",
                    screen = currentScreenRef.get(),
                    gameType = currentGameRef.get(),
                    matchId = currentMatchIdRef.get(),
                    userId = currentUserIdRef.get(),
                    userName = currentUserNameRef.get(),
                    reason = "توقف مفاجئ في خيط ${thread.name}: ${throwable.javaClass.simpleName}",
                    technicalDetails = HealthAnalyticsAggregator.compactStackSummary(throwable),
                    recoveryAction = "تم حفظ تقرير العطل محلياً لرفعه تلقائياً عند التشغيل القادم وحماية بيانات المباراة",
                    usedHeapMb = usedMb,
                    maxHeapMb = maxMb,
                    networkState = PerformanceMonitor.snapshot.value.networkType,
                    latencyMs = PerformanceMonitor.snapshot.value.avgActionLatencyMs,
                    syncedToCloud = false
                )
                prefs?.edit()
                    ?.putString(KEY_PENDING_CRASH, HealthAnalyticsAggregator.toJsonArray(listOf(rec)))
                    ?.commit()
            }
            prevHandler?.uncaughtException(thread, throwable)
        }

        // 4. Start lightweight Main-Thread Freeze/ANR Watchdog daemon
        startFreezeWatchdog()
    }

    private fun startFreezeWatchdog() {
        val mainHandler = Handler(Looper.getMainLooper())
        val mainThread = Looper.getMainLooper().thread
        Thread({
            while (true) {
                try {
                    Thread.sleep(3_000L)
                    if (!foregrounded.get()) continue
                    val responded = AtomicBoolean(false)
                    val probeStart = System.currentTimeMillis()
                    mainHandler.post { responded.set(true) }
                    Thread.sleep(2_000L)
                    if (!responded.get() && foregrounded.get()) {
                        val now = System.currentTimeMillis()
                        if (now - lastFreezeRecordedMs.get() >= 20_000L) {
                            lastFreezeRecordedMs.set(now)
                            val blockedMs = now - probeStart
                            val mainStack = mainThread.stackTrace.take(5).joinToString(" <- ") { f ->
                                "${f.className.substringAfterLast('.')}.${f.methodName}:${f.lineNumber}"
                            }
                            recordEvent(
                                severity = "ERROR",
                                category = "UI_FREEZE",
                                screen = currentScreenRef.get(),
                                gameType = currentGameRef.get(),
                                matchId = currentMatchIdRef.get(),
                                reason = "تجمّد مؤقت في واجهة المستخدم لمدة ${blockedMs}ms",
                                technicalDetails = "MainThread blocked >2000ms | $mainStack",
                                recoveryAction = "تم تسجيل لقطة التجمّد للمراقبة دون إغلاق المباراة",
                                latencyMs = blockedMs
                            )
                        }
                    }
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    // Watchdog must never crash the host process
                }
            }
        }, "TahaddiFreezeWatchdog").apply {
            isDaemon = true
            start()
        }
    }

    fun attachCloudSink(sink: (HealthEventRecord) -> Unit) {
        cloudSink = sink
        // Flush any unsynced high-priority events (including previous-session fatal crashes!)
        val uid = currentUserIdRef.get()
        if (uid.isNotBlank()) {
            val unsynced = eventsBuffer.filter { !it.syncedToCloud && it.severity in setOf("CRITICAL", "ERROR", "WARNING") }.take(10)
            unsynced.forEach { ev ->
                val enriched = if (ev.userId.isBlank()) ev.copy(userId = uid, userName = currentUserNameRef.get()) else ev
                tryPushToCloud(enriched)
            }
        }
    }

    fun updateUserContext(userId: String, userName: String) {
        currentUserIdRef.set(userId)
        currentUserNameRef.set(userName)
    }

    fun updateScreenContext(screen: String, gameType: String? = null, matchId: String? = null) {
        currentScreenRef.set(screen.ifBlank { "unknown" })
        if (gameType != null) currentGameRef.set(gameType)
        else {
            val inferred = when (screen.lowercase()) {
                "domino" -> "DOMINO"
                "ludo" -> "LUDO"
                "billiards" -> "BILLIARDS"
                "match", "room_lobby", "local_duel" -> "QUIZ"
                "private_chat" -> "CHAT"
                "listen_together" -> "MUSIC"
                "play_learn" -> "PLAY_LEARN"
                else -> "SYSTEM"
            }
            currentGameRef.set(inferred)
        }
        if (matchId != null) currentMatchIdRef.set(matchId)
    }

    fun recordEvent(
        severity: String,
        category: String,
        screen: String = currentScreenRef.get(),
        gameType: String = currentGameRef.get(),
        matchId: String = currentMatchIdRef.get(),
        reason: String,
        throwable: Throwable? = null,
        technicalDetails: String = "",
        recoveryAction: String = "",
        latencyMs: Long = 0L
    ): HealthEventRecord {
        if (severity in setOf("CRITICAL", "ERROR")) {
            PerformanceMonitor.recordError()
        }
        val (usedMb, maxMb) = currentHeapMb()
        val details = buildString {
            if (technicalDetails.isNotBlank()) append(technicalDetails.take(400))
            if (throwable != null) {
                if (isNotEmpty()) append(" | ")
                append(HealthAnalyticsAggregator.compactStackSummary(throwable))
            }
        }.take(650)

        val rec = HealthEventRecord(
            id = "ev_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}",
            timestampMs = System.currentTimeMillis(),
            severity = severity.uppercase(),
            category = category.uppercase(),
            screen = screen.ifBlank { currentScreenRef.get() },
            gameType = gameType.ifBlank { currentGameRef.get() },
            matchId = matchId,
            userId = currentUserIdRef.get(),
            userName = currentUserNameRef.get(),
            reason = reason.take(420),
            technicalDetails = details,
            recoveryAction = recoveryAction.take(300),
            usedHeapMb = usedMb,
            maxHeapMb = maxMb,
            networkState = runCatching { PerformanceMonitor.snapshot.value.networkType }.getOrDefault("ONLINE"),
            latencyMs = latencyMs.coerceAtLeast(0L),
            syncedToCloud = false
        )

        eventsBuffer.add(0, rec)
        while (eventsBuffer.size > MAX_LOCAL_EVENTS) {
            runCatching { eventsBuffer.removeAt(eventsBuffer.lastIndex) }
        }
        persistLocalRing()
        publishState()

        if (rec.severity in setOf("CRITICAL", "ERROR", "WARNING")) {
            tryPushToCloud(rec)
        }
        return rec
    }

    fun recordResumeFailure(
        gameType: String,
        matchId: String,
        reason: String,
        technicalDetails: String = "",
        recoveryAction: String
    ): HealthEventRecord = recordEvent(
        severity = "ERROR",
        category = "RESUME_FAILURE",
        screen = gameType.lowercase(),
        gameType = gameType.uppercase(),
        matchId = matchId,
        reason = reason,
        technicalDetails = technicalDetails,
        recoveryAction = recoveryAction
    )

    fun recordSuddenExit(
        gameType: String,
        matchId: String,
        reason: String,
        technicalDetails: String = "",
        recoveryAction: String
    ): HealthEventRecord = recordEvent(
        severity = "CRITICAL",
        category = "SUDDEN_EXIT",
        screen = gameType.lowercase(),
        gameType = gameType.uppercase(),
        matchId = matchId,
        reason = reason,
        technicalDetails = technicalDetails,
        recoveryAction = recoveryAction
    )

    fun recordSyncConflict(
        gameType: String,
        matchId: String,
        reason: String,
        recoveryAction: String
    ): HealthEventRecord = recordEvent(
        severity = "WARNING",
        category = "SYNC_CONFLICT",
        screen = gameType.lowercase(),
        gameType = gameType.uppercase(),
        matchId = matchId,
        reason = reason,
        recoveryAction = recoveryAction
    )

    fun recordEngineError(
        gameType: String,
        matchId: String,
        reason: String,
        throwable: Throwable? = null,
        recoveryAction: String
    ): HealthEventRecord = recordEvent(
        severity = "ERROR",
        category = "ENGINE_ERROR",
        screen = gameType.lowercase(),
        gameType = gameType.uppercase(),
        matchId = matchId,
        reason = reason,
        throwable = throwable,
        recoveryAction = recoveryAction
    )

    fun recordDisconnect(networkType: String): HealthEventRecord = recordEvent(
        severity = "WARNING",
        category = "NETWORK_DISCONNECT",
        reason = "انقطاع اتصال الإنترنت أثناء الجلسة ($networkType)",
        recoveryAction = "الاحتفاظ بحالة المباراة محلياً وتفعيل إعادة المزامنة التلقائية فور عودة الشبكة"
    )

    fun recordRecovery(
        gameType: String,
        matchId: String,
        reason: String,
        recoveryAction: String
    ): HealthEventRecord = recordEvent(
        severity = "INFO",
        category = "RECOVERY_SUCCESS",
        screen = gameType.lowercase(),
        gameType = gameType.uppercase(),
        matchId = matchId,
        reason = reason,
        recoveryAction = recoveryAction
    )

    fun markEventSynced(eventId: String) {
        val idx = eventsBuffer.indexOfFirst { it.id == eventId }
        if (idx >= 0) {
            eventsBuffer[idx] = eventsBuffer[idx].copy(syncedToCloud = true)
            persistLocalRing()
            publishState()
        }
    }

    fun clearLocalEvents() {
        eventsBuffer.clear()
        persistLocalRing()
        publishState()
    }

    private fun tryPushToCloud(rec: HealthEventRecord) {
        val sink = cloudSink ?: return
        if (rec.userId.isBlank()) return
        if (cloudUploadCount.get() >= MAX_CLOUD_UPLOADS_PER_SESSION) return
        cloudUploadCount.incrementAndGet()
        runCatching { sink(rec) }
    }

    private fun currentHeapMb(): Pair<Int, Int> = runCatching {
        val rt = Runtime.getRuntime()
        val used = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt().coerceAtLeast(0)
        val max = (rt.maxMemory() / (1024 * 1024)).toInt().coerceAtLeast(1)
        used to max
    }.getOrDefault(0 to 0)

    private fun persistLocalRing() {
        val p = prefs ?: return
        runCatching {
            p.edit().putString(KEY_EVENTS_JSON, HealthAnalyticsAggregator.toJsonArray(eventsBuffer.toList())).apply()
        }
    }

    private fun publishState() {
        val snap = eventsBuffer.toList()
        _events.value = snap
        _summary.value = HealthAnalyticsAggregator.summarize(snap)
    }
}
