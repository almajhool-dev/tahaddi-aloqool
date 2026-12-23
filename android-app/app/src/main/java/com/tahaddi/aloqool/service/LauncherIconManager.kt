package com.tahaddi.aloqool.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.os.Build
import com.tahaddi.aloqool.MainActivity

/**
 * Safely switches the Android Home Screen Launcher Icon live via 8 real <activity-alias> @mipmap icons.
 * Always verifies actual PackageManager component state (fixes OTA updates resetting enabled aliases)
 * and supports 1-tap pinned custom photo Home Screen shortcuts on Android 8+.
 */
object LauncherIconManager {

    private val aliasMap = mapOf(
        "ROYAL_CROWN" to "com.tahaddi.aloqool.LauncherRoyal",
        "ANON_CODER" to "com.tahaddi.aloqool.LauncherAnon",
        "CYBER_NEON" to "com.tahaddi.aloqool.LauncherCyber",
        "ESPORTS_FIRE" to "com.tahaddi.aloqool.LauncherEsports",
        "EMERALD_PRO" to "com.tahaddi.aloqool.LauncherEmerald",
        "IOS_MINIMAL" to "com.tahaddi.aloqool.LauncherIos",
        "OBSIDIAN_VIP" to "com.tahaddi.aloqool.LauncherObsidian",
        "COSMIC_MIND" to "com.tahaddi.aloqool.LauncherCosmic"
    )

    private const val PREFS = "tahaddi_launcher_icon_prefs"
    private const val KEY_ACTIVE = "active_icon"

    fun applyIfChanged(context: Context, presetKey: String) {
        val cleanKey = if (aliasMap.containsKey(presetKey)) presetKey else "ROYAL_CROWN"
        val pm = context.packageManager
        val targetClass = aliasMap[cleanKey] ?: return

        // Verify REAL PackageManager state directly (OTA installs can reset component states even if prefs match!)
        val targetState = runCatching {
            pm.getComponentEnabledSetting(ComponentName(context, targetClass))
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        val targetIsActive = targetState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (cleanKey == "ROYAL_CROWN" && targetState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        val anyOtherActive = aliasMap.any { (key, cls) ->
            if (key == cleanKey) return@any false
            val st = runCatching {
                pm.getComponentEnabledSetting(ComponentName(context, cls))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (key == "ROYAL_CROWN" && st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        }

        if (targetIsActive && !anyOtherActive) {
            return
        }

        runCatching {
            // Enable new alias FIRST so launcher always retains a valid entry point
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
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_ACTIVE, cleanKey).apply()
        }
    }

    /**
     * Pins ANY custom gallery photo chosen by the Owner directly to the Android Home Screen
     * as a standalone app shortcut (Android 8.0+ ShortcutManager API).
     */
    fun pinCustomHomeShortcut(context: Context, bitmap: Bitmap, label: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val sm = context.getSystemService(ShortcutManager::class.java) ?: return false
        if (!sm.isRequestPinShortcutSupported) return false
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val cleanLabel = label.trim().ifBlank { "تحدّي العقول" }
        val shortcut = ShortcutInfo.Builder(context, "tahaddi_custom_brand_${System.currentTimeMillis() / 60000}")
            .setShortLabel(cleanLabel)
            .setLongLabel(cleanLabel)
            .setIcon(Icon.createWithAdaptiveBitmap(bitmap))
            .setIntent(launchIntent)
            .build()
        return runCatching { sm.requestPinShortcut(shortcut, null) }.getOrDefault(false)
    }
}
