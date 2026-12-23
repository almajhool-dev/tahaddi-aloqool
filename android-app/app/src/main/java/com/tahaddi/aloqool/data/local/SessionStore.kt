package com.tahaddi.aloqool.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.data.model.UserProfile
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM Encrypted Session Store +
 * Account-Scoped Persistent Question History (never wiped on logout/re-login and synced with Cloud Firestore!).
 */
class SessionStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("tahaddi_secure_vault_v2", Context.MODE_PRIVATE)
    private val gson = Gson()

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    private fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
            val iv = cipher.iv
            val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + ciphertext.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    private fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= 12) return ""
            val iv = combined.copyOfRange(0, 12)
            val ciphertext = combined.copyOfRange(12, combined.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }

    var accessToken: String
        get() = decrypt(prefs.getString(KEY_ACCESS_TOKEN, "") ?: "")
        set(value) = prefs.edit().putString(KEY_ACCESS_TOKEN, encrypt(value)).apply()

    var refreshToken: String
        get() = decrypt(prefs.getString(KEY_REFRESH_TOKEN, "") ?: "")
        set(value) = prefs.edit().putString(KEY_REFRESH_TOKEN, encrypt(value)).apply()

    val serverUrl: String
        get() = BuildConfig.DEFAULT_SERVER_URL.trimEnd('/')

    var activeUserId: String
        get() = prefs.getString(KEY_ACTIVE_UID, "guest") ?: "guest"
        set(value) = prefs.edit().putString(KEY_ACTIVE_UID, value.ifBlank { "guest" }).apply()

    var language: String
        get() = prefs.getString(KEY_LANGUAGE, "ar") ?: "ar"
        set(value) = prefs.edit().putString(KEY_LANGUAGE, value).apply()

    var isDarkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()

    var soundEnabled: Boolean
        get() = prefs.getBoolean(KEY_SOUND_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_SOUND_ENABLED, value).apply()

    var countryIso: String
        get() = prefs.getString("country_iso", "IQ") ?: "IQ"
        set(value) = prefs.edit().putString("country_iso", value).apply()

    var dialectCode: String
        get() = prefs.getString("dialect_code", "iq") ?: "iq"
        set(value) = prefs.edit().putString("dialect_code", value).apply()

    var preferredDifficulty: String
        get() = prefs.getString("pref_difficulty", "medium") ?: "medium"
        set(value) = prefs.edit().putString("pref_difficulty", value).apply()

    var phoneticName: String
        get() = prefs.getString("phonetic_name", "") ?: ""
        set(value) = prefs.edit().putString("phonetic_name", value).apply()

    var fcmToken: String
        get() = prefs.getString(KEY_FCM_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_FCM_TOKEN, value).apply()

    // --- Account-Scoped Persistent Question History (Survives App Restart, Logout/Login & Phone Switch!) ---
    private fun historyKeyFor(uid: String = activeUserId): String = "q_history_v4_${uid.ifBlank { "guest" }}"

    private fun loadHistoryMap(uid: String = activeUserId): MutableMap<String, QuestionHistoryRecord> {
        val raw = prefs.getString(historyKeyFor(uid), null) ?: return linkedMapOf()
        val type = object : TypeToken<LinkedHashMap<String, QuestionHistoryRecord>>() {}.type
        return runCatching {
            gson.fromJson<LinkedHashMap<String, QuestionHistoryRecord>>(raw, type) ?: linkedMapOf()
        }.getOrDefault(linkedMapOf())
    }

    private fun saveHistoryMap(map: Map<String, QuestionHistoryRecord>, uid: String = activeUserId) {
        prefs.edit().putString(historyKeyFor(uid), gson.toJson(map)).apply()
    }

    fun getAllQuestionHistory(uid: String = activeUserId): List<QuestionHistoryRecord> =
        loadHistoryMap(uid).values.toList()

    fun getSeenLocalQuestionIds(uid: String = activeUserId): MutableSet<String> =
        loadHistoryMap(uid).keys.toMutableSet()

    fun getSeenQuestionFingerprints(uid: String = activeUserId): MutableSet<String> =
        loadHistoryMap(uid).values.mapNotNull { it.textFingerprint.takeIf(String::isNotBlank) }.toMutableSet()

    fun getSeenSemanticTokenSets(uid: String = activeUserId): List<Set<String>> =
        loadHistoryMap(uid).values.mapNotNull { rec ->
            rec.semanticSignature.takeIf { it.isNotEmpty() }?.toSet()
        }

    fun recordQuestionSeen(record: QuestionHistoryRecord) {
        val uid = record.userId.ifBlank { activeUserId }
        val map = loadHistoryMap(uid)
        val prev = map[record.questionId]
        val merged = if (prev != null) {
            prev.copy(
                seenAt = record.seenAt.ifBlank { prev.seenAt },
                wasCorrect = record.wasCorrect ?: prev.wasCorrect,
                seenCount = prev.seenCount + 1,
                textFingerprint = record.textFingerprint.ifBlank { prev.textFingerprint },
                semanticSignature = record.semanticSignature.ifEmpty { prev.semanticSignature }
            )
        } else {
            record.copy(userId = uid)
        }
        map[record.questionId] = merged
        saveHistoryMap(map, uid)
    }

    /**
     * Merges Cloud Firestore question history fetched on sign-in into the local account vault
     * so switching to a brand-new phone restores 100% of previously seen questions!
     */
    fun mergeCloudQuestionHistory(uid: String, cloudRecords: List<QuestionHistoryRecord>) {
        if (uid.isBlank() || cloudRecords.isEmpty()) return
        val map = loadHistoryMap(uid)
        for (rec in cloudRecords) {
            if (rec.questionId.isBlank()) continue
            val existing = map[rec.questionId]
            if (existing == null || rec.seenCount >= existing.seenCount) {
                map[rec.questionId] = rec.copy(userId = uid)
            }
        }
        saveHistoryMap(map, uid)
    }

    // --- User Preferences: Favorite Categories & Favorite Questions ---
    fun getFavoriteCategoryIds(): Set<String> =
        (prefs.getStringSet("fav_cats_$activeUserId", emptySet()) ?: emptySet()).toSet()

    fun toggleFavoriteCategory(categoryId: String): Set<String> {
        val cur = getFavoriteCategoryIds().toMutableSet()
        if (!cur.add(categoryId)) cur.remove(categoryId)
        prefs.edit().putStringSet("fav_cats_$activeUserId", cur).apply()
        return cur
    }

    fun getFavoriteQuestionIds(): Set<String> =
        (prefs.getStringSet("fav_qs_$activeUserId", emptySet()) ?: emptySet()).toSet()

    fun toggleFavoriteQuestion(questionId: String): Set<String> {
        val cur = getFavoriteQuestionIds().toMutableSet()
        if (!cur.add(questionId)) cur.remove(questionId)
        prefs.edit().putStringSet("fav_qs_$activeUserId", cur).apply()
        return cur
    }

    fun getFavoriteTemplateIds(): Set<String> =
        (prefs.getStringSet(KEY_FAVORITE_TEMPLATES, emptySet()) ?: emptySet()).toSet()

    fun toggleFavoriteTemplateId(templateId: String): Set<String> {
        val current = getFavoriteTemplateIds().toMutableSet()
        if (!current.add(templateId)) current.remove(templateId)
        prefs.edit().putStringSet(KEY_FAVORITE_TEMPLATES, current).apply()
        return current
    }

    fun getFavoriteAudioIds(): Set<String> =
        (prefs.getStringSet("fav_audio_$activeUserId", emptySet()) ?: emptySet()).toSet()

    fun toggleFavoriteAudio(trackId: String): Set<String> {
        val cur = getFavoriteAudioIds().toMutableSet()
        if (!cur.add(trackId)) cur.remove(trackId)
        prefs.edit().putStringSet("fav_audio_$activeUserId", cur).apply()
        return cur
    }

    fun getRecentAudioHistory(): List<String> {
        val raw = prefs.getString("recent_audio_$activeUserId", null) ?: return emptyList()
        return runCatching { gson.fromJson(raw, Array<String>::class.java)?.toList() ?: emptyList() }.getOrDefault(emptyList())
    }

    fun recordAudioPlayed(trackId: String) {
        val list = getRecentAudioHistory().toMutableList()
        list.remove(trackId)
        list.add(0, trackId)
        prefs.edit().putString("recent_audio_$activeUserId", gson.toJson(list.take(30))).apply()
    }

    fun saveUser(user: UserProfile) {
        activeUserId = user.id
        prefs.edit().putString(KEY_CACHED_USER, encrypt(gson.toJson(user))).apply()
    }

    fun getCachedUser(): UserProfile? {
        val raw = decrypt(prefs.getString(KEY_CACHED_USER, "") ?: "")
        if (raw.isBlank()) return null
        return runCatching { gson.fromJson(raw, UserProfile::class.java) }.getOrNull()
    }

    /**
     * Logging out clears ONLY auth tokens & cached profile — NEVER deletes the account's Question History!
     */
    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_CACHED_USER)
            .apply()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tahaddi_aes256_vault_key"
        private const val KEY_ACCESS_TOKEN = "enc_access_token"
        private const val KEY_REFRESH_TOKEN = "enc_refresh_token"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CACHED_USER = "enc_cached_user"
        private const val KEY_FAVORITE_TEMPLATES = "favorite_templates"
    }
}
