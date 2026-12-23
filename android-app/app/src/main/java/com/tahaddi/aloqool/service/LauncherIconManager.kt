package com.tahaddi.aloqool.service

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Safely switches the Android Home Screen Launcher Icon live via manifest <activity-alias> presets.
 */
object LauncherIconManager {

    private val aliasMap = mapOf(
        "ROYAL_CROWN" to "com.tahaddi.aloqool.LauncherRoyal",
        "IOS_MINIMAL" to "com.tahaddi.aloqool.LauncherIos",
        "ESPORTS_FIRE" to "com.tahaddi.aloqool.LauncherEsports",
        "CYBER_NEON" to "com.tahaddi.aloqool.LauncherCyber",
        "EMERALD_PRO" to "com.tahaddi.aloqool.LauncherEmerald",
        "OBSIDIAN_VIP" to "com.tahaddi.aloqool.LauncherObsidian"
    )

    private const val PREFS = "tahaddi_launcher_icon_prefs"
    private const val KEY_ACTIVE = "active_icon"

    fun applyIfChanged(context: Context, presetKey: String) {
        val cleanKey = if (aliasMap.containsKey(presetKey)) presetKey else "ROYAL_CROWN"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = prefs.getString(KEY_ACTIVE, "ROYAL_CROWN") ?: "ROYAL_CROWN"
        if (current == cleanKey) return

        val pm = context.packageManager
        val targetClass = aliasMap[cleanKey] ?: return
        runCatching {
            // Enable new alias FIRST so launcher always has a valid entry point
            pm.setComponentEnabledSetting(
                ComponentName(context, targetClass),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            // Disable all other aliases
            aliasMap.forEach { (key, cls) ->
                if (key != cleanKey) {
                    pm.setComponentEnabledSetting(
                        ComponentName(context, cls),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
            prefs.edit().putString(KEY_ACTIVE, cleanKey).apply()
        }
    }
}
