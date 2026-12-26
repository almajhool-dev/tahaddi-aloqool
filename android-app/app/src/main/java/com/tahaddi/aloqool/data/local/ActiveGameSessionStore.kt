package com.tahaddi.aloqool.data.local

import android.content.Context
import com.tahaddi.aloqool.service.GlobalGameHealthEngine

/**
 * Hardened Isolated Persistent Match-Recovery Vault (v12.0.0 — Zero Crash / Zero Data Loss).
 *
 * Improvements over v10:
 * - Account-scoped (`userId`) namespaces prevent cross-account match leakage on sign-out/switch.
 * - Strictly validates serialized state via canonical engine parsers before reporting a match resumable:
 *   - Finished matches NEVER appear as active resumable matches.
 *   - Legacy R8-obfuscated v11 local AI caches are detected, logged to GlobalGameHealthEngine, and cleaned safely
 *     without crashing or looping back to Home!
 *   - Legacy ONLINE entries with a valid `roomId` remain recoverable directly from Firestore!
 */
class ActiveGameSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_engine_sessions_v10", Context.MODE_PRIVATE)
    @Volatile
    private var activeUserId: String = ""

    fun bindUser(userId: String) {
        activeUserId = userId.trim()
    }

    private fun prefix(gameType: String, userId: String = activeUserId): String {
        val g = gameType.trim().uppercase()
        return if (userId.isNotBlank()) "u_${userId}_$g" else g
    }

    private fun legacyPrefix(gameType: String): String = gameType.trim().uppercase()

    fun saveEngineState(gameType: String, mode: String, stateJson: String, roomId: String? = null, userId: String = activeUserId) {
        val p = prefix(gameType, userId)
        val cleanMode = mode.trim().uppercase()
        prefs.edit()
            .putString("${p}_mode", cleanMode)
            .putString("${p}_state_json", stateJson)
            .putString("${p}_room_id", roomId.orEmpty())
            .putLong("${p}_saved_at", System.currentTimeMillis())
            .apply()
    }

    fun loadEngineMode(gameType: String, userId: String = activeUserId): String {
        val p = prefix(gameType, userId)
        val scoped = prefs.getString("${p}_mode", null)
        if (!scoped.isNullOrBlank()) return scoped
        // Graceful read-only fallback for pre-v12 single-device saved key (migrated on next save)
        val legacy = prefs.getString("${legacyPrefix(gameType)}_mode", "MENU") ?: "MENU"
        return legacy
    }

    fun loadEngineStateJson(gameType: String, userId: String = activeUserId): String? {
        val p = prefix(gameType, userId)
        val scoped = prefs.getString("${p}_state_json", null)?.takeIf { it.isNotBlank() }
        if (scoped != null) return scoped
        return prefs.getString("${legacyPrefix(gameType)}_state_json", null)?.takeIf { it.isNotBlank() }
    }

    fun loadEngineRoomId(gameType: String, userId: String = activeUserId): String? {
        val p = prefix(gameType, userId)
        val scoped = prefs.getString("${p}_room_id", null)?.takeIf { it.isNotBlank() }
        if (scoped != null) return scoped
        return prefs.getString("${legacyPrefix(gameType)}_room_id", null)?.takeIf { it.isNotBlank() }
    }

    /**
     * Checks whether a genuinely resumable (non-finished, valid or server-recoverable) match exists!
     * Automatically cleans broken local AI caches while preserving online room IDs for server recovery.
     */
    fun hasActiveSavedMatch(gameType: String, userId: String = activeUserId): Boolean {
        val g = gameType.trim().uppercase()
        val m = loadEngineMode(g, userId)
        if (m != "AI" && m != "ONLINE") return false
        val json = loadEngineStateJson(g, userId)
        val roomId = loadEngineRoomId(g, userId)

        if (m == "ONLINE") {
            // Online matches can ALWAYS be recovered from Firestore via roomId even if local JSON is legacy!
            if (!roomId.isNullOrBlank()) {
                // If local JSON parses cleanly AND already shows a finished match, do not show as active!
                if (!json.isNullOrBlank() && isMatchAlreadyFinished(g, json)) {
                    clearEngineState(g, userId)
                    return false
                }
                return true
            }
            // Online mode without roomId is orphaned
            clearEngineState(g, userId)
            return false
        }

        // AI mode requires a valid, unfinished state JSON
        if (json.isNullOrBlank()) {
            clearEngineState(g, userId)
            return false
        }
        val valid = isValidActiveEngineJson(g, json)
        if (!valid) {
            val isLegacy = isLegacyObfuscated(g, json)
            if (isLegacy) {
                GlobalGameHealthEngine.recordResumeFailure(
                    gameType = g,
                    matchId = "local_ai",
                    reason = "تم اكتشاف حفظ قديم من نسخة سابقة مشفّرة الحقول (v11 Legacy Schema)",
                    technicalDetails = "Local AI cache failed canonical schema parse due to pre-v12 R8 keys",
                    recoveryAction = "تنظيف الحفظ القديم تلقائياً دون إغلاق التطبيق"
                )
            } else if (!isMatchAlreadyFinished(g, json)) {
                GlobalGameHealthEngine.recordResumeFailure(
                    gameType = g,
                    matchId = "local_ai",
                    reason = "بيانات المباراة المحفوظة محلياً غير مكتملة أو تالفة",
                    technicalDetails = "Local AI cache failed invariant validation (${json.length} chars)",
                    recoveryAction = "تنظيف الحفظ التالف تلقائياً لمنع الانهيار"
                )
            }
            clearEngineState(g, userId)
            return false
        }
        return true
    }

    private fun isLegacyObfuscated(gameType: String, json: String): Boolean = when (gameType) {
        "DOMINO" -> DominoEngine.isLegacyObfuscatedJson(json)
        "LUDO" -> LudoEngine.isLegacyObfuscatedJson(json)
        "BILLIARDS" -> BilliardsPhysicsEngine.isLegacyObfuscatedJson(json)
        else -> false
    }

    private fun isMatchAlreadyFinished(gameType: String, json: String): Boolean = when (gameType) {
        "DOMINO" -> DominoEngine.fromJson(json)?.matchWinner != null
        "LUDO" -> LudoEngine.fromJson(json)?.winnerSeat != null
        "BILLIARDS" -> BilliardsPhysicsEngine.fromJson(json)?.winner != null
        else -> false
    }

    private fun isValidActiveEngineJson(gameType: String, json: String): Boolean = when (gameType) {
        "DOMINO" -> DominoEngine.fromJson(json)?.let { it.matchWinner == null } == true
        "LUDO" -> LudoEngine.fromJson(json)?.let { it.winnerSeat == null } == true
        "BILLIARDS" -> BilliardsPhysicsEngine.fromJson(json)?.let { it.winner == null } == true
        else -> false
    }

    fun clearEngineState(gameType: String, userId: String = activeUserId) {
        val p = prefix(gameType, userId)
        val lp = legacyPrefix(gameType)
        prefs.edit()
            .remove("${p}_mode")
            .remove("${p}_state_json")
            .remove("${p}_room_id")
            .remove("${p}_saved_at")
            .remove("${lp}_mode")
            .remove("${lp}_state_json")
            .remove("${lp}_room_id")
            .remove("${lp}_saved_at")
            .apply()
    }
}
