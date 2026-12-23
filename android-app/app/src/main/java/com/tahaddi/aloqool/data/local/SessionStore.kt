package com.tahaddi.aloqool.data.local

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.data.model.UserProfile

class SessionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("tahaddi_session_v1", Context.MODE_PRIVATE)
    private val gson = Gson()

    var accessToken: String
        get() = prefs.getString(KEY_ACCESS_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, value).apply()

    var refreshToken: String
        get() = prefs.getString(KEY_REFRESH_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_REFRESH_TOKEN, value).apply()

    var serverUrl: String
        get() = (prefs.getString(KEY_SERVER_URL, BuildConfig.DEFAULT_SERVER_URL)
            ?: BuildConfig.DEFAULT_SERVER_URL).trimEnd('/')
        set(value) = prefs.edit().putString(KEY_SERVER_URL, value.trim().trimEnd('/')).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, "ar") ?: "ar"
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var isDarkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()

    var fcmToken: String
        get() = prefs.getString(KEY_FCM_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_FCM_TOKEN, value).apply()

    fun saveUser(user: UserProfile) {
        prefs.edit().putString(KEY_CACHED_USER, gson.toJson(user)).apply()
    }

    fun getCachedUser(): UserProfile? {
        val raw = prefs.getString(KEY_CACHED_USER, null) ?: return null
        return runCatching { gson.fromJson(raw, UserProfile::class.java) }.getOrNull()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_CACHED_USER)
            .apply()
    }

    companion object {
        private const val KEY_ACCESS_TOKEN = "access_token"
        private const val KEY_REFRESH_TOKEN = "refresh_token"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CACHED_USER = "cached_user"
    }
}
