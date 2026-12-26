package com.tahaddi.aloqool.service

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

data class PerformanceSnapshot(
    val startupMs: Long = 0L,
    val lastScreenRoute: String = "splash",
    val lastScreenLoadMs: Long = 0L,
    val avgActionLatencyMs: Long = 0L,
    val usedHeapMb: Int = 0,
    val maxHeapMb: Int = 0,
    val isNetworkOnline: Boolean = true,
    val networkType: String = "WIFI",
    val reconnectEpoch: Int = 0,
    val errorCount: Int = 0,
    val firestoreReadCount: Long = 0L,
    val cacheHitCount: Long = 0L,
    val cacheMissCount: Long = 0L,
    val recentScreenTimings: Map<String, Long> = emptyMap()
)

/**
 * Zero-recomposition-overhead runtime telemetry.
 * Button taps and screen transitions write ONLY to lock-free atomics — NEVER triggering
 * full-app Compose recompositions or Runtime.getRuntime() heap queries on the UI thread!
 */
object PerformanceMonitor {
    private val processStartMs = System.currentTimeMillis()
    private val screenTimings = ConcurrentHashMap<String, Long>()
    private val errorCounter = AtomicInteger(0)
    private val actionCount = AtomicLong(0L)
    private val actionTotalMs = AtomicLong(0L)
    private val firestoreReads = AtomicLong(0L)
    private val cacheHits = AtomicLong(0L)
    private val cacheMisses = AtomicLong(0L)
    private val lastRouteRef = java.util.concurrent.atomic.AtomicReference("splash")
    private val lastLoadMs = AtomicLong(0L)
    private val startupMsAtom = AtomicLong(0L)
    @Volatile private var startupRecorded = false
    @Volatile private var networkRegistered = false

    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot.asStateFlow()

    fun initNetworkObserver(context: Context) {
        if (networkRegistered) return
        networkRegistered = true
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            updateCurrentNetwork(cm, initial = true)
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = updateCurrentNetwork(cm, initial = false)
                override fun onLost(network: Network) = updateCurrentNetwork(cm, initial = false)
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateCurrentNetwork(cm, initial = false)
            })
        }
    }

    private fun updateCurrentNetwork(cm: ConnectivityManager, initial: Boolean) {
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val type = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/5G"
            else -> "ONLINE"
        }
        val cur = _snapshot.value
        val transitionedOffline = !initial && cur.isNetworkOnline && !online
        val transitionedOnline = !initial && !cur.isNetworkOnline && online
        if (cur.isNetworkOnline != online || cur.networkType != type) {
            _snapshot.update {
                it.copy(
                    isNetworkOnline = online,
                    networkType = type,
                    reconnectEpoch = if (transitionedOnline) it.reconnectEpoch + 1 else it.reconnectEpoch
                )
            }
            if (transitionedOffline) {
                GlobalGameHealthEngine.recordDisconnect(type)
            } else if (transitionedOnline) {
                GlobalGameHealthEngine.recordRecovery(
                    gameType = "SYSTEM",
                    matchId = "",
                    reason = "عادت خدمة الإنترنت ($type)",
                    recoveryAction = "تفعيل إعادة المزامنة التلقائية للمباريات الجارية"
                )
            }
        }
    }

    fun markHomeReady() {
        if (startupRecorded) return
        startupRecorded = true
        startupMsAtom.set((System.currentTimeMillis() - processStartMs).coerceAtLeast(1L))
    }

    fun recordScreenTransition(route: String, durationMs: Long) {
        val safeMs = durationMs.coerceIn(0L, 10_000L)
        screenTimings[route] = safeMs
        lastRouteRef.set(route)
        lastLoadMs.set(safeMs)
    }

    fun recordActionLatency(durationMs: Long) {
        actionCount.incrementAndGet()
        actionTotalMs.addAndGet(durationMs.coerceIn(0L, 10_000L))
    }

    fun recordFirestoreRead(count: Long = 1L) {
        firestoreReads.addAndGet(count.coerceAtLeast(1L))
    }

    fun recordCacheHit() {
        cacheHits.incrementAndGet()
    }

    fun recordCacheMiss() {
        cacheMisses.incrementAndGet()
    }

    fun recordError() {
        errorCounter.incrementAndGet()
    }

    /** Called only when opening Admin diagnostics — zero hot-path overhead. */
    fun refreshSnapshotNow() {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt()
        val maxMb = (rt.maxMemory() / (1024 * 1024)).toInt()
        val count = actionCount.get().coerceAtLeast(1L)
        val avg = actionTotalMs.get() / count
        _snapshot.update { cur ->
            cur.copy(
                startupMs = startupMsAtom.get(),
                lastScreenRoute = lastRouteRef.get(),
                lastScreenLoadMs = lastLoadMs.get(),
                avgActionLatencyMs = avg,
                usedHeapMb = usedMb,
                maxHeapMb = maxMb,
                errorCount = errorCounter.get(),
                firestoreReadCount = firestoreReads.get(),
                cacheHitCount = cacheHits.get(),
                cacheMissCount = cacheMisses.get(),
                recentScreenTimings = screenTimings.toMap()
            )
        }
    }
}
