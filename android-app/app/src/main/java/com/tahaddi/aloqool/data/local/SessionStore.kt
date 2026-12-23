package com.tahaddi.aloqool.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.google.gson.Gson
import com.tahaddi.aloqool.BuildConfig
import com.tahaddi.aloqool.data.model.UserProfile
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-256-GCM Encrypted Session Store.
 * Protects JWT access & refresh tokens at rest across Android 6.0 (API 23) to Android 15 (API 35).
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

    // Always locked to the compiled HTTPS production backend (prevents tampering / MITM redirect)
    val serverUrl: String
        get() = BuildConfig.DEFAULT_SERVER_URL.trimEnd('/')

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

    var fcmToken: String
        get() = prefs.getString(KEY_FCM_TOKEN, "") ?: ""
        set(value) = prefs.edit().putString(KEY_FCM_TOKEN, value).apply()

    private fun ensureBankVersionFresh() {
        val ver = prefs.getInt(KEY_QBANK_VERSION, 0)
        if (ver < CURRENT_QBANK_VERSION) {
            prefs.edit()
                .remove(KEY_SEEN_LOCAL_QS)
                .remove(KEY_SEEN_ORDER_JSON)
                .remove(KEY_SEEN_FINGERPRINTS)
                .putInt(KEY_QBANK_VERSION, CURRENT_QBANK_VERSION)
                .apply()
        }
    }

    fun getSeenLocalQuestionIds(): MutableSet<String> {
        ensureBankVersionFresh()
        return getSeenQuestionOrder().toMutableSet()
    }

    fun getSeenQuestionOrder(): MutableList<String> {
        ensureBankVersionFresh()
        val raw = prefs.getString(KEY_SEEN_ORDER_JSON, null)
        if (!raw.isNullOrBlank()) {
            val parsed = runCatching {
                gson.fromJson(raw, Array<String>::class.java)?.toMutableList()
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return (prefs.getStringSet(KEY_SEEN_LOCAL_QS, emptySet()) ?: emptySet()).toMutableList()
    }

    fun getSeenQuestionFingerprints(): MutableSet<String> {
        ensureBankVersionFresh()
        return (prefs.getStringSet(KEY_SEEN_FINGERPRINTS, emptySet()) ?: emptySet()).toMutableSet()
    }

    fun markLocalQuestionSeen(id: String, textFingerprint: String = "") {
        ensureBankVersionFresh()
        val order = getSeenQuestionOrder()
        order.remove(id)
        order.add(id)
        val trimmedOrder = if (order.size > MAX_SEEN_HISTORY) order.takeLast(MAX_SEEN_HISTORY) else order
        val fps = getSeenQuestionFingerprints()
        if (textFingerprint.isNotBlank()) {
            fps.add(textFingerprint)
        }
        val trimmedFps = if (fps.size > MAX_SEEN_HISTORY) fps.toList().takeLast(MAX_SEEN_HISTORY).toSet() else fps
        prefs.edit()
            .putString(KEY_SEEN_ORDER_JSON, gson.toJson(trimmedOrder))
            .putStringSet(KEY_SEEN_FINGERPRINTS, trimmedFps)
            .apply()
    }

    /**
     * When a player has completed every single unique question in a specialty (105–150+ questions),
     * release ONLY the oldest 50% of that category so the most recently played half remains locked out!
     */
    fun rotateOldestHalfForCategory(categoryPrefix: String, categoryIdToFp: Map<String, String>) {
        ensureBankVersionFresh()
        val order = getSeenQuestionOrder()
        val catIndices = order.mapIndexedNotNull { idx, id ->
            if (id.startsWith(categoryPrefix) || categoryIdToFp.containsKey(id)) idx else null
        }
        if (catIndices.isEmpty()) return
        val dropCount = (catIndices.size / 2).coerceAtLeast(1)
        val dropIdxSet = catIndices.take(dropCount).toSet()
        val droppedIds = dropIdxSet.map { order[it] }.toSet()
        val remainingOrder = order.filterIndexed { idx, _ -> idx !in dropIdxSet }
        val droppedFps = droppedIds.mapNotNull { categoryIdToFp[it] }.toSet()
        val remainingFps = getSeenQuestionFingerprints().filterNot { it in droppedFps }.toSet()
        prefs.edit()
            .putString(KEY_SEEN_ORDER_JSON, gson.toJson(remainingOrder))
            .putStringSet(KEY_SEEN_FINGERPRINTS, remainingFps)
            .apply()
    }

    fun clearSeenLocalQuestionsForCategory(prefix: String) {
        ensureBankVersionFresh()
        val remaining = getSeenQuestionOrder().filterNot { it.startsWith(prefix) }
        prefs.edit()
            .putString(KEY_SEEN_ORDER_JSON, gson.toJson(remaining))
            .apply()
    }

    fun getFavoriteTemplateIds(): Set<String> =
        (prefs.getStringSet(KEY_FAVORITE_TEMPLATES, emptySet()) ?: emptySet()).toSet()

    fun toggleFavoriteTemplateId(templateId: String): Set<String> {
        val current = getFavoriteTemplateIds().toMutableSet()
        if (!current.add(templateId)) current.remove(templateId)
        prefs.edit().putStringSet(KEY_FAVORITE_TEMPLATES, current).apply()
        return current
    }

    fun saveUser(user: UserProfile) {
        prefs.edit().putString(KEY_CACHED_USER, encrypt(gson.toJson(user))).apply()
    }

    fun getCachedUser(): UserProfile? {
        val raw = decrypt(prefs.getString(KEY_CACHED_USER, "") ?: "")
        if (raw.isBlank()) return null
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
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "tahaddi_aes256_vault_key"
        private const val KEY_ACCESS_TOKEN = "enc_access_token"
        private const val KEY_REFRESH_TOKEN = "enc_refresh_token"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_FCM_TOKEN = "fcm_token"
        private const val KEY_CACHED_USER = "enc_cached_user"
        private const val KEY_SEEN_LOCAL_QS = "seen_local_questions"
        private const val KEY_SEEN_ORDER_JSON = "seen_local_order_v3"
        private const val KEY_SEEN_FINGERPRINTS = "seen_text_fps_v3"
        private const val KEY_QBANK_VERSION = "qbank_version"
        private const val CURRENT_QBANK_VERSION = 3
        private const val MAX_SEEN_HISTORY = 6000
        private const val KEY_FAVORITE_TEMPLATES = "favorite_templates"
    }
}
