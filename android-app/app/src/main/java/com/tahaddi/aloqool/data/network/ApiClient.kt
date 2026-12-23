package com.tahaddi.aloqool.data.network

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, val errorKey: String, override val message: String) : IOException(message)

class ApiClient(private val session: SessionStore) {
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private suspend fun requestJson(
        method: String,
        path: String,
        body: Any? = null,
        auth: Boolean = true,
        retried: Boolean = false
    ): JsonObject = withContext(Dispatchers.IO) {
        val url = "${session.serverUrl}$path"
        val builder = Request.Builder()
            .url(url)
            .header("X-Client-Version", com.tahaddi.aloqool.BuildConfig.VERSION_CODE.toString())
            .header("X-Request-Timestamp", System.currentTimeMillis().toString())
            .header("X-Request-Nonce", java.util.UUID.randomUUID().toString())
        if (auth && session.accessToken.isNotBlank()) {
            builder.header("Authorization", "Bearer ${session.accessToken}")
        }
        val reqBody = body?.let { gson.toJson(it).toRequestBody(jsonMedia) }
        when (method) {
            "GET" -> builder.get()
            "POST" -> builder.post(reqBody ?: "{}".toRequestBody(jsonMedia))
            "PATCH" -> builder.patch(reqBody ?: "{}".toRequestBody(jsonMedia))
            "DELETE" -> builder.delete(reqBody)
        }

        http.newCall(builder.build()).execute().use { res ->
            val raw = res.body?.string().orEmpty()
            val obj = runCatching { gson.fromJson(raw, JsonObject::class.java) }.getOrNull() ?: JsonObject()

            if (res.code == 401 && auth && !retried && session.refreshToken.isNotBlank()) {
                if (refreshSessionTokens()) {
                    return@withContext requestJson(method, path, body, auth, retried = true)
                }
            }

            if (!res.isSuccessful) {
                val errKey = obj.get("error")?.asString ?: "HTTP_${res.code}"
                val msg = obj.get("message")?.asString ?: errKey
                throw ApiException(res.code, errKey, msg)
            }
            obj
        }
    }

    private fun refreshSessionTokens(): Boolean {
        return runCatching {
            val payload = gson.toJson(mapOf("refreshToken" to session.refreshToken)).toRequestBody(jsonMedia)
            val req = Request.Builder()
                .url("${session.serverUrl}/api/auth/refresh")
                .post(payload)
                .build()
            http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return false
                val obj = gson.fromJson(res.body?.string().orEmpty(), JsonObject::class.java)
                session.accessToken = obj.get("accessToken").asString
                session.refreshToken = obj.get("refreshToken").asString
                true
            }
        }.getOrDefault(false)
    }

    suspend fun signInWithGoogle(idToken: String): AuthResponse {
        val body = mutableMapOf<String, Any>("idToken" to idToken)
        if (session.fcmToken.isNotBlank()) body["fcmToken"] = session.fcmToken
        val obj = requestJson("POST", "/api/auth/google", body, auth = false)
        val authRes = gson.fromJson(obj, AuthResponse::class.java)
        session.accessToken = authRes.accessToken
        session.refreshToken = authRes.refreshToken
        session.saveUser(authRes.user)
        return authRes
    }

    suspend fun fetchMe(): UserProfile {
        val obj = requestJson("GET", "/api/auth/me")
        val user = gson.fromJson(obj.get("user"), UserProfile::class.java)
        session.saveUser(user)
        return user
    }

    suspend fun updateProfile(
        displayName: String? = null,
        username: String? = null,
        bio: String? = null,
        allowEmbarrassing: Boolean? = null,
        language: String? = null,
        theme: String? = null,
        soundEnabled: Boolean? = null
    ): UserProfile {
        val map = mutableMapOf<String, Any>()
        displayName?.let { map["displayName"] = it }
        username?.let { map["username"] = it }
        bio?.let { map["bio"] = it }
        allowEmbarrassing?.let { map["allowEmbarrassing"] = it }
        language?.let { map["language"] = it }
        theme?.let { map["theme"] = it }
        soundEnabled?.let { map["soundEnabled"] = it }
        val obj = requestJson("PATCH", "/api/users/me", map)
        val user = gson.fromJson(obj.get("user"), UserProfile::class.java)
        session.saveUser(user)
        return user
    }

    suspend fun uploadAvatar(imageBytes: ByteArray, mimeType: String = "image/jpeg"): UserProfile =
        withContext(Dispatchers.IO) {
            val part = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    "avatar.jpg",
                    imageBytes.toRequestBody(mimeType.toMediaType())
                )
                .build()
            val req = Request.Builder()
                .url("${session.serverUrl}/api/users/me/avatar")
                .header("Authorization", "Bearer ${session.accessToken}")
                .post(part)
                .build()
            http.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                val obj = gson.fromJson(raw, JsonObject::class.java)
                if (!res.isSuccessful) {
                    throw ApiException(res.code, obj.get("error")?.asString ?: "UPLOAD_FAILED", obj.get("message")?.asString ?: "Upload failed")
                }
                val user = gson.fromJson(obj.get("user"), UserProfile::class.java)
                session.saveUser(user)
                user
            }
        }

    suspend fun registerFcmToken(token: String) {
        session.fcmToken = token
        if (session.accessToken.isNotBlank()) {
            runCatching { requestJson("POST", "/api/users/me/fcm-token", mapOf("fcmToken" to token)) }
        }
    }

    suspend fun searchUsers(query: String): List<PlayerSummary> {
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        val obj = requestJson("GET", "/api/users/search?q=$encoded")
        return gson.fromJson(obj.get("users"), object : TypeToken<List<PlayerSummary>>() {}.type) ?: emptyList()
    }

    suspend fun getFriends(): FriendsPayload {
        val obj = requestJson("GET", "/api/friends")
        return gson.fromJson(obj, FriendsPayload::class.java)
    }

    suspend fun sendFriendRequest(targetUserId: String) {
        requestJson("POST", "/api/friends/request", mapOf("targetUserId" to targetUserId))
    }

    suspend fun acceptFriendRequest(friendshipId: String) {
        requestJson("POST", "/api/friends/$friendshipId/accept")
    }

    suspend fun rejectFriendRequest(friendshipId: String) {
        requestJson("POST", "/api/friends/$friendshipId/reject")
    }

    suspend fun getChallenges(): List<ChallengeItem> {
        val obj = requestJson("GET", "/api/challenges")
        return gson.fromJson(obj.get("challenges"), object : TypeToken<List<ChallengeItem>>() {}.type) ?: emptyList()
    }

    suspend fun sendChallenge(
        receiverId: String,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int
    ): ChallengeItem {
        val obj = requestJson(
            "POST",
            "/api/challenges",
            mapOf(
                "receiverId" to receiverId,
                "categoryId" to categoryId,
                "difficulty" to difficulty,
                "roundsPerPlayer" to roundsPerPlayer,
                "timeLimitSeconds" to timeLimitSeconds
            )
        )
        return gson.fromJson(obj.get("challenge"), ChallengeItem::class.java)
    }

    suspend fun acceptChallenge(challengeId: String): RoomDto {
        val obj = requestJson("POST", "/api/challenges/$challengeId/accept")
        return gson.fromJson(obj.get("room"), RoomDto::class.java)
    }

    suspend fun rejectChallenge(challengeId: String) {
        requestJson("POST", "/api/challenges/$challengeId/reject")
    }

    suspend fun getCategories(includeSensitive: Boolean? = null): List<CategoryItem> {
        val suffix = includeSensitive?.let { "?includeSensitive=$it" } ?: ""
        val obj = requestJson("GET", "/api/categories$suffix")
        return gson.fromJson(obj.get("categories"), object : TypeToken<List<CategoryItem>>() {}.type) ?: emptyList()
    }

    suspend fun getPublicRooms(): List<RoomDto> {
        val obj = requestJson("GET", "/api/rooms/public")
        return gson.fromJson(obj.get("rooms"), object : TypeToken<List<RoomDto>>() {}.type) ?: emptyList()
    }

    suspend fun createRoom(
        name: String,
        visibility: String,
        maxPlayers: Int,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int,
        allowEmbarrassing: Boolean,
        voiceEnabled: Boolean
    ): RoomDto {
        val obj = requestJson(
            "POST",
            "/api/rooms",
            mapOf(
                "name" to name,
                "visibility" to visibility,
                "maxPlayers" to maxPlayers,
                "categoryId" to categoryId,
                "difficulty" to difficulty,
                "roundsPerPlayer" to roundsPerPlayer,
                "timeLimitSeconds" to timeLimitSeconds,
                "allowEmbarrassing" to allowEmbarrassing,
                "voiceEnabled" to voiceEnabled
            )
        )
        return gson.fromJson(obj.get("room"), RoomDto::class.java)
    }

    suspend fun joinRoomByCode(code: String): Pair<RoomDto, MatchSnapshotDto?> {
        val obj = requestJson("POST", "/api/rooms/join-by-code", mapOf("code" to code.trim().uppercase()))
        val room = gson.fromJson(obj.get("room"), RoomDto::class.java)
        val match = obj.get("activeMatch")?.takeIf { !it.isJsonNull }?.let { gson.fromJson(it, MatchSnapshotDto::class.java) }
        return room to match
    }

    suspend fun joinRoom(roomId: String): Pair<RoomDto, MatchSnapshotDto?> {
        val obj = requestJson("POST", "/api/rooms/$roomId/join")
        val room = gson.fromJson(obj.get("room"), RoomDto::class.java)
        val match = obj.get("activeMatch")?.takeIf { !it.isJsonNull }?.let { gson.fromJson(it, MatchSnapshotDto::class.java) }
        return room to match
    }

    suspend fun leaveRoom(roomId: String) {
        requestJson("POST", "/api/rooms/$roomId/leave")
    }

    suspend fun inviteToRoom(roomId: String, friendUserId: String) {
        requestJson("POST", "/api/rooms/$roomId/invite", mapOf("friendUserId" to friendUserId))
    }

    suspend fun updateRoomSettings(
        roomId: String,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int,
        allowEmbarrassing: Boolean
    ): RoomDto {
        val obj = requestJson(
            "PATCH",
            "/api/rooms/$roomId/settings",
            mapOf(
                "categoryId" to categoryId,
                "difficulty" to difficulty,
                "roundsPerPlayer" to roundsPerPlayer,
                "timeLimitSeconds" to timeLimitSeconds,
                "allowEmbarrassing" to allowEmbarrassing
            )
        )
        return gson.fromJson(obj.get("room"), RoomDto::class.java)
    }

    suspend fun startMatch(roomId: String): MatchSnapshotDto {
        val obj = requestJson("POST", "/api/rooms/$roomId/start-match")
        return gson.fromJson(obj.get("match"), MatchSnapshotDto::class.java)
    }

    suspend fun getLeaderboard(scope: String): List<LeaderboardEntry> {
        val obj = requestJson("GET", "/api/leaderboard?scope=$scope")
        return gson.fromJson(obj.get("leaderboard"), object : TypeToken<List<LeaderboardEntry>>() {}.type) ?: emptyList()
    }

    suspend fun getBadges(): List<BadgeDto> {
        val obj = requestJson("GET", "/api/badges")
        return gson.fromJson(obj.get("badges"), object : TypeToken<List<BadgeDto>>() {}.type) ?: emptyList()
    }

    suspend fun getMatchHistory(): List<MatchHistoryEntry> {
        val obj = requestJson("GET", "/api/matches/history")
        return gson.fromJson(obj.get("matches"), object : TypeToken<List<MatchHistoryEntry>>() {}.type) ?: emptyList()
    }

    suspend fun getNotifications(): List<NotificationDto> {
        val obj = requestJson("GET", "/api/notifications")
        return gson.fromJson(obj.get("notifications"), object : TypeToken<List<NotificationDto>>() {}.type) ?: emptyList()
    }

    suspend fun markNotificationsRead() {
        requestJson("POST", "/api/notifications/read-all")
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String) {
        requestJson(
            "POST",
            "/api/reports",
            mapOf("targetType" to targetType, "targetId" to targetId, "reason" to reason, "details" to details)
        )
    }

    suspend fun fetchPublicConfig(): Map<String, String> {
        val obj = requestJson("GET", "/api/config/public", auth = false)
        val settingsObj = obj.getAsJsonObject("settings") ?: return emptyMap()
        val result = mutableMapOf<String, String>()
        settingsObj.entrySet().forEach { (k, v) ->
            if (!v.isJsonNull) result[k] = v.asString
        }
        return result
    }
}
