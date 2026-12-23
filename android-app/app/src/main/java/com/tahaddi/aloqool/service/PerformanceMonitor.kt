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

data class PerformanceSnapshot(
    val startupMs: Long = 0L,
    val lastScreenRoute: String = "splash",
    val lastScreenLoadMs: Long = 0L,
    val avgActionLatencyMs: Long = 0L,
    val usedHeapMb: Int = 0,
    val maxHeapMb: Int = 0,
    val isNetworkOnline: Boolean = true,
    val networkType: String = "WIFI",
    val errorCount: Int = 0,
    val recentScreenTimings: Map<String, Long> = emptyMap()
)

/**
 * Lightweight, privacy-safe runtime performance & network quality telemetry.
 * Measures real app startup latency, screen transitions, action responsiveness, memory usage,
 * and Android ConnectivityManager online/offline state without collecting any user chat or PII.
 */
object PerformanceMonitor {
    private val processStartMs = System.currentTimeMillis()
    private val screenTimings = ConcurrentHashMap<String, Long>()
    private val errorCounter = AtomicInteger(0)
    private var actionCount = 0L
    private var actionTotalMs = 0L
    private var startupRecorded = false
    private var networkRegistered = false

    private val _snapshot = MutableStateFlow(PerformanceSnapshot())
    val snapshot: StateFlow<PerformanceSnapshot> = _snapshot.asStateFlow()

    fun initNetworkObserver(context: Context) {
        if (networkRegistered) return
        networkRegistered = true
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            updateCurrentNetwork(cm)
            val req = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = updateCurrentNetwork(cm)
                override fun onLost(network: Network) = updateCurrentNetwork(cm)
                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateCurrentNetwork(cm)
            })
        }
    }

    private fun updateCurrentNetwork(cm: ConnectivityManager) {
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val type = when {
            caps == null -> "OFFLINE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "4G/5G"
            else -> "ONLINE"
        }
        refreshMemoryAndEmit { it.copy(isNetworkOnline = online, networkType = type) }
    }

    fun markHomeReady() {
        if (startupRecorded) return
        startupRecorded = true
        val elapsed = (System.currentTimeMillis() - processStartMs).coerceAtLeast(1L)
        refreshMemoryAndEmit { it.copy(startupMs = elapsed) }
    }

    fun recordScreenTransition(route: String, durationMs: Long) {
        val safeMs = durationMs.coerceIn(0L, 10_000L)
        screenTimings[route] = safeMs
        refreshMemoryAndEmit {
            it.copy(
                lastScreenRoute = route,
                lastScreenLoadMs = safeMs,
                recentScreenTimings = screenTimings.toMap()
            )
        }
    }

    fun recordActionLatency(durationMs: Long) {
        actionCount++
        actionTotalMs += durationMs.coerceIn(0L, 10_000L)
        val avg = actionTotalMs / actionCount.coerceAtLeast(1L)
        refreshMemoryAndEmit { it.copy(avgActionLatencyMs = avg) }
    }

    fun recordError() {
        val total = errorCounter.incrementAndGet()
        refreshMemoryAndEmit { it.copy(errorCount = total) }
    }

    private fun refreshMemoryAndEmit(transform: (PerformanceSnapshot) -> PerformanceSnapshot) {
        val rt = Runtime.getRuntime()
        val usedMb = ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)).toInt()
        val maxMb = (rt.maxMemory() / (1024 * 1024)).toInt()
        _snapshot.update { cur -> transform(cur).copy(usedHeapMb = usedMb, maxHeapMb = maxMb) }
    }
}
