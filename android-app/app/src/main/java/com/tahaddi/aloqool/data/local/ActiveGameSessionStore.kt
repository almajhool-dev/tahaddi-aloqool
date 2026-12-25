package com.tahaddi.aloqool.data.local

import android.content.Context

/**
 * Isolated Persistent Match-Recovery Vault (Section 4 & Section 9):
 * Each engine (`DOMINO`, `LUDO`, `BILLIARDS`) has its OWN isolated key namespace so one game
 * can NEVER overwrite or corrupt another game's match state, AND navigating to another screen
 * or restarting the app immediately recovers the live Solo/AI or Online match!
 */
class ActiveGameSessionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tahaddi_engine_sessions_v10", Context.MODE_PRIVATE)

    fun saveEngineState(gameType: String, mode: String, stateJson: String, roomId: String? = null) {
        val k = gameType.trim().uppercase()
        prefs.edit()
            .putString("${k}_mode", mode)
            .putString("${k}_state_json", stateJson)
            .putString("${k}_room_id", roomId ?: "")
            .putLong("${k}_saved_at", System.currentTimeMillis())
            .apply()
    }

    fun loadEngineMode(gameType: String): String =
        prefs.getString("${gameType.trim().uppercase()}_mode", "MENU") ?: "MENU"

    fun loadEngineStateJson(gameType: String): String? =
        prefs.getString("${gameType.trim().uppercase()}_state_json", null)?.takeIf { it.isNotBlank() }

    fun loadEngineRoomId(gameType: String): String? =
        prefs.getString("${gameType.trim().uppercase()}_room_id", null)?.takeIf { it.isNotBlank() }

    fun hasActiveSavedMatch(gameType: String): Boolean {
        val m = loadEngineMode(gameType)
        return m == "AI" || m == "ONLINE"
    }

    fun clearEngineState(gameType: String) {
        val k = gameType.trim().uppercase()
        prefs.edit()
            .remove("${k}_mode")
            .remove("${k}_state_json")
            .remove("${k}_room_id")
            .remove("${k}_saved_at")
            .apply()
    }
}
