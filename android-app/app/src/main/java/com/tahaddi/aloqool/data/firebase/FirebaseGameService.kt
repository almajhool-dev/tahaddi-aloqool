package com.tahaddi.aloqool.data.firebase

import android.app.Activity
import android.content.Context
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.tahaddi.aloqool.data.local.LocalQuestion
import com.tahaddi.aloqool.data.local.LocalUnlimitedQuestionEngine
import com.tahaddi.aloqool.data.local.SessionStore
import com.tahaddi.aloqool.data.model.*
import com.tahaddi.aloqool.service.Totp2FAHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 100% Serverless Live Cloud Backend powered by Google Firebase Auth + Cloud Firestore (Free Forever Spark Plan).
 * Supports real-time multiplayer rooms, challenges, alternating-turn matches, mandatory tie-breaker,
 * WebRTC voice signaling, spectator isolation, levels 1-100, badges, leaderboards, and live In-App Admin Studio.
 */
class FirebaseGameService(
    private val context: Context,
    private val session: SessionStore
) {
    companion object {
        const val OWNER_ADMIN_EMAIL = "pendragonartoriasama@gmail.com"
    }

    val auth: FirebaseAuth = FirebaseAuth.getInstance()
    val db: FirebaseFirestore = FirebaseFirestore.getInstance().apply {
        runCatching {
            firestoreSettings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                .build()
        }
    }
    val questionEngine = LocalUnlimitedQuestionEngine(context, session)

    private val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    private fun nowIso(): String = isoFormat.format(Date())

    fun currentUid(): String? = auth.currentUser?.uid

    fun isCurrentUserAdmin(): Boolean {
        val email = auth.currentUser?.email ?: return false
        return email.equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
    }

    // --- 1. Live Remote Config, Force Update & Custom Theme Media ---
    fun observeRemoteConfig(onUpdate: (Map<String, String>) -> Unit): ListenerRegistration {
        return db.collection("config").document("public").addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val map = mutableMapOf<String, String>()
                snap.data?.forEach { (k, v) -> if (v != null) map[k] = v.toString() }
                onUpdate(map)
            }
        }
    }

    fun observeThemeMedia(
        onUpdate: (logoDataUri: String?, previousLogoUri: String?, bgDataUri: String?, identityVersion: Int) -> Unit
    ): ListenerRegistration {
        return db.collection("config").document("theme").addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                onUpdate(
                    snap.getString("customLogoUri")?.takeIf { it.isNotBlank() },
                    snap.getString("previousLogoUri")?.takeIf { it.isNotBlank() },
                    snap.getString("customBgUri")?.takeIf { it.isNotBlank() },
                    (snap.getLong("identityVersion") ?: 1L).toInt()
                )
            } else {
                onUpdate(null, null, null, 1)
            }
        }
    }

    // --- 2. Google Sign-In via Firebase Auth ---
    suspend fun signInWithGoogleIdToken(idToken: String): UserProfile {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = auth.signInWithCredential(credential).await()
        val fUser = result.user ?: throw IllegalStateException("Firebase user missing after Google sign-in")
        return ensureUserDocument(
            uid = fUser.uid,
            email = fUser.email.orEmpty().lowercase(),
            displayName = fUser.displayName ?: fUser.email?.substringBefore("@") ?: "لاعب",
            photoUrl = fUser.photoUrl?.toString()
        )
    }

    /**
     * Universal Firebase OAuth fallback (Chrome Custom Tab / browser Google Sign-In).
     * Works on 100% of Android devices even when Credential Manager / One-Tap reports "No credentials available".
     */
    suspend fun signInWithGoogleWebOAuth(activity: Activity): UserProfile {
        val provider = OAuthProvider.newBuilder("google.com")
            .setScopes(listOf("email", "profile"))
            .addCustomParameter("prompt", "select_account")
            .build()
        val pending = auth.pendingAuthResult
        val result = if (pending != null) {
            pending.await()
        } else {
            auth.startActivityForSignInWithProvider(activity, provider).await()
        }
        val fUser = result.user ?: throw IllegalStateException("Firebase user missing after OAuth sign-in")
        return ensureUserDocument(
            uid = fUser.uid,
            email = fUser.email.orEmpty().lowercase(),
            displayName = fUser.displayName ?: fUser.email?.substringBefore("@") ?: "لاعب",
            photoUrl = fUser.photoUrl?.toString()
        )
    }

    private suspend fun ensureUserDocument(
        uid: String,
        email: String,
        displayName: String,
        photoUrl: String?
    ): UserProfile {
        val ref = db.collection("users").document(uid)
        val snap = ref.get().await()
        val now = nowIso()

        // Store private email ONLY in owner-only /users/{uid}/private/account (never readable by other players!)
        if (email.isNotBlank()) {
            runCatching {
                ref.collection("private").document("account")
                    .set(mapOf("email" to email, "updatedAt" to now), SetOptions.merge()).await()
            }
        }

        if (!snap.exists()) {
            val data = hashMapOf<String, Any?>(
                "uid" to uid,
                "displayName" to displayName,
                "username" to null,
                "photoUrl" to photoUrl,
                "bio" to "",
                "level" to 1,
                "xp" to 0,
                "wins" to 0,
                "losses" to 0,
                "totalMatches" to 0,
                "winStreak" to 0,
                "bestStreak" to 0,
                "rankScore" to 1000,
                "role" to "USER",
                "isBanned" to false,
                "banReason" to "",
                "allowEmbarrassing" to true,
                "language" to session.language,
                "theme" to if (session.isDarkTheme) "dark" else "light",
                "soundEnabled" to session.soundEnabled,
                "badges" to emptyList<String>(),
                "lastActiveAt" to now,
                "createdAt" to now,
                "updatedAt" to now
            )
            ref.set(data).await()
        } else {
            if (snap.getBoolean("isBanned") == true) {
                auth.signOut()
                throw IllegalStateException(snap.getString("banReason")?.ifBlank { "هذا الحساب محظور من الإدارة" } ?: "الحساب محظور")
            }
            val patch = mutableMapOf<String, Any>("lastActiveAt" to now)
            // Automatically scrub legacy public email field if present so no other player can read it
            if (snap.contains("email")) {
                patch["email"] = FieldValue.delete()
            }
            ref.update(patch).await()
        }
        return fetchMe()
    }

    suspend fun fetchMe(): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("Not signed in")
        val snap = db.collection("users").document(uid).get().await()
        if (!snap.exists()) throw IllegalStateException("Profile not found")
        if (snap.getBoolean("isBanned") == true) {
            auth.signOut()
            throw IllegalStateException("هذا الحساب محظور من الإدارة")
        }
        val privSnap = runCatching { db.collection("users").document(uid).collection("private").document("account").get().await() }.getOrNull()
        val twoFa = privSnap?.getBoolean("twoFactorEnabled") == true
        val profile = mapUserDoc(snap.id, snap.data ?: emptyMap()).copy(twoFactorEnabled = twoFa)
        session.saveUser(profile)
        return profile
    }

    /**
     * Non-blocking private IP, email, and app version telemetry stored strictly in owner+admin-only /users/{uid}/private/account.
     */
    suspend fun recordPrivateSessionTelemetry() {
        val uid = currentUid() ?: return
        val email = auth.currentUser?.email.orEmpty().lowercase()
        val ip = withContext(Dispatchers.IO) {
            runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(3, TimeUnit.SECONDS)
                    .readTimeout(3, TimeUnit.SECONDS)
                    .build()
                client.newCall(Request.Builder().url("https://api.ipify.org?format=text").build()).execute().use { r ->
                    if (r.isSuccessful) r.body?.string()?.trim().orEmpty() else ""
                }
            }.getOrDefault("")
        }
        val deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
        val payload = mutableMapOf<String, Any>(
            "updatedAt" to nowIso(),
            "appVersionCode" to com.tahaddi.aloqool.BuildConfig.VERSION_CODE,
            "appVersionName" to com.tahaddi.aloqool.BuildConfig.VERSION_NAME,
            "deviceModel" to deviceModel
        )
        if (email.isNotBlank()) payload["email"] = email
        if (ip.isNotBlank()) payload["lastIp"] = ip
        runCatching {
            db.collection("users").document(uid).collection("private").document("account")
                .set(payload, SetOptions.merge()).await()
        }
    }

    /**
     * Server-side Admin authorization check enforced directly by Firestore Security Rules (/audit_logs).
     * Cannot be bypassed by modifying client UI state.
     */
    suspend fun verifyAdminServerSide(): Boolean {
        if (!isCurrentUserAdmin()) return false
        return runCatching {
            db.collection("audit_logs").limit(1).get().await()
            true
        }.getOrDefault(false)
    }

    suspend fun linkOrUpdatePassword(newPassword: String) {
        val user = auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        val clean = newPassword.trim()
        if (clean.length < 8) throw IllegalArgumentException("كلمة المرور يجب أن تكون 8 أحرف على الأقل")
        val hasPasswordProvider = user.providerData.any { it.providerId == EmailAuthProvider.PROVIDER_ID }
        if (hasPasswordProvider) {
            user.updatePassword(clean).await()
        } else {
            val email = user.email ?: throw IllegalStateException("لا يوجد بريد إلكتروني مرتبط بالحساب")
            val cred = EmailAuthProvider.getCredential(email, clean)
            user.linkWithCredential(cred).await()
        }
    }

    suspend fun requestEmailChange(newEmail: String) {
        val user = auth.currentUser ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        val clean = newEmail.trim().lowercase()
        if (!clean.contains("@") || !clean.contains(".")) {
            throw IllegalArgumentException("أدخل بريداً إلكترونياً صحيحاً")
        }
        user.verifyBeforeUpdateEmail(clean).await()
    }

    suspend fun enableTwoFactor(secret: String, verificationCode: String): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        if (!Totp2FAHelper.verifyCode(secret, verificationCode)) {
            throw IllegalArgumentException("رمز التحقق المكوّن من 6 أرقام غير صحيح، تأكد من تطبيق المصادقة")
        }
        db.collection("users").document(uid).collection("private").document("account")
            .set(
                mapOf(
                    "twoFactorEnabled" to true,
                    "twoFactorSecret" to secret,
                    "updatedAt" to nowIso()
                ),
                SetOptions.merge()
            ).await()
        return fetchMe()
    }

    suspend fun disableTwoFactor(): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        db.collection("users").document(uid).collection("private").document("account")
            .set(
                mapOf(
                    "twoFactorEnabled" to false,
                    "twoFactorSecret" to "",
                    "updatedAt" to nowIso()
                ),
                SetOptions.merge()
            ).await()
        return fetchMe()
    }

    suspend fun getPublicPlayerProfile(userId: String): PlayerSummary? {
        val snap = db.collection("users").document(userId).get().await()
        if (!snap.exists() || snap.getBoolean("isBanned") == true) return null
        return mapPlayerSummary(snap.id, snap.data ?: emptyMap())
    }

    suspend fun updateProfile(
        displayName: String? = null,
        username: String? = null,
        bio: String? = null,
        birthDate: String? = null,
        allowEmbarrassing: Boolean? = null,
        language: String? = null,
        theme: String? = null,
        soundEnabled: Boolean? = null,
        photoDataUri: String? = null
    ): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("Not signed in")
        val userRef = db.collection("users").document(uid)
        val updates = mutableMapOf<String, Any>("updatedAt" to nowIso())

        if (!birthDate.isNullOrBlank()) {
            val parts = birthDate.trim().split("-")
            val year = parts.getOrNull(0)?.toIntOrNull()
            val month = parts.getOrNull(1)?.toIntOrNull()
            val day = parts.getOrNull(2)?.toIntOrNull()
            val curYear = Calendar.getInstance().get(Calendar.YEAR)
            if (year == null || month == null || day == null || year < 1920 || year > curYear - 13 || month !in 1..12 || day !in 1..31) {
                throw IllegalArgumentException("تاريخ الميلاد غير صحيح — يجب أن يكون العمر 13 سنة على الأقل")
            }
            updates["birthDate"] = "%04d-%02d-%02d".format(year, month, day)
            if (curYear - year < 18) {
                updates["allowEmbarrassing"] = false
            }
        }

        if (!username.isNullOrBlank()) {
            val clean = username.trim().lowercase()
            if (!Regex("^[a-z0-9_]{3,24}$").matches(clean)) {
                throw IllegalArgumentException("اسم المستخدم يجب أن يكون 3-24 حرفاً إنجليزياً أو أرقاماً")
            }
            val currentSnap = userRef.get().await()
            val oldUsername = currentSnap.getString("username")?.trim()?.lowercase()
            if (clean != oldUsername) {
                val unameRef = db.collection("usernames").document(clean)
                val existing = unameRef.get().await()
                if (existing.exists() && existing.getString("uid") != uid) {
                    throw IllegalStateException("اسم المستخدم محجوز بالفعل، اختر اسماً آخر")
                }
                if (!existing.exists()) {
                    unameRef.set(mapOf("uid" to uid, "createdAt" to nowIso())).await()
                }
                if (!oldUsername.isNullOrBlank()) {
                    runCatching { db.collection("usernames").document(oldUsername).delete().await() }
                }
            }
            updates["username"] = clean
        }

        displayName?.let { updates["displayName"] = it.trim() }
        bio?.let { updates["bio"] = it.trim() }
        allowEmbarrassing?.let { updates["allowEmbarrassing"] = it }
        language?.let { updates["language"] = it }
        theme?.let { updates["theme"] = it }
        soundEnabled?.let { updates["soundEnabled"] = it }
        photoDataUri?.let { updates["photoUrl"] = it }

        userRef.update(updates).await()
        return fetchMe()
    }

    // --- 3. Search & Friends ---
    suspend fun searchUsers(queryStr: String): List<PlayerSummary> {
        val uid = currentUid() ?: return emptyList()
        val q = queryStr.trim().lowercase()
        if (q.length < 2) return emptyList()
        val snap = db.collection("users").limit(35).get().await()
        return snap.documents
            .filter { it.id != uid && it.getBoolean("isBanned") != true }
            .filter { doc ->
                val dn = doc.getString("displayName").orEmpty().lowercase()
                val un = doc.getString("username").orEmpty().lowercase()
                dn.contains(q) || un.contains(q)
            }
            .take(25)
            .map { mapPlayerSummary(it.id, it.data ?: emptyMap()) }
    }

    suspend fun getFriends(): FriendsPayload = coroutineScope {
        val uid = currentUid() ?: return@coroutineScope FriendsPayload()
        val reqDeferred = async { db.collection("friendships").whereEqualTo("requesterId", uid).get().await() }
        val addrDeferred = async { db.collection("friendships").whereEqualTo("addresseeId", uid).get().await() }
        val allDocs = (reqDeferred.await().documents + addrDeferred.await().documents).distinctBy { it.id }

        val otherIds = allDocs.mapNotNull { doc ->
            val reqId = doc.getString("requesterId") ?: return@mapNotNull null
            val addrId = doc.getString("addresseeId") ?: return@mapNotNull null
            if (reqId == uid) addrId else reqId
        }.distinct()

        // Parallel fetch all friend user documents for instant zero-lag loading
        val userMap = otherIds.map { otherId ->
            async {
                otherId to runCatching { db.collection("users").document(otherId).get().await() }.getOrNull()
            }
        }.awaitAll().toMap()

        val friends = mutableListOf<PlayerSummary>()
        val incoming = mutableListOf<FriendRequestItem>()
        val outgoing = mutableListOf<FriendRequestItem>()

        for (doc in allDocs) {
            val status = doc.getString("status") ?: continue
            val reqId = doc.getString("requesterId") ?: continue
            val addrId = doc.getString("addresseeId") ?: continue
            val otherId = if (reqId == uid) addrId else reqId
            val userDoc = userMap[otherId] ?: continue
            if (!userDoc.exists() || userDoc.getBoolean("isBanned") == true) continue
            val ps = mapPlayerSummary(otherId, userDoc.data ?: emptyMap())

            when (status) {
                "ACCEPTED" -> if (friends.none { it.id == ps.id }) friends.add(ps)
                "PENDING" -> {
                    val item = FriendRequestItem(
                        friendshipId = doc.id,
                        userId = ps.id,
                        displayName = ps.displayName,
                        username = ps.username,
                        photoUrl = ps.photoUrl,
                        level = ps.level,
                        createdAt = doc.getString("createdAt").orEmpty()
                    )
                    if (addrId == uid) incoming.add(item) else outgoing.add(item)
                }
            }
        }
        FriendsPayload(friends, incoming, outgoing)
    }

    suspend fun sendFriendRequest(targetUserId: String, myName: String) {
        val uid = currentUid() ?: return
        if (uid == targetUserId) return
        val id = listOf(uid, targetUserId).sorted().joinToString("_")
        val ref = db.collection("friendships").document(id)
        val snap = runCatching { ref.get().await() }.getOrNull()
        if (snap != null && snap.exists()) {
            val st = snap.getString("status")
            if (st == "ACCEPTED") return
            // If previously declined or pending from other side, cleanly update or auto-accept
            if (st == "PENDING" && snap.getString("requesterId") == targetUserId) {
                ref.update("status", "ACCEPTED", "updatedAt", nowIso()).await()
                pushNotification(targetUserId, "FRIEND_ACCEPTED", "تم قبول الصداقة", "Friend Accepted", "أصبح $myName صديقك الآن!", "$myName is now your friend!")
                return
            }
            ref.update(
                mapOf(
                    "requesterId" to uid,
                    "addresseeId" to targetUserId,
                    "status" to "PENDING",
                    "updatedAt" to nowIso()
                )
            ).await()
        } else {
            ref.set(
                mapOf(
                    "requesterId" to uid,
                    "addresseeId" to targetUserId,
                    "status" to "PENDING",
                    "createdAt" to nowIso(),
                    "updatedAt" to nowIso()
                )
            ).await()
        }
        pushNotification(targetUserId, "FRIEND_REQUEST", "طلب صداقة جديد", "New Friend Request", "أرسل لك $myName طلب صداقة", "$myName sent you a friend request")
    }

    suspend fun respondFriendRequest(friendshipId: String, accept: Boolean, myName: String) {
        val ref = db.collection("friendships").document(friendshipId)
        val snap = ref.get().await()
        val reqId = snap.getString("requesterId")
        ref.update("status", if (accept) "ACCEPTED" else "REJECTED", "updatedAt", nowIso()).await()
        if (accept && !reqId.isNullOrBlank()) {
            pushNotification(reqId, "FRIEND_ACCEPTED", "تم قبول الصداقة", "Friend Accepted", "قبل $myName طلب صداقتك", "$myName accepted your friend request")
        }
    }

    // --- 4. Live 1v1 Challenges ---
    fun observeChallenges(onList: (List<ChallengeItem>) -> Unit): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("challenges")
            .whereEqualTo("receiverId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val items = snap.documents.map { mapChallenge(it.id, it.data ?: emptyMap(), uid) }
                    .sortedByDescending { it.createdAt }
                onList(items)
            }
    }

    fun observeChallengeById(challengeId: String, onUpdate: (ChallengeItem) -> Unit): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("challenges").document(challengeId).addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                onUpdate(mapChallenge(snap.id, snap.data ?: emptyMap(), uid))
            }
        }
    }

    suspend fun getAllMyChallenges(): List<ChallengeItem> = coroutineScope {
        val uid = currentUid() ?: return@coroutineScope emptyList()
        val incDef = async { db.collection("challenges").whereEqualTo("receiverId", uid).get().await() }
        val outDef = async { db.collection("challenges").whereEqualTo("senderId", uid).get().await() }
        (incDef.await().documents + outDef.await().documents)
            .distinctBy { it.id }
            .map { mapChallenge(it.id, it.data ?: emptyMap(), uid) }
            .sortedByDescending { it.createdAt }
    }

    suspend fun sendChallenge(
        me: UserProfile,
        receiverId: String,
        receiverName: String,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int
    ): ChallengeItem {
        val now = nowIso()
        val docRef = db.collection("challenges").document()
        val data = mapOf(
            "senderId" to me.id,
            "senderName" to me.displayName,
            "senderLevel" to me.level,
            "receiverId" to receiverId,
            "receiverName" to receiverName,
            "status" to "PENDING",
            "categoryId" to categoryId,
            "difficulty" to difficulty,
            "roundsPerPlayer" to roundsPerPlayer,
            "timeLimitSeconds" to timeLimitSeconds,
            "roomId" to null,
            "createdAt" to now,
            "updatedAt" to now
        )
        docRef.set(data).await()
        pushNotification(receiverId, "CHALLENGE_RECEIVED", "تحدّي جديد!", "New Challenge!", "يتحداك ${me.displayName} في مباراة مباشرة!", "${me.displayName} challenged you!")
        return mapChallenge(docRef.id, data, me.id)
    }

    suspend fun acceptChallenge(challengeId: String, me: UserProfile): RoomDto {
        val chRef = db.collection("challenges").document(challengeId)
        val snap = chRef.get().await()
        if (!snap.exists()) throw IllegalStateException("التحدي غير موجود")
        val existingRoomId = snap.getString("roomId")
        if (snap.getString("status") == "ACCEPTED" && !existingRoomId.isNullOrBlank()) {
            val existingRoom = getRoomById(existingRoomId)
            if (existingRoom != null) return existingRoom
        }

        val senderId = snap.getString("senderId") ?: throw IllegalStateException("بيانات التحدي غير مكتملة")
        val senderSnap = db.collection("users").document(senderId).get().await()
        val senderProfile = mapUserDoc(senderId, senderSnap.data ?: emptyMap())

        // Create private room atomically with BOTH sender and receiver inside playerIds & members!
        val code = generateRoomCode()
        val docRef = db.collection("rooms").document()
        val senderMember = RoomMember(
            userId = senderProfile.id,
            displayName = senderProfile.displayName,
            username = senderProfile.username,
            photoUrl = senderProfile.photoUrl,
            level = senderProfile.level,
            role = "HOST",
            isReady = true,
            isConnected = true
        )
        val receiverMember = RoomMember(
            userId = me.id,
            displayName = me.displayName,
            username = me.username,
            photoUrl = me.photoUrl,
            level = me.level,
            role = "PLAYER",
            isReady = true,
            isConnected = true
        )
        val catId = snap.getString("categoryId") ?: "general_culture"
        val data = hashMapOf<String, Any?>(
            "code" to code,
            "name" to "تحدّي خاص",
            "hostId" to senderProfile.id,
            "visibility" to "PRIVATE",
            "maxPlayers" to 2,
            "status" to "WAITING",
            "categoryId" to catId,
            "difficulty" to (snap.getString("difficulty") ?: "medium"),
            "roundsPerPlayer" to (snap.getLong("roundsPerPlayer") ?: 5L).toInt().coerceIn(1, 20),
            "timeLimitSeconds" to (snap.getLong("timeLimitSeconds") ?: 25L).toInt().coerceIn(10, 90),
            "allowEmbarrassing" to (catId == "embarrassing_debate"),
            "voiceEnabled" to true,
            "allowSpectators" to false,
            "playerIds" to listOf(senderProfile.id, me.id),
            "spectatorIds" to emptyList<String>(),
            "activeMatchId" to null,
            "members" to listOf(memberToMap(senderMember), memberToMap(receiverMember)),
            "createdAt" to nowIso(),
            "updatedAt" to nowIso()
        )
        docRef.set(data).await()
        val room = mapRoom(docRef.id, data)
        chRef.update("status", "ACCEPTED", "roomId", room.id, "updatedAt", nowIso()).await()
        pushNotification(senderId, "CHALLENGE_ACCEPTED", "تم قبول التحدي!", "Challenge Accepted!", "قبل ${me.displayName} التحدي — الغرفة جاهزة!", "${me.displayName} accepted your challenge!")
        return room
    }

    suspend fun rejectChallenge(challengeId: String) {
        db.collection("challenges").document(challengeId)
            .update("status", "REJECTED", "updatedAt", nowIso()).await()
    }

    // --- 5. Ludo King-Style Rooms + Live Text Chat + WebRTC Voice + Spectator Isolation ---
    private fun generateRoomCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
    }

    suspend fun getRoomById(roomId: String): RoomDto? {
        val snap = db.collection("rooms").document(roomId).get().await()
        if (!snap.exists()) return null
        return mapRoom(snap.id, snap.data ?: emptyMap())
    }

    suspend fun createRoom(
        host: UserProfile,
        name: String,
        visibility: String,
        maxPlayers: Int,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int,
        allowEmbarrassing: Boolean,
        voiceEnabled: Boolean,
        allowSpectators: Boolean = false
    ): RoomDto {
        val code = generateRoomCode()
        val docRef = db.collection("rooms").document()
        val memberMap = mapOf(
            "userId" to host.id,
            "displayName" to host.displayName,
            "username" to host.username,
            "photoUrl" to host.photoUrl,
            "level" to host.level,
            "role" to "HOST",
            "isReady" to true,
            "isConnected" to true,
            "inVoice" to false,
            "isMicMuted" to false,
            "isVerified" to host.isVerified,
            "isOwner" to host.isOwner
        )
        val data = hashMapOf<String, Any?>(
            "code" to code,
            "name" to name.ifBlank { "غرفة $code" },
            "hostId" to host.id,
            "visibility" to visibility,
            "maxPlayers" to maxPlayers.coerceIn(2, 6),
            "status" to "WAITING",
            "categoryId" to categoryId,
            "difficulty" to difficulty,
            "roundsPerPlayer" to roundsPerPlayer.coerceIn(1, 20),
            "timeLimitSeconds" to timeLimitSeconds.coerceIn(10, 90),
            "allowEmbarrassing" to allowEmbarrassing,
            "voiceEnabled" to voiceEnabled,
            "allowSpectators" to allowSpectators,
            "playerIds" to listOf(host.id),
            "spectatorIds" to emptyList<String>(),
            "activeMatchId" to null,
            "members" to listOf(memberMap),
            "createdAt" to nowIso(),
            "updatedAt" to nowIso()
        )
        docRef.set(data).await()
        return mapRoom(docRef.id, data)
    }

    suspend fun getPublicRooms(): List<RoomDto> {
        val snap = db.collection("rooms")
            .whereEqualTo("visibility", "PUBLIC")
            .limit(40)
            .get()
            .await()
        return snap.documents
            .map { mapRoom(it.id, it.data ?: emptyMap()) }
            .filter { it.status == "WAITING" || it.status == "PLAYING" }
    }

    suspend fun getSpectatableRooms(): List<RoomDto> {
        val snap = db.collection("rooms")
            .whereEqualTo("allowSpectators", true)
            .limit(40)
            .get()
            .await()
        return snap.documents
            .map { mapRoom(it.id, it.data ?: emptyMap()) }
            .filter { it.status == "WAITING" || it.status == "PLAYING" }
    }

    suspend fun joinRoomByCode(code: String, me: UserProfile, asSpectatorIfFull: Boolean = true): Pair<RoomDto, Boolean> {
        val snap = db.collection("rooms").whereEqualTo("code", code.trim().uppercase()).limit(1).get().await()
        val doc = snap.documents.firstOrNull() ?: throw IllegalStateException("الغرفة غير موجودة، تأكد من الكود")
        val room = mapRoom(doc.id, doc.data ?: emptyMap())
        if (room.members.any { it.userId == me.id }) return room to false
        if ((room.status == "PLAYING" || room.members.size >= room.maxPlayers) && asSpectatorIfFull) {
            if (room.allowSpectators) {
                return joinRoomAsSpectator(doc.id, me) to true
            }
            throw IllegalStateException("الغرفة ممتلئة أو بدأت المباراة والمشاهدة مغلقة")
        }
        return joinRoom(doc.id, me) to false
    }

    suspend fun joinRoom(roomId: String, me: UserProfile): RoomDto {
        val ref = db.collection("rooms").document(roomId)
        val snap = ref.get().await()
        if (!snap.exists()) throw IllegalStateException("الغرفة غير موجودة")
        val room = mapRoom(snap.id, snap.data ?: emptyMap())
        if (room.members.any { it.userId == me.id }) return room
        if (room.members.size >= room.maxPlayers) throw IllegalStateException("الغرفة ممتلئة")

        val updatedMembers = room.members + RoomMember(
            userId = me.id,
            displayName = me.displayName,
            username = me.username,
            photoUrl = me.photoUrl,
            level = me.level,
            role = "PLAYER",
            isReady = false,
            isConnected = true,
            isVerified = me.isVerified,
            isOwner = me.isOwner
        )
        val updatedPlayerIds = updatedMembers.map { it.userId }.distinct()
        ref.update(
            mapOf(
                "members" to updatedMembers.map(::memberToMap),
                "playerIds" to updatedPlayerIds,
                "spectatorIds" to room.spectatorIds.filterNot { it == me.id },
                "updatedAt" to nowIso()
            )
        ).await()
        return room.copy(members = updatedMembers, playerIds = updatedPlayerIds)
    }

    /**
     * Spectator join: Strictly view-only! Never added to playerIds or members.
     * Enforced both in UI and in Firestore Rules (spectators CANNOT hear voice or read/send chat).
     */
    suspend fun joinRoomAsSpectator(roomId: String, me: UserProfile): RoomDto {
        val ref = db.collection("rooms").document(roomId)
        val snap = ref.get().await()
        if (!snap.exists()) throw IllegalStateException("الغرفة غير موجودة")
        val room = mapRoom(snap.id, snap.data ?: emptyMap())
        if (!room.allowSpectators) throw IllegalStateException("المضيف لم يسمح بالمشاهدة في هذه الغرفة")
        if (room.members.any { it.userId == me.id }) return room
        val nextSpecs = (room.spectatorIds + me.id).distinct()
        ref.update("spectatorIds", nextSpecs, "updatedAt", nowIso()).await()
        return room.copy(spectatorIds = nextSpecs)
    }

    suspend fun setAllowSpectators(roomId: String, allow: Boolean) {
        val ref = db.collection("rooms").document(roomId)
        val updates = mutableMapOf<String, Any>("allowSpectators" to allow, "updatedAt" to nowIso())
        if (!allow) updates["spectatorIds"] = emptyList<String>()
        ref.update(updates).await()
    }

    suspend fun leaveRoom(roomId: String, userId: String) {
        val ref = db.collection("rooms").document(roomId)
        val snap = ref.get().await()
        if (!snap.exists()) return
        val room = mapRoom(snap.id, snap.data ?: emptyMap())
        // If user is a spectator, only remove from spectatorIds
        if (room.members.none { it.userId == userId }) {
            if (room.spectatorIds.contains(userId)) {
                ref.update("spectatorIds", room.spectatorIds.filterNot { it == userId }, "updatedAt", nowIso()).await()
            }
            return
        }
        val remaining = room.members.filterNot { it.userId == userId }
        if (remaining.isEmpty()) {
            ref.delete().await()
        } else {
            val nextHost = if (room.hostId == userId) remaining.first().userId else room.hostId
            val fixed = remaining.map { if (it.userId == nextHost) it.copy(role = "HOST", isReady = true) else it }
            ref.update(
                mapOf(
                    "hostId" to nextHost,
                    "members" to fixed.map(::memberToMap),
                    "playerIds" to fixed.map { it.userId },
                    "updatedAt" to nowIso()
                )
            ).await()
        }
    }

    suspend fun updateRoomMemberFlag(roomId: String, userId: String, transform: (RoomMember) -> RoomMember) {
        val ref = db.collection("rooms").document(roomId)
        val snap = ref.get().await()
        if (!snap.exists()) return
        val room = mapRoom(snap.id, snap.data ?: emptyMap())
        val updated = room.members.map { if (it.userId == userId) transform(it) else it }
        ref.update("members", updated.map(::memberToMap), "updatedAt", nowIso()).await()
    }

    suspend fun updateRoomSettings(
        roomId: String,
        categoryId: String,
        difficulty: String,
        roundsPerPlayer: Int,
        timeLimitSeconds: Int,
        allowEmbarrassing: Boolean,
        allowSpectators: Boolean? = null
    ): RoomDto {
        val ref = db.collection("rooms").document(roomId)
        val updates = mutableMapOf<String, Any>(
            "categoryId" to categoryId,
            "difficulty" to difficulty,
            "roundsPerPlayer" to roundsPerPlayer,
            "timeLimitSeconds" to timeLimitSeconds,
            "allowEmbarrassing" to allowEmbarrassing,
            "updatedAt" to nowIso()
        )
        if (allowSpectators != null) {
            updates["allowSpectators"] = allowSpectators
            if (!allowSpectators) updates["spectatorIds"] = emptyList<String>()
        }
        ref.update(updates).await()
        val snap = ref.get().await()
        return mapRoom(snap.id, snap.data ?: emptyMap())
    }

    suspend fun inviteFriendToRoom(room: RoomDto, friendId: String, myName: String) {
        pushNotification(
            friendId,
            "ROOM_INVITE",
            "دعوة لغرفة لعب",
            "Room Invite",
            "يدعوك $myName للانضمام إلى الغرفة (${room.code})",
            "$myName invited you to room (${room.code})"
        )
    }

    fun observeRoom(roomId: String, onUpdate: (RoomDto?) -> Unit): ListenerRegistration {
        return db.collection("rooms").document(roomId).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) onUpdate(null)
            else onUpdate(mapRoom(snap.id, snap.data ?: emptyMap()))
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun observeRoomMessages(roomId: String, onMessages: (List<RoomChatMessage>) -> Unit): ListenerRegistration {
        return db.collection("rooms").document(roomId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(80)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.map { d ->
                    RoomChatMessage(
                        id = d.id,
                        roomId = roomId,
                        userId = d.getString("userId").orEmpty(),
                        displayName = d.getString("displayName").orEmpty(),
                        photoUrl = d.getString("photoUrl"),
                        level = (d.getLong("level") ?: 1L).toInt(),
                        message = d.getString("message").orEmpty(),
                        replyToId = d.getString("replyToId"),
                        replyToName = d.getString("replyToName"),
                        replyToText = d.getString("replyToText"),
                        stickerId = d.getString("stickerId"),
                        likedBy = (d.get("likedBy") as? List<String>).orEmpty(),
                        heartedBy = (d.get("heartedBy") as? List<String>).orEmpty(),
                        isVerified = d.getBoolean("isVerified") == true,
                        isOwner = d.getBoolean("isOwner") == true,
                        createdAt = d.getString("createdAt").orEmpty()
                    )
                }
                onMessages(list)
            }
    }

    suspend fun sendRoomMessage(
        roomId: String,
        me: UserProfile,
        text: String,
        replyTo: RoomChatMessage? = null,
        stickerId: String? = null
    ) {
        val clean = text.trim().take(500)
        if (clean.isEmpty() && stickerId.isNullOrBlank()) return
        val displayMsg = clean.ifBlank {
            com.tahaddi.aloqool.data.local.StickersCatalog.allStickers.find { it.id == stickerId }?.caption ?: "ملصق"
        }
        val payload = hashMapOf<String, Any?>(
            "userId" to me.id,
            "displayName" to me.displayName,
            "photoUrl" to me.photoUrl,
            "level" to me.level,
            "message" to displayMsg,
            "replyToId" to replyTo?.id,
            "replyToName" to replyTo?.displayName,
            "replyToText" to replyTo?.message?.take(80),
            "stickerId" to stickerId,
            "likedBy" to emptyList<String>(),
            "heartedBy" to emptyList<String>(),
            "isVerified" to me.isVerified,
            "isOwner" to me.isOwner,
            "createdAt" to nowIso()
        )
        db.collection("rooms").document(roomId).collection("messages").add(payload).await()
    }

    suspend fun toggleRoomMessageReaction(roomId: String, messageId: String, field: String, add: Boolean) {
        val uid = currentUid() ?: return
        if (field != "likedBy" && field != "heartedBy") return
        val op = if (add) com.google.firebase.firestore.FieldValue.arrayUnion(uid)
        else com.google.firebase.firestore.FieldValue.arrayRemove(uid)
        db.collection("rooms").document(roomId).collection("messages").document(messageId)
            .update(field, op)
            .await()
    }

    suspend fun deleteRoomMessage(roomId: String, messageId: String) {
        db.collection("rooms").document(roomId).collection("messages").document(messageId)
            .delete()
            .await()
    }

    // --- WebRTC Voice Signaling over Cloud Firestore ---
    fun sendVoiceSignal(roomId: String, targetUserId: String, type: String, payloadJson: JSONObject) {
        val uid = currentUid() ?: return
        db.collection("rooms").document(roomId).collection("signals").add(
            mapOf(
                "fromUserId" to uid,
                "targetUserId" to targetUserId,
                "type" to type,
                "payload" to payloadJson.toString(),
                "createdAt" to nowIso(),
                "createdAtMs" to System.currentTimeMillis()
            )
        )
    }

    suspend fun clearMyStaleVoiceSignals(roomId: String) {
        val uid = currentUid() ?: return
        runCatching {
            val snap = db.collection("rooms").document(roomId).collection("signals")
                .whereEqualTo("targetUserId", uid)
                .get()
                .await()
            val cutoff = System.currentTimeMillis() - 25_000L
            for (doc in snap.documents) {
                val ts = (doc.get("createdAtMs") as? Number)?.toLong() ?: 0L
                if (ts == 0L || ts < cutoff) {
                    doc.reference.delete()
                }
            }
        }
    }

    fun observeVoiceSignals(
        roomId: String,
        onSignal: (fromUserId: String, type: String, payload: JSONObject) -> Unit
    ): ListenerRegistration? {
        val uid = currentUid() ?: return null
        val handledIds = mutableSetOf<String>()
        return db.collection("rooms").document(roomId).collection("signals")
            .whereEqualTo("targetUserId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val now = System.currentTimeMillis()
                for (doc in snap.documents) {
                    if (!handledIds.add(doc.id)) continue
                    val createdMs = (doc.get("createdAtMs") as? Number)?.toLong() ?: 0L
                    if (createdMs > 0L && now - createdMs > 25_000L) {
                        // Discard stale signal from an earlier call/session
                        doc.reference.delete()
                        continue
                    }
                    val from = doc.getString("fromUserId") ?: continue
                    val type = doc.getString("type") ?: continue
                    val raw = doc.getString("payload") ?: continue
                    runCatching { JSONObject(raw) }.onSuccess { onSignal(from, type, it) }
                    doc.reference.delete()
                }
            }
    }

    // --- 6. Live Alternating-Turn Multiplayer Matches (with Mandatory Tie-Breaker!) ---
    suspend fun startLiveMatch(room: RoomDto): String {
        val matchRef = db.collection("matches").document()
        val categoryId = room.categoryId ?: "general_culture"
        val players = room.members.mapIndexed { idx, m ->
            MatchPlayerDto(
                userId = m.userId,
                displayName = m.displayName,
                username = m.username,
                photoUrl = m.photoUrl,
                level = m.level,
                turnOrder = idx,
                score = 0,
                correctAnswers = 0,
                totalAnswers = 0,
                connected = true
            )
        }
        val roomSnap = db.collection("rooms").document(room.id).get().await()
        @Suppress("UNCHECKED_CAST")
        val customLessonRaw = (roomSnap.get("customLessonQuestions") as? List<Map<String, Any?>>).orEmpty()
        val usedIds = mutableSetOf<String>()
        val firstQ = if (customLessonRaw.isNotEmpty()) {
            val picked = mapToLocalQuestion(customLessonRaw.first())
            usedIds.add(picked.id)
            picked
        } else {
            pickLiveQuestion(categoryId, room.difficulty, false, usedIds)
        }

        val data = hashMapOf<String, Any?>(
            "roomId" to room.id,
            "categoryId" to categoryId,
            "difficulty" to room.difficulty,
            "roundsPerPlayer" to room.roundsPerPlayer,
            "timeLimitSeconds" to room.timeLimitSeconds,
            "status" to "ACTIVE",
            "roundNumber" to 1,
            "turnNumber" to 1,
            "tieBreakerRounds" to 0,
            "playerIds" to players.map { it.userId },
            "players" to players.map(::matchPlayerToMap),
            "usedQuestionIds" to usedIds.toList(),
            "customLessonQuestions" to customLessonRaw,
            "currentTurnPlayerId" to players.first().userId,
            "currentQuestion" to localQuestionToMap(firstQ),
            "turnPhase" to "ANSWERING",
            "openAnswerText" to null,
            "lastResult" to null,
            "winnerId" to null,
            "startedAt" to nowIso(),
            "updatedAt" to nowIso()
        )
        matchRef.set(data).await()
        db.collection("rooms").document(room.id)
            .update("status", "PLAYING", "activeMatchId", matchRef.id, "updatedAt", nowIso()).await()
        return matchRef.id
    }

    private suspend fun pickLiveQuestion(
        categoryId: String,
        difficulty: String,
        isTieBreaker: Boolean,
        usedIds: MutableSet<String>
    ): LocalQuestion {
        val lockedCat = com.tahaddi.aloqool.data.local.QuestionEngineLogic.resolveCategoryAlias(categoryId)
        val remoteQs = runCatching {
            val snap = db.collection("questions")
                .whereEqualTo("categoryId", lockedCat)
                .whereEqualTo("isActive", true)
                .limit(30)
                .get()
                .await()
            snap.documents.map { d ->
                @Suppress("UNCHECKED_CAST")
                LocalQuestion(
                    id = "fs_${d.id}",
                    categoryId = com.tahaddi.aloqool.data.local.QuestionEngineLogic.resolveCategoryAlias(d.getString("categoryId") ?: lockedCat),
                    subCategory = d.getString("subCategory").orEmpty(),
                    difficulty = d.getString("difficulty") ?: difficulty,
                    questionType = d.getString("questionType") ?: "objective",
                    textAr = d.getString("textAr").orEmpty(),
                    textEn = d.getString("textEn").orEmpty().ifBlank { d.getString("textAr").orEmpty() },
                    optionsAr = d.get("optionsAr") as? List<String>,
                    optionsEn = d.get("optionsEn") as? List<String>,
                    correctIndex = d.getLong("correctIndex")?.toInt(),
                    explanationAr = d.getString("explanationAr").orEmpty(),
                    explanationEn = d.getString("explanationEn").orEmpty()
                )
            }.filter { q ->
                val fp = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeFingerprint(q.textAr)
                q.categoryId == lockedCat &&
                    !usedIds.contains(q.id) &&
                    !session.getSeenLocalQuestionIds().contains(q.id) &&
                    (fp.isEmpty() || !session.getSeenQuestionFingerprints().contains(fp)) &&
                    q.textAr.isNotBlank() &&
                    (!isTieBreaker || q.questionType == "objective")
            }
        }.getOrDefault(emptyList())

        if (remoteQs.isNotEmpty() && Random.nextInt(100) < 35) {
            val picked = com.tahaddi.aloqool.data.local.QuestionEngineLogic.shuffleOptions(remoteQs.random())
            usedIds.add(picked.id)
            questionEngine.markExternallySeen(picked.id, picked.textAr, lockedCat, picked.difficulty)
            return picked
        }
        return questionEngine.nextUniqueQuestion(lockedCat, difficulty, isTieBreaker, usedIds)
    }

    fun observeMatch(
        matchId: String,
        onUpdate: (MatchSnapshotDto?, TurnResultDto?, MatchEndedDto?) -> Unit
    ): ListenerRegistration {
        return db.collection("matches").document(matchId).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) {
                onUpdate(null, null, null)
                return@addSnapshotListener
            }
            val data = snap.data ?: return@addSnapshotListener
            val status = data["status"] as? String ?: "ACTIVE"
            val players = parseMatchPlayers(data["players"])
            val lastRes = parseTurnResult(matchId, data["lastResult"])

            if (status == "COMPLETED") {
                val winnerId = data["winnerId"] as? String ?: ""
                val tbRounds = (data["tieBreakerRounds"] as? Long)?.toInt() ?: 0
                val winnerXp = (data["winnerXpEarned"] as? Long)?.toInt() ?: 120
                val winnerNewLevel = (data["winnerNewLevel"] as? Long)?.toInt() ?: 1
                val winnerOldLevel = (data["winnerOldLevel"] as? Long)?.toInt() ?: 1
                val standings = players.sortedWith(compareByDescending<MatchPlayerDto> { it.userId == winnerId }.thenByDescending { it.score }).map { p ->
                    MatchStandingDto(
                        userId = p.userId,
                        displayName = p.displayName,
                        username = p.username,
                        photoUrl = p.photoUrl,
                        score = p.score,
                        correctAnswers = p.correctAnswers,
                        totalAnswers = p.totalAnswers,
                        isWinner = p.userId == winnerId,
                        xpEarned = if (p.userId == winnerId) winnerXp else 0
                    )
                }
                val ended = MatchEndedDto(
                    matchId = matchId,
                    roomId = data["roomId"] as? String ?: "",
                    winnerId = winnerId,
                    tieBreakerRounds = tbRounds,
                    standings = standings,
                    winnerAward = AwardSummaryDto(
                        userId = winnerId,
                        xpEarned = winnerXp,
                        oldLevel = winnerOldLevel,
                        newLevel = winnerNewLevel,
                        leveledUp = winnerNewLevel > winnerOldLevel
                    )
                )
                onUpdate(null, lastRes, ended)
                return@addSnapshotListener
            }

            val q = parseLocalQuestion(data["currentQuestion"])
            if (q.id.isNotBlank()) {
                questionEngine.markExternallySeen(q.id, q.textAr, q.categoryId, q.difficulty, null)
            }
            val turnNum = (data["turnNumber"] as? Long)?.toInt() ?: 1
            val roundNum = (data["roundNumber"] as? Long)?.toInt() ?: 1
            val tbRounds = (data["tieBreakerRounds"] as? Long)?.toInt() ?: 0
            val timeLimit = (data["timeLimitSeconds"] as? Long)?.toInt() ?: 25

            val snapshot = MatchSnapshotDto(
                matchId = matchId,
                roomId = data["roomId"] as? String ?: "",
                categoryId = data["categoryId"] as? String ?: "general_culture",
                difficulty = data["difficulty"] as? String ?: "medium",
                roundsPerPlayer = (data["roundsPerPlayer"] as? Long)?.toInt() ?: 5,
                timeLimitSeconds = timeLimit,
                status = status,
                roundNumber = roundNum,
                tieBreakerRounds = tbRounds,
                players = players,
                currentTurn = MatchTurnDto(
                    turnNumber = turnNum,
                    roundNumber = roundNum,
                    isTieBreaker = status == "TIE_BREAKER",
                    playerId = data["currentTurnPlayerId"] as? String ?: "",
                    phase = data["turnPhase"] as? String ?: "ANSWERING",
                    remainingMs = timeLimit * 1000L,
                    question = QuestionDto(
                        id = q.id,
                        categoryId = q.categoryId,
                        difficulty = q.difficulty,
                        questionType = q.questionType,
                        textAr = q.textAr,
                        textEn = q.textEn,
                        optionsAr = q.optionsAr,
                        optionsEn = q.optionsEn,
                        evaluationCriteria = listOf(
                            EvaluationCriterion("clarity", "وضوح الفكرة", "Clarity", 5),
                            EvaluationCriterion("depth", "العمق والصدق", "Depth", 5),
                            EvaluationCriterion("persuasion", "الإقناع", "Persuasion", 5)
                        )
                    ),
                    openAnswerText = data["openAnswerText"] as? String
                )
            )
            onUpdate(snapshot, lastRes, null)
        }
    }

    suspend fun submitLiveObjectiveAnswer(matchId: String, selectedIndex: Int, remainingSec: Int) {
        val uid = currentUid() ?: return
        val ref = db.collection("matches").document(matchId)
        val snap = ref.get().await()
        val data = snap.data ?: return
        if (data["currentTurnPlayerId"] != uid) return
        val q = parseLocalQuestion(data["currentQuestion"])
        val isCorrect = selectedIndex >= 0 && selectedIndex == q.correctIndex
        val timeLimit = (data["timeLimitSeconds"] as? Long)?.toInt() ?: 25
        val isTb = (data["status"] as? String) == "TIE_BREAKER"
        val delta = com.tahaddi.aloqool.data.local.ScoringEngine.computeTurnDelta(
            difficulty = q.difficulty,
            isCorrect = isCorrect,
            remainingSec = remainingSec,
            timeLimitSec = timeLimit,
            isTieBreaker = isTb
        )
        runCatching { recordCloudQuestionHistory(q, isCorrect) }
        advanceMatchAfterAnswer(ref, data, uid, q, isCorrect, delta, selectedIndex < 0)
    }

    suspend fun submitLiveOpenAnswer(matchId: String, text: String) {
        val uid = currentUid() ?: return
        db.collection("matches").document(matchId).update(
            mapOf("turnPhase" to "VOTING", "openAnswerText" to text.trim(), "updatedAt" to nowIso())
        ).await()
    }

    suspend fun submitLiveOpenVote(matchId: String, scores: Map<String, Int>) {
        val ref = db.collection("matches").document(matchId)
        val snap = ref.get().await()
        val data = snap.data ?: return
        val turnPlayerId = data["currentTurnPlayerId"] as? String ?: return
        val q = parseLocalQuestion(data["currentQuestion"])
        val ratio = (scores.values.sum().toDouble() / 15.0).coerceIn(0.0, 1.0)
        val base = com.tahaddi.aloqool.data.local.ScoringEngine.basePoints(q.difficulty)
        val pts = (base * ratio).roundToInt()
        advanceMatchAfterAnswer(ref, data, turnPlayerId, q, ratio >= 0.5, pts, false)
    }

    private suspend fun advanceMatchAfterAnswer(
        ref: com.google.firebase.firestore.DocumentReference,
        data: Map<String, Any>,
        answeringPlayerId: String,
        question: LocalQuestion,
        isCorrect: Boolean,
        pointsAwarded: Int,
        timedOut: Boolean
    ) {
        val players = parseMatchPlayers(data["players"]).map { p ->
            if (p.userId == answeringPlayerId) {
                p.copy(
                    score = com.tahaddi.aloqool.data.local.ScoringEngine.applyScoreDelta(p.score, pointsAwarded),
                    correctAnswers = p.correctAnswers + if (isCorrect) 1 else 0,
                    totalAnswers = p.totalAnswers + 1
                )
            } else p
        }
        val turnNum = (data["turnNumber"] as? Long)?.toInt() ?: 1
        val roundsPerPlayer = (data["roundsPerPlayer"] as? Long)?.toInt() ?: 5
        val status = data["status"] as? String ?: "ACTIVE"
        val tbRounds = (data["tieBreakerRounds"] as? Long)?.toInt() ?: 0
        val categoryId = data["categoryId"] as? String ?: "general_culture"
        val difficulty = data["difficulty"] as? String ?: "medium"
        val roomId = data["roomId"] as? String ?: ""

        val lastResultMap = mapOf(
            "turnNumber" to turnNum,
            "playerId" to answeringPlayerId,
            "isCorrect" to isCorrect,
            "timedOut" to timedOut,
            "pointsAwarded" to pointsAwarded,
            "explanationAr" to question.explanationAr,
            "explanationEn" to question.explanationEn
        )

        val totalRegularTurns = roundsPerPlayer * players.size
        val nextTurnNum = turnNum + 1
        val completedFullRound = (turnNum % players.size == 0)

        val shouldCheckWinner = (status == "ACTIVE" && turnNum >= totalRegularTurns) ||
            (status == "TIE_BREAKER" && completedFullRound)

        if (shouldCheckWinner) {
            val sorted = players.sortedByDescending { it.score }
            val topScore = sorted.first().score
            val tiedTop = sorted.filter { it.score == topScore }
            if (tiedTop.size == 1) {
                // STRICT SINGLE WINNER — UPDATE XP (Levels 1-100) & STATS!
                val winner = tiedTop.first()
                val (xpEarned, oldLv, newLv) = applyWinnerOutcomeToFirestore(winner.userId, difficulty, winner.correctAnswers, tbRounds > 0)
                for (loser in players.filter { it.userId != winner.userId }) {
                    applyLoserOutcomeToFirestore(loser.userId)
                }
                ref.update(
                    mapOf(
                        "status" to "COMPLETED",
                        "winnerId" to winner.userId,
                        "winnerXpEarned" to xpEarned,
                        "winnerOldLevel" to oldLv,
                        "winnerNewLevel" to newLv,
                        "statsSyncedBy" to listOfNotNull(currentUid()),
                        "players" to players.map(::matchPlayerToMap),
                        "lastResult" to lastResultMap,
                        "endedAt" to nowIso(),
                        "updatedAt" to nowIso()
                    )
                ).await()
                if (roomId.isNotBlank()) {
                    db.collection("rooms").document(roomId)
                        .update("status", "WAITING", "activeMatchId", null, "updatedAt", nowIso()).await()
                }
                return
            }
        }

        // Continue next turn (or launch MANDATORY TIE-BREAKER!)
        val enteringTieBreaker = status == "TIE_BREAKER" || (turnNum >= totalRegularTurns)
        val nextTbRounds = if (enteringTieBreaker && completedFullRound) tbRounds + 1 else if (enteringTieBreaker && tbRounds == 0) 1 else tbRounds
        val nextPlayerIdx = (nextTurnNum - 1) % players.size
        val nextPlayerId = players[nextPlayerIdx].userId
        val nextRoundNum = if (enteringTieBreaker) roundsPerPlayer else ((nextTurnNum - 1) / players.size) + 1

        @Suppress("UNCHECKED_CAST")
        val usedIds = ((data["usedQuestionIds"] as? List<String>) ?: emptyList()).toMutableSet()
        @Suppress("UNCHECKED_CAST")
        val customLessonRaw = (data["customLessonQuestions"] as? List<Map<String, Any?>>).orEmpty()
        val nextQ = if (customLessonRaw.isNotEmpty()) {
            val mapped = customLessonRaw.map { mapToLocalQuestion(it) }
            val fresh = mapped.firstOrNull { it.id !in usedIds } ?: mapped[nextTurnNum % mapped.size]
            usedIds.add(fresh.id)
            fresh
        } else {
            pickLiveQuestion(categoryId, difficulty, enteringTieBreaker, usedIds)
        }

        ref.update(
            mapOf(
                "status" to if (enteringTieBreaker) "TIE_BREAKER" else "ACTIVE",
                "turnNumber" to nextTurnNum,
                "roundNumber" to nextRoundNum,
                "tieBreakerRounds" to nextTbRounds,
                "players" to players.map(::matchPlayerToMap),
                "usedQuestionIds" to usedIds.toList(),
                "currentTurnPlayerId" to nextPlayerId,
                "currentQuestion" to localQuestionToMap(nextQ),
                "turnPhase" to "ANSWERING",
                "openAnswerText" to null,
                "lastResult" to lastResultMap,
                "updatedAt" to nowIso()
            )
        ).await()
    }

    private suspend fun applyWinnerOutcomeToFirestore(
        winnerId: String,
        difficulty: String,
        correctAnswers: Int,
        wonTieBreaker: Boolean
    ): Triple<Int, Int, Int> {
        val ref = db.collection("users").document(winnerId)
        val snap = ref.get().await()
        val oldXp = snap.getLong("xp") ?: 0L
        val oldLevel = (snap.getLong("level") ?: 1L).toInt()
        val oldWins = (snap.getLong("wins") ?: 0L).toInt()
        val oldTotal = (snap.getLong("totalMatches") ?: 0L).toInt()
        val newStreak = (snap.getLong("winStreak") ?: 0L).toInt() + 1
        val bestStreak = maxOf((snap.getLong("bestStreak") ?: 0L).toInt(), newStreak)
        val oldRank = (snap.getLong("rankScore") ?: 1000L).toInt()

        val xpEarned = com.tahaddi.aloqool.data.local.LevelProgressionEngine.computeMatchXp(
            difficulty = difficulty,
            correctAnswers = correctAnswers,
            myLevel = oldLevel,
            wonTieBreaker = wonTieBreaker
        )
        val newXp = oldXp + xpEarned
        val prog = com.tahaddi.aloqool.data.local.LevelProgressionEngine.computeProgress(newXp)
        val newLevel = prog.level
        val rankDelta = com.tahaddi.aloqool.data.local.ScoringEngine.winnerRankDelta(difficulty)
        val oldWeekly = (snap.getLong("weeklyScore") ?: 0L).toInt()
        val oldMonthly = (snap.getLong("monthlyScore") ?: 0L).toInt()

        @Suppress("UNCHECKED_CAST")
        val badges = ((snap.get("badges") as? List<String>) ?: emptyList()).toMutableSet()
        if (oldWins + 1 >= 1) badges.add("FIRST_WIN")
        if (newStreak >= 3) badges.add("STREAK_3")
        if (wonTieBreaker) badges.add("CLUTCH_TIEBREAKER")
        if (difficulty == "very_hard" || difficulty == "genius") badges.add("GENIUS_SLAYER")
        badges.addAll(com.tahaddi.aloqool.data.local.LevelProgressionEngine.unlockedLevelBadgeCodes(newLevel))

        // Only owner can update own doc in strict Firestore rules; loser updates their own when match ends
        if (currentUid() == winnerId) {
            ref.update(
                mapOf(
                    "xp" to newXp,
                    "level" to newLevel,
                    "wins" to oldWins + 1,
                    "totalMatches" to oldTotal + 1,
                    "winStreak" to newStreak,
                    "bestStreak" to bestStreak,
                    "rankScore" to oldRank + rankDelta,
                    "weeklyScore" to oldWeekly + rankDelta,
                    "monthlyScore" to oldMonthly + rankDelta,
                    "badges" to badges.toList(),
                    "updatedAt" to nowIso()
                )
            ).await()
        }
        return Triple(xpEarned.toInt(), oldLevel, newLevel)
    }

    /**
     * Records a completed Domino / Ludo / Billiards match outcome with unlimited XP progression & per-game rankings!
     */
    suspend fun recordMiniGameOutcome(
        gameType: String, // DOMINO | LUDO | BILLIARDS
        won: Boolean,
        opponentLevel: Int = 1
    ): Triple<Long, Int, Int> {
        val uid = currentUid() ?: return Triple(0L, 1, 1)
        val ref = db.collection("users").document(uid)
        val snap = ref.get().await()
        val oldXp = snap.getLong("xp") ?: 0L
        val oldLevel = (snap.getLong("level") ?: 1L).toInt()
        val oldWins = (snap.getLong("wins") ?: 0L).toInt()
        val oldLosses = (snap.getLong("losses") ?: 0L).toInt()
        val oldTotal = (snap.getLong("totalMatches") ?: 0L).toInt()
        val oldRank = (snap.getLong("rankScore") ?: 1000L).toInt()
        val oldWeekly = (snap.getLong("weeklyScore") ?: 0L).toInt()
        val oldMonthly = (snap.getLong("monthlyScore") ?: 0L).toInt()
        val newStreak = if (won) (snap.getLong("winStreak") ?: 0L).toInt() + 1 else 0
        val bestStreak = maxOf((snap.getLong("bestStreak") ?: 0L).toInt(), newStreak)
        val xpEarned = if (won) {
            com.tahaddi.aloqool.data.local.LevelProgressionEngine.computeMatchXp(
                difficulty = "hard",
                correctAnswers = 5,
                matchType = gameType,
                opponentLevel = opponentLevel,
                myLevel = oldLevel
            )
        } else 25L
        val newXp = oldXp + xpEarned
        val prog = com.tahaddi.aloqool.data.local.LevelProgressionEngine.computeProgress(newXp)
        val rankDelta = if (won) 28 else 0
        @Suppress("UNCHECKED_CAST")
        val badges = ((snap.get("badges") as? List<String>) ?: emptyList()).toMutableSet()
        if (won) badges.add("WIN_${gameType.uppercase()}")
        badges.addAll(com.tahaddi.aloqool.data.local.LevelProgressionEngine.unlockedLevelBadgeCodes(prog.level))

        val key = gameType.lowercase()
        @Suppress("UNCHECKED_CAST")
        val catScores = ((snap.get("categoryScores") as? Map<String, Any?>) ?: emptyMap()).toMutableMap()
        val prevGameScore = (catScores[key] as? Number)?.toInt() ?: 1000
        catScores[key] = prevGameScore + rankDelta

        ref.update(
            mapOf(
                "xp" to newXp,
                "level" to prog.level,
                "wins" to if (won) oldWins + 1 else oldWins,
                "losses" to if (won) oldLosses else oldLosses + 1,
                "totalMatches" to oldTotal + 1,
                "winStreak" to newStreak,
                "bestStreak" to bestStreak,
                "rankScore" to oldRank + rankDelta,
                "weeklyScore" to oldWeekly + rankDelta,
                "monthlyScore" to oldMonthly + rankDelta,
                "categoryScores" to catScores,
                "badges" to badges.toList(),
                "updatedAt" to nowIso()
            )
        ).await()
        return Triple(xpEarned, oldLevel, prog.level)
    }

    private suspend fun applyLoserOutcomeToFirestore(loserId: String) {
        if (currentUid() != loserId) return
        val ref = db.collection("users").document(loserId)
        val snap = ref.get().await()
        val oldLosses = (snap.getLong("losses") ?: 0L).toInt()
        val oldTotal = (snap.getLong("totalMatches") ?: 0L).toInt()
        val oldRank = (snap.getLong("rankScore") ?: 1000L).toInt()
        ref.update(
            mapOf(
                "losses" to oldLosses + 1,
                "totalMatches" to oldTotal + 1,
                "winStreak" to 0,
                "rankScore" to (oldRank - 12).coerceAtLeast(100),
                "updatedAt" to nowIso()
            )
        ).await()
    }

    private val appliedMatchIds = mutableSetOf<String>()

    /**
     * Ensures BOTH winner and loser reliably update their own profile stats once per completed match
     * (obeying strict Firestore owner-only update rules, and skipping spectators).
     */
    suspend fun syncMyCompletedMatchStats(matchId: String, ended: MatchEndedDto) {
        val uid = currentUid() ?: return
        if (!appliedMatchIds.add(matchId)) return
        val myStanding = ended.standings.find { it.userId == uid } ?: return // Spectators are not in standings
        val matchSnap = runCatching { db.collection("matches").document(matchId).get().await() }.getOrNull() ?: return
        @Suppress("UNCHECKED_CAST")
        val synced = ((matchSnap.get("statsSyncedBy") as? List<String>) ?: emptyList())
        if (synced.contains(uid)) return

        val difficulty = matchSnap.getString("difficulty") ?: "medium"
        if (ended.winnerId == uid) {
            applyWinnerOutcomeToFirestore(uid, difficulty, myStanding.correctAnswers, ended.tieBreakerRounds > 0)
        } else {
            applyLoserOutcomeToFirestore(uid)
        }
        runCatching {
            db.collection("matches").document(matchId)
                .update("statsSyncedBy", (synced + uid).distinct()).await()
        }
    }

    // --- 6A. WhatsApp-Grade 1-on-1 Private Friend Chat (3-State Receipts, Typing, Pin, Reactions, Files, Voice Notes) ---
    fun directChatPairId(uid1: String, uid2: String): String =
        if (uid1 < uid2) "${uid1}_${uid2}" else "${uid2}_${uid1}"

    @Suppress("UNCHECKED_CAST")
    fun observeDirectMessages(
        peerId: String,
        sendReadReceipts: Boolean = true,
        onMessages: (List<DirectChatMessage>) -> Unit
    ): ListenerRegistration? {
        val myUid = currentUid() ?: return null
        val pairId = directChatPairId(myUid, peerId)
        return db.collection("direct_chats").document(pairId).collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(100)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val nowMs = System.currentTimeMillis()
                val list = snap.documents.map { d ->
                    val sender = d.getString("senderId").orEmpty()
                    val isRead = d.getBoolean("isRead") == true
                    val rawStatus = d.getString("deliveryStatus") ?: if (isRead) "READ" else "SENT"
                    val deliveredAt = (d.get("deliveredAtMs") as? Number)?.toLong() ?: 0L
                    val readAt = (d.get("readAtMs") as? Number)?.toLong() ?: 0L

                    // Real 3-state WhatsApp receipt progression (SENT -> DELIVERED -> READ)
                    if (sender != myUid) {
                        if (sendReadReceipts && (!isRead || rawStatus != "READ")) {
                            runCatching {
                                d.reference.update(
                                    mapOf(
                                        "isRead" to true,
                                        "deliveryStatus" to "READ",
                                        "deliveredAtMs" to if (deliveredAt > 0L) deliveredAt else nowMs,
                                        "readAtMs" to nowMs
                                    )
                                )
                            }
                        } else if (!sendReadReceipts && rawStatus == "SENT") {
                            runCatching {
                                d.reference.update(
                                    mapOf(
                                        "deliveryStatus" to "DELIVERED",
                                        "deliveredAtMs" to nowMs
                                    )
                                )
                            }
                        }
                    }

                    DirectChatMessage(
                        id = d.id,
                        pairId = pairId,
                        senderId = sender,
                        senderName = d.getString("senderName").orEmpty(),
                        type = d.getString("type") ?: "TEXT",
                        text = d.getString("text").orEmpty(),
                        mediaData = d.getString("mediaData"),
                        fileName = d.getString("fileName"),
                        audioDurationSec = (d.get("audioDurationSec") as? Number)?.toInt() ?: 0,
                        replyToPreview = d.getString("replyToPreview"),
                        isRead = isRead || rawStatus == "READ",
                        deliveryStatus = rawStatus,
                        deliveredAtMs = deliveredAt,
                        readAtMs = readAt,
                        likedBy = (d.get("likedBy") as? List<String>) ?: emptyList(),
                        heartedBy = (d.get("heartedBy") as? List<String>) ?: emptyList(),
                        isPinned = d.getBoolean("isPinned") == true,
                        createdAt = d.getString("createdAt").orEmpty()
                    )
                }
                onMessages(list)
            }
    }

    fun observeDirectChatMeta(
        peerId: String,
        onMeta: (peerTyping: Boolean, pinnedMessageId: String?) -> Unit
    ): ListenerRegistration? {
        val myUid = currentUid() ?: return null
        val pairId = directChatPairId(myUid, peerId)
        return db.collection("direct_chats").document(pairId).addSnapshotListener { snap, _ ->
            val data = snap?.data ?: emptyMap()
            @Suppress("UNCHECKED_CAST")
            val typingMap = data["typingAtMs"] as? Map<String, Any?> ?: emptyMap()
            val peerTypingTs = (typingMap[peerId] as? Number)?.toLong() ?: 0L
            val isTyping = peerTypingTs > 0L && (System.currentTimeMillis() - peerTypingTs) < 5500L
            val pinnedId = data["pinnedMessageId"] as? String
            onMeta(isTyping, pinnedId?.takeIf { it.isNotBlank() })
        }
    }

    suspend fun setDirectChatTyping(peerId: String, isTyping: Boolean) {
        val myUid = currentUid() ?: return
        val pairId = directChatPairId(myUid, peerId)
        runCatching {
            db.collection("direct_chats").document(pairId)
                .set(
                    mapOf(
                        "participants" to listOf(myUid, peerId),
                        "typingAtMs" to mapOf(myUid to if (isTyping) System.currentTimeMillis() else 0L)
                    ),
                    SetOptions.merge()
                )
                .await()
        }
    }

    suspend fun sendDirectMessage(
        peerId: String,
        me: UserProfile,
        type: String,
        text: String,
        mediaData: String? = null,
        replyToPreview: String? = null,
        fileName: String? = null,
        audioDurationSec: Int = 0
    ) {
        val pairId = directChatPairId(me.id, peerId)
        val now = nowIso()
        db.collection("direct_chats").document(pairId)
            .set(
                mapOf(
                    "participants" to listOf(me.id, peerId),
                    "updatedAt" to now,
                    "typingAtMs" to mapOf(me.id to 0L)
                ),
                SetOptions.merge()
            )
            .await()
        db.collection("direct_chats").document(pairId).collection("messages").add(
            mapOf(
                "senderId" to me.id,
                "senderName" to me.displayName,
                "type" to type,
                "text" to text.take(1000),
                "mediaData" to mediaData,
                "fileName" to fileName?.take(120),
                "audioDurationSec" to audioDurationSec,
                "replyToPreview" to replyToPreview?.take(120),
                "isRead" to false,
                "deliveryStatus" to "SENT",
                "deliveredAtMs" to 0L,
                "readAtMs" to 0L,
                "likedBy" to emptyList<String>(),
                "heartedBy" to emptyList<String>(),
                "isPinned" to false,
                "createdAt" to now
            )
        ).await()
        pushNotification(
            peerId,
            "DIRECT_MESSAGE",
            "رسالة جديدة من ${me.displayName}",
            "New message from ${me.displayName}",
            when (type) {
                "TEXT" -> text.take(80)
                "STICKER" -> "أرسل لك ملصقاً"
                "IMAGE" -> "أرسل لك صورة"
                "AUDIO" -> "أرسل لك بصمة صوتية"
                "FILE" -> "أرسل لك ملفاً: ${fileName.orEmpty()}"
                else -> text.take(80)
            },
            if (type == "TEXT") text.take(80) else "Sent a $type"
        )
    }

    suspend fun toggleDirectMessageReaction(peerId: String, messageId: String, field: String, add: Boolean) {
        val myUid = currentUid() ?: return
        val pairId = directChatPairId(myUid, peerId)
        val safeField = if (field == "heartedBy") "heartedBy" else "likedBy"
        val op = if (add) FieldValue.arrayUnion(myUid) else FieldValue.arrayRemove(myUid)
        db.collection("direct_chats").document(pairId)
            .collection("messages").document(messageId)
            .update(safeField, op)
            .await()
    }

    suspend fun togglePinDirectMessage(peerId: String, messageId: String, pin: Boolean) {
        val myUid = currentUid() ?: return
        val pairId = directChatPairId(myUid, peerId)
        db.collection("direct_chats").document(pairId).collection("messages").document(messageId)
            .update("isPinned", pin).await()
        db.collection("direct_chats").document(pairId)
            .set(mapOf("pinnedMessageId" to if (pin) messageId else ""), SetOptions.merge()).await()
    }

    suspend fun deleteDirectMessage(peerId: String, messageId: String) {
        val myUid = currentUid() ?: return
        val pairId = directChatPairId(myUid, peerId)
        db.collection("direct_chats").document(pairId).collection("messages").document(messageId).delete().await()
    }

    suspend fun updateCountryAndDialect(countryIso: String, dialectCode: String): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("Not signed in")
        db.collection("users").document(uid).update(
            mapOf("countryIso" to countryIso.uppercase(), "dialectCode" to dialectCode.lowercase(), "updatedAt" to nowIso())
        ).await()
        session.countryIso = countryIso.uppercase()
        session.dialectCode = dialectCode.lowercase()
        return fetchMe()
    }

    private suspend fun adminLogAction(action: String, details: String) {
        runCatching {
            db.collection("audit_logs").add(
                mapOf(
                    "actorUid" to (currentUid() ?: ""),
                    "actorEmail" to (auth.currentUser?.email ?: ""),
                    "action" to action,
                    "details" to details.take(400),
                    "createdAt" to nowIso()
                )
            ).await()
        }
    }

    // --- 6B. In-App Live Admin Studio (Strictly restricted to pendragonartoriasama@gmail.com) ---
    suspend fun adminSaveRemoteConfig(updates: Map<String, Any>) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val payload = updates.toMutableMap().apply { put("updatedAt", nowIso()) }
        db.collection("config").document("public").set(payload, SetOptions.merge()).await()
        adminLogAction("CONFIG_UPDATE", updates.keys.joinToString(","))
    }

    suspend fun adminSaveThemeMedia(
        logoDataUri: String? = null,
        bgDataUri: String? = null,
        clearLogo: Boolean = false,
        clearBg: Boolean = false,
        notifyPlayersOnBrandChange: Boolean = false
    ) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val themeRef = db.collection("config").document("theme")
        val existing = runCatching { themeRef.get().await() }.getOrNull()
        val currentLogo = existing?.getString("customLogoUri").orEmpty()
        val currentVersion = (existing?.getLong("identityVersion") ?: 1L).toInt()

        val payload = mutableMapOf<String, Any>("updatedAt" to nowIso())
        if (clearLogo) {
            if (currentLogo.isNotBlank()) payload["previousLogoUri"] = currentLogo
            payload["customLogoUri"] = ""
            payload["identityVersion"] = currentVersion + 1
        } else if (logoDataUri != null) {
            if (currentLogo.isNotBlank() && currentLogo != logoDataUri) {
                payload["previousLogoUri"] = currentLogo
            }
            payload["customLogoUri"] = logoDataUri
            payload["identityVersion"] = currentVersion + 1
        }
        if (clearBg) payload["customBgUri"] = ""
        else if (bgDataUri != null) payload["customBgUri"] = bgDataUri
        themeRef.set(payload, SetOptions.merge()).await()
        adminLogAction("BRAND_MEDIA_UPDATE", "logo=${logoDataUri != null || clearLogo}, bg=${bgDataUri != null || clearBg}, ver=${currentVersion + 1}")
        if (notifyPlayersOnBrandChange) {
            runCatching {
                adminBroadcastNotification(
                    "تحديث هوية اللعبة",
                    "تم تحديث أيقونة وهوية اللعبة الجديدة — استمتع بالمظهر المحدّث!"
                )
            }
        }
    }

    suspend fun adminRestorePreviousLogo(): String? {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val themeRef = db.collection("config").document("theme")
        val snap = themeRef.get().await()
        val prev = snap.getString("previousLogoUri")?.takeIf { it.isNotBlank() }
            ?: return null
        val cur = snap.getString("customLogoUri").orEmpty()
        val ver = (snap.getLong("identityVersion") ?: 1L).toInt()
        themeRef.set(
            mapOf(
                "customLogoUri" to prev,
                "previousLogoUri" to cur,
                "identityVersion" to (ver + 1),
                "updatedAt" to nowIso()
            ),
            SetOptions.merge()
        ).await()
        adminLogAction("BRAND_LOGO_RESTORE", "Restored previous icon v${ver + 1}")
        return prev
    }

    // --- 6C. Owner Cloud Custom Templates Library (/custom_templates) ---
    suspend fun listCustomTemplates(includeHidden: Boolean = false): List<CustomTemplateItem> {
        val snap = runCatching {
            db.collection("custom_templates").limit(200).get().await()
        }.getOrNull() ?: return emptyList()
        return snap.documents.mapNotNull { d ->
            val published = d.getBoolean("isPublished") != false
            if (!includeHidden && !published) return@mapNotNull null
            CustomTemplateItem(
                id = d.id,
                name = d.getString("name").orEmpty(),
                description = d.getString("description").orEmpty(),
                category = d.getString("category") ?: "BG",
                imageDataUri = d.getString("imageDataUri").orEmpty(),
                thumbDataUri = d.getString("thumbDataUri").orEmpty().ifBlank { d.getString("imageDataUri").orEmpty() },
                isPublished = published,
                sortOrder = (d.getLong("sortOrder") ?: 0L).toInt(),
                usageCount = (d.getLong("usageCount") ?: 0L).toInt(),
                createdAt = d.getString("createdAt").orEmpty()
            )
        }.sortedWith(compareBy<CustomTemplateItem> { it.sortOrder }.thenByDescending { it.createdAt })
    }

    suspend fun adminCreateCustomTemplate(
        name: String,
        description: String,
        category: String,
        imageDataUri: String,
        thumbDataUri: String
    ): CustomTemplateItem {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val now = nowIso()
        val docRef = db.collection("custom_templates").document()
        val item = CustomTemplateItem(
            id = docRef.id,
            name = name.trim().ifBlank { "قالب جديد" },
            description = description.trim(),
            category = category.uppercase(),
            imageDataUri = imageDataUri,
            thumbDataUri = thumbDataUri,
            isPublished = true,
            sortOrder = 0,
            usageCount = 0,
            createdAt = now
        )
        docRef.set(
            mapOf(
                "name" to item.name,
                "description" to item.description,
                "category" to item.category,
                "imageDataUri" to item.imageDataUri,
                "thumbDataUri" to item.thumbDataUri,
                "isPublished" to item.isPublished,
                "sortOrder" to item.sortOrder,
                "usageCount" to 0,
                "createdAt" to now,
                "updatedAt" to now
            )
        ).await()
        adminLogAction("TEMPLATE_CREATE", "${item.category}:${item.name}")
        return item
    }

    suspend fun adminUpdateCustomTemplate(
        id: String,
        name: String,
        description: String,
        isPublished: Boolean,
        sortOrder: Int
    ) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("custom_templates").document(id).update(
            mapOf(
                "name" to name.trim(),
                "description" to description.trim(),
                "isPublished" to isPublished,
                "sortOrder" to sortOrder,
                "updatedAt" to nowIso()
            )
        ).await()
    }

    suspend fun adminDeleteCustomTemplate(id: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("custom_templates").document(id).delete().await()
        adminLogAction("TEMPLATE_DELETE", id)
    }

    suspend fun incrementTemplateUsage(id: String) {
        runCatching {
            db.collection("custom_templates").document(id)
                .update("usageCount", FieldValue.increment(1)).await()
        }
    }

    suspend fun adminListUsers(): List<AdminUserItem> = coroutineScope {
        if (!isCurrentUserAdmin()) return@coroutineScope emptyList()
        val snap = db.collection("users").limit(200).get().await()
        snap.documents.map { d ->
            async {
                val priv = runCatching {
                    db.collection("users").document(d.id).collection("private").document("account").get().await()
                }.getOrNull()
                AdminUserItem(
                    uid = d.id,
                    email = priv?.getString("email").orEmpty().ifBlank { d.getString("email").orEmpty() },
                    lastIp = priv?.getString("lastIp").orEmpty(),
                    birthDate = d.getString("birthDate").orEmpty(),
                    displayName = d.getString("displayName").orEmpty(),
                    username = d.getString("username"),
                    level = (d.getLong("level") ?: 1L).toInt(),
                    wins = (d.getLong("wins") ?: 0L).toInt(),
                    losses = (d.getLong("losses") ?: 0L).toInt(),
                    warningsCount = (d.getLong("warningsCount") ?: 0L).toInt(),
                    isBanned = d.getBoolean("isBanned") == true,
                    banReason = d.getString("banReason").orEmpty(),
                    appVersionCode = (priv?.getLong("appVersionCode") ?: 0L).toInt(),
                    appVersionName = priv?.getString("appVersionName").orEmpty(),
                    deviceModel = priv?.getString("deviceModel").orEmpty(),
                    isOwner = d.getBoolean("isOwner") == true ||
                        (priv?.getString("email") ?: d.getString("email")).orEmpty().equals(OWNER_ADMIN_EMAIL, ignoreCase = true),
                    isVerified = d.getBoolean("isVerified") == true ||
                        d.getBoolean("isOwner") == true ||
                        (priv?.getString("email") ?: d.getString("email")).orEmpty().equals(OWNER_ADMIN_EMAIL, ignoreCase = true)
                )
            }
        }.awaitAll().sortedByDescending { it.level }
    }

    suspend fun adminCountMatches(): Int {
        if (!isCurrentUserAdmin()) return 0
        return runCatching {
            db.collection("matches").limit(500).get().await().size()
        }.getOrDefault(0)
    }

    suspend fun adminSetBan(targetUid: String, banned: Boolean, reason: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("users").document(targetUid).update(
            mapOf("isBanned" to banned, "banReason" to if (banned) reason else "", "updatedAt" to nowIso())
        ).await()
    }

    suspend fun adminWarnUser(targetUid: String, reason: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val ref = db.collection("users").document(targetUid)
        val snap = ref.get().await()
        val curWarnings = (snap.getLong("warningsCount") ?: 0L).toInt()
        val cleanReason = reason.trim().ifBlank { "تحذير رسمي من إدارة اللعبة — يرجى الالتزام بقوانين اللعب النظيف" }
        ref.update(
            mapOf(
                "warningsCount" to curWarnings + 1,
                "lastWarning" to cleanReason,
                "updatedAt" to nowIso()
            )
        ).await()
        pushNotification(
            targetUid,
            "ADMIN_WARNING",
            "⚠️ تحذير رسمي من الإدارة",
            "⚠️ Official Admin Warning",
            cleanReason,
            cleanReason
        )
    }

    suspend fun adminDeleteUserAccount(targetUid: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val ref = db.collection("users").document(targetUid)
        val snap = ref.get().await()
        val uname = snap.getString("username")?.trim()?.lowercase()
        if (!uname.isNullOrBlank()) {
            runCatching { db.collection("usernames").document(uname).delete().await() }
        }
        runCatching { ref.collection("private").document("account").delete().await() }
        ref.delete().await()
    }

    suspend fun adminListReports(): List<AdminReportItem> {
        if (!isCurrentUserAdmin()) return emptyList()
        val snap = db.collection("reports").limit(100).get().await()
        return snap.documents.map { d ->
            AdminReportItem(
                id = d.id,
                reporterId = d.getString("reporterId").orEmpty(),
                targetType = d.getString("targetType").orEmpty(),
                targetId = d.getString("targetId").orEmpty(),
                reason = d.getString("reason").orEmpty(),
                details = d.getString("details").orEmpty(),
                status = d.getString("status") ?: "OPEN",
                createdAt = d.getString("createdAt").orEmpty()
            )
        }.sortedByDescending { it.createdAt }
    }

    suspend fun adminResolveReport(reportId: String, status: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("reports").document(reportId).update(
            mapOf("status" to status, "updatedAt" to nowIso())
        ).await()
    }

    suspend fun adminListActiveRooms(): List<RoomDto> {
        if (!isCurrentUserAdmin()) return emptyList()
        val snap = db.collection("rooms").limit(60).get().await()
        return snap.documents.map { mapRoom(it.id, it.data ?: emptyMap()) }
    }

    suspend fun adminCloseRoom(roomId: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("rooms").document(roomId).delete().await()
    }

    suspend fun adminListCustomQuestions(): List<AdminQuestionItem> {
        if (!isCurrentUserAdmin()) return emptyList()
        val snap = db.collection("questions").limit(80).get().await()
        return snap.documents.map { d ->
            @Suppress("UNCHECKED_CAST")
            AdminQuestionItem(
                id = d.id,
                categoryId = d.getString("categoryId").orEmpty(),
                difficulty = d.getString("difficulty") ?: "medium",
                textAr = d.getString("textAr").orEmpty(),
                optionsAr = (d.get("optionsAr") as? List<String>) ?: emptyList(),
                correctIndex = (d.getLong("correctIndex") ?: 0L).toInt()
            )
        }
    }

    suspend fun adminAddQuestion(
        categoryId: String,
        difficulty: String,
        textAr: String,
        optionsAr: List<String>,
        correctIndex: Int,
        explanationAr: String
    ) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("questions").add(
            mapOf(
                "categoryId" to categoryId,
                "difficulty" to difficulty,
                "questionType" to "objective",
                "textAr" to textAr.trim(),
                "textEn" to textAr.trim(),
                "optionsAr" to optionsAr,
                "optionsEn" to optionsAr,
                "correctIndex" to correctIndex.coerceIn(0, 3),
                "explanationAr" to explanationAr.trim(),
                "explanationEn" to explanationAr.trim(),
                "isActive" to true,
                "createdAt" to nowIso()
            )
        ).await()
    }

    suspend fun adminDeleteQuestion(qId: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        db.collection("questions").document(qId).delete().await()
    }

    suspend fun adminBroadcastNotification(titleAr: String, bodyAr: String) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        val users = db.collection("users").limit(200).get().await()
        val now = nowIso()
        for (doc in users.documents) {
            runCatching {
                db.collection("notifications").add(
                    mapOf(
                        "userId" to doc.id,
                        "type" to "ADMIN_BROADCAST",
                        "titleAr" to titleAr.trim(),
                        "titleEn" to titleAr.trim(),
                        "bodyAr" to bodyAr.trim(),
                        "bodyEn" to bodyAr.trim(),
                        "isRead" to false,
                        "createdAt" to now
                    )
                ).await()
            }
        }
    }

    // --- 7. Leaderboards (TOP 1/3/4/10/100 across 6 scopes), Badges, Notifications, Reports ---
    suspend fun getLeaderboard(
        scope: String,
        countryIso: String = session.countryIso,
        categoryId: String = "football"
    ): List<LeaderboardEntry> {
        val uid = currentUid() ?: return emptyList()
        val snap = db.collection("users")
            .orderBy("rankScore", Query.Direction.DESCENDING)
            .limit(120)
            .get()
            .await()

        val friendIds = if (scope == "friends") {
            getFriends().friends.map { it.id }.toSet() + uid
        } else null

        val myRegionCountries = if (scope == "regional") {
            com.tahaddi.aloqool.data.local.GlobalServerRegistry.regionForCountry(countryIso).countryIsoCodes
        } else emptySet()

        @Suppress("UNCHECKED_CAST")
        val mapped = snap.documents
            .filter { it.getBoolean("isBanned") != true }
            .filter { friendIds == null || friendIds.contains(it.id) }
            .filter { d ->
                val userIso = (d.getString("countryIso") ?: "IQ").uppercase()
                when (scope) {
                    "country" -> userIso.equals(countryIso, ignoreCase = true)
                    "regional" -> myRegionCountries.isEmpty() || userIso in myRegionCountries
                    else -> true
                }
            }
            .map { d ->
                val wins = (d.getLong("wins") ?: 0L).toInt()
                val losses = (d.getLong("losses") ?: 0L).toInt()
                val total = (wins + losses).coerceAtLeast(1)
                val catMap = d.get("categoryScores") as? Map<String, Any?>
                val catScore = (catMap?.get(categoryId) as? Number)?.toInt() ?: (d.getLong("rankScore") ?: 1000L).toInt()
                val roleStr = d.getString("role") ?: "USER"
                val isOwn = d.getBoolean("isOwner") == true ||
                    roleStr.equals("OWNER", ignoreCase = true) ||
                    roleStr.equals("ADMIN", ignoreCase = true)
                val isVer = isOwn || d.getBoolean("isVerified") == true
                LeaderboardEntry(
                    rank = 1,
                    userId = d.id,
                    displayName = d.getString("displayName").orEmpty(),
                    username = d.getString("username"),
                    photoUrl = d.getString("photoUrl"),
                    countryIso = d.getString("countryIso") ?: "IQ",
                    level = (d.getLong("level") ?: 1L).toInt(),
                    xp = (d.getLong("xp") ?: 0L),
                    wins = wins,
                    losses = losses,
                    winRate = if (wins + losses > 0) (wins * 100) / total else 0,
                    rankScore = (d.getLong("rankScore") ?: 1000L).toInt(),
                    weeklyScore = (d.getLong("weeklyScore") ?: 0L).toInt(),
                    monthlyScore = (d.getLong("monthlyScore") ?: 0L).toInt(),
                    categoryScore = catScore,
                    isVerified = isVer,
                    isOwner = isOwn,
                    isCurrentUser = d.id == uid
                )
            }
        return LeaderboardLogic.rankAndSort(mapped, scope).take(100)
    }

    suspend fun getBadges(user: UserProfile): List<BadgeDto> {
        val unlocked = user.badges.map { it.code }.toSet()
        val lv = user.level
        return listOf(
            BadgeDto("1", "FIRST_WIN", "الانتصار الأول", "First Victory", "فز بأول مباراة", "Win your first match", "emoji_events", "BRONZE", unlocked.contains("FIRST_WIN")),
            BadgeDto("2", "STREAK_3", "سلسلة مشتعلة", "Hot Streak", "3 انتصارات متتالية", "3 wins in a row", "whatshot", "BRONZE", unlocked.contains("STREAK_3")),
            BadgeDto("3", "CLUTCH_TIEBREAKER", "بطل كسر التعادل", "Tie-Breaker Hero", "فز بجولة كسر التعادل", "Win a tie-breaker", "military_tech", "SILVER", unlocked.contains("CLUTCH_TIEBREAKER")),
            BadgeDto("4", "GENIUS_SLAYER", "قاهر الصعب جداً", "Very Hard Master", "فز بالمستوى الصعب جداً", "Win on Very Hard", "auto_awesome", "GOLD", unlocked.contains("GENIUS_SLAYER")),
            BadgeDto("5", "LEVEL_10", "المفكر الصاعد", "Rising Mind", "وصل للمستوى 10", "Reach Level 10", "stars", "SILVER", lv >= 10 || unlocked.contains("LEVEL_10")),
            BadgeDto("6", "LEVEL_50", "خبير التحديات", "Arena Master", "وصل للمستوى 50", "Reach Level 50", "workspace_premium", "GOLD", lv >= 50 || unlocked.contains("LEVEL_50")),
            BadgeDto("7", "LEGEND_100", "أسطورة المئوية", "Centurion Legend", "وصل للمستوى 100", "Reach Level 100", "crown", "LEGEND", lv >= 100 || unlocked.contains("LEGEND_100")),
            BadgeDto("8", "LEVEL_250", "سيد العقول", "Grand Sovereign", "وصل للمستوى 250", "Reach Level 250", "diamond", "MYTHIC", lv >= 250 || unlocked.contains("LEVEL_250")),
            BadgeDto("9", "LEVEL_500", "إمبراطور المعرفة", "Knowledge Emperor", "وصل للمستوى 500", "Reach Level 500", "military_tech", "MYTHIC", lv >= 500 || unlocked.contains("LEVEL_500")),
            BadgeDto("10", "LEVEL_1000", "خالد الألفية", "Millennium Immortal", "وصل للمستوى 1000", "Reach Level 1000", "auto_awesome", "COSMIC", lv >= 1000 || unlocked.contains("LEVEL_1000")),
            BadgeDto("11", "LEVEL_5000", "أيقونة العباقرة الخالدة", "Eternal Genius Icon", "وصل للمستوى 5000+", "Reach Level 5000+", "verified", "ETERNAL", lv >= 5000 || unlocked.contains("LEVEL_5000")),
            BadgeDto("12", "WIN_DOMINO", "أستاذ الدومنة", "Domino Master", "فز بمباراة دومنة", "Win a Domino match", "casino", "GOLD", unlocked.contains("WIN_DOMINO")),
            BadgeDto("13", "WIN_LUDO", "بطل اللودو", "Ludo Champion", "فز بمباراة لودو", "Win a Ludo match", "sports_esports", "GOLD", unlocked.contains("WIN_LUDO")),
            BadgeDto("14", "WIN_BILLIARDS", "قنّاص البليارد", "8-Ball Shark", "فز بمباراة بليارد 8-Ball", "Win a Billiards match", "sports", "GOLD", unlocked.contains("WIN_BILLIARDS"))
        )
    }

    suspend fun getMatchHistory(): List<MatchHistoryEntry> {
        val uid = currentUid() ?: return emptyList()
        val snap = db.collection("matches")
            .whereArrayContains("playerIds", uid)
            .limit(30)
            .get()
            .await()
        return snap.documents
            .filter { it.getString("status") == "COMPLETED" }
            .map { d ->
                val players = parseMatchPlayers(d.get("players"))
                val me = players.find { it.userId == uid }
                val won = d.getString("winnerId") == uid
                val catId = d.getString("categoryId") ?: "general_culture"
                val cat = questionEngine.categories.find { it.id == catId }
                MatchHistoryEntry(
                    matchId = d.id,
                    categoryId = catId,
                    categoryNameAr = cat?.nameAr ?: catId,
                    categoryNameEn = cat?.nameEn ?: catId,
                    difficulty = d.getString("difficulty") ?: "medium",
                    status = "COMPLETED",
                    isWinner = won,
                    score = me?.score ?: 0,
                    correctAnswers = me?.correctAnswers ?: 0,
                    totalAnswers = me?.totalAnswers ?: 0,
                    xpEarned = if (won) (d.getLong("winnerXpEarned") ?: 120L).toInt() else 0,
                    tieBreakerRounds = (d.getLong("tieBreakerRounds") ?: 0L).toInt(),
                    startedAt = d.getString("startedAt").orEmpty()
                )
            }
            .sortedByDescending { it.startedAt }
    }

    fun observeNotifications(onList: (List<NotificationDto>) -> Unit): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("notifications")
            .whereEqualTo("userId", uid)
            .limit(40)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                val list = snap.documents.map { d ->
                    NotificationDto(
                        id = d.id,
                        type = d.getString("type").orEmpty(),
                        titleAr = d.getString("titleAr").orEmpty(),
                        titleEn = d.getString("titleEn").orEmpty(),
                        bodyAr = d.getString("bodyAr").orEmpty(),
                        bodyEn = d.getString("bodyEn").orEmpty(),
                        isRead = d.getBoolean("isRead") == true,
                        createdAt = d.getString("createdAt").orEmpty()
                    )
                }.sortedByDescending { it.createdAt }
                onList(list)
            }
    }

    suspend fun markAllNotificationsRead() {
        val uid = currentUid() ?: return
        val snap = db.collection("notifications").whereEqualTo("userId", uid).whereEqualTo("isRead", false).get().await()
        for (doc in snap.documents) {
            doc.reference.update("isRead", true).await()
        }
    }

    suspend fun submitReport(targetType: String, targetId: String, reason: String, details: String) {
        val uid = currentUid() ?: return
        db.collection("reports").add(
            mapOf(
                "reporterId" to uid,
                "targetType" to targetType,
                "targetId" to targetId,
                "reason" to reason,
                "details" to details,
                "status" to "OPEN",
                "createdAt" to nowIso(),
                "updatedAt" to nowIso()
            )
        ).await()
    }

    private suspend fun pushNotification(userId: String, type: String, titleAr: String, titleEn: String, bodyAr: String, bodyEn: String) {
        runCatching {
            db.collection("notifications").add(
                mapOf(
                    "userId" to userId,
                    "type" to type,
                    "titleAr" to titleAr,
                    "titleEn" to titleEn,
                    "bodyAr" to bodyAr,
                    "bodyEn" to bodyEn,
                    "isRead" to false,
                    "createdAt" to nowIso()
                )
            ).await()
        }
    }

    // --- Helpers & Mappers (Unlimited Scalable Levels — ZERO Level-100 Ceiling!) ---
    private fun mapUserDoc(uid: String, data: Map<String, Any>): UserProfile {
        val xp = (data["xp"] as? Number)?.toLong() ?: 0L
        val prog = com.tahaddi.aloqool.data.local.LevelProgressionEngine.computeProgress(xp)
        val wins = (data["wins"] as? Number)?.toInt() ?: 0
        val losses = (data["losses"] as? Number)?.toInt() ?: 0
        val total = (data["totalMatches"] as? Number)?.toInt() ?: (wins + losses)
        @Suppress("UNCHECKED_CAST")
        val badgeCodes = (data["badges"] as? List<String>) ?: emptyList()

        val roleStr = data["role"] as? String ?: "USER"
        val emailLower = (if (uid == currentUid()) auth.currentUser?.email else data["email"] as? String)?.trim()?.lowercase()
        val isOwnerAcct = data["isOwner"] as? Boolean == true ||
            emailLower == "pendragonartoriasama@gmail.com" ||
            roleStr.equals("OWNER", ignoreCase = true) ||
            roleStr.equals("ADMIN", ignoreCase = true)
        val isVerifiedAcct = isOwnerAcct || (data["isVerified"] as? Boolean == true)

        return UserProfile(
            id = uid,
            email = if (uid == currentUid()) auth.currentUser?.email else null,
            displayName = data["displayName"] as? String ?: "لاعب",
            username = data["username"] as? String,
            photoUrl = data["photoUrl"] as? String,
            bio = data["bio"] as? String ?: "",
            level = prog.level,
            xp = xp,
            currentLevelXp = prog.currentLevelXp,
            nextLevelXp = prog.nextLevelXp,
            levelProgressPercent = prog.progressPercent,
            levelTitleAr = prog.tier.titleAr,
            levelTierColorHex = prog.tier.tierColorHex,
            wins = wins,
            losses = losses,
            totalMatches = total,
            winRate = if (total > 0) (wins * 100) / total else 0,
            winStreak = (data["winStreak"] as? Number)?.toInt() ?: 0,
            bestStreak = (data["bestStreak"] as? Number)?.toInt() ?: 0,
            rankScore = (data["rankScore"] as? Number)?.toInt() ?: 1000,
            globalRank = 1,
            role = roleStr,
            allowEmbarrassing = data["allowEmbarrassing"] as? Boolean ?: true,
            language = data["language"] as? String ?: session.language,
            theme = data["theme"] as? String ?: "dark",
            soundEnabled = data["soundEnabled"] as? Boolean ?: true,
            needsProfileSetup = (data["username"] as? String).isNullOrBlank(),
            birthDate = data["birthDate"] as? String,
            countryIso = (data["countryIso"] as? String)?.ifBlank { "IQ" } ?: "IQ",
            dialectCode = (data["dialectCode"] as? String)?.ifBlank { "iq" } ?: "iq",
            warningsCount = (data["warningsCount"] as? Number)?.toInt() ?: 0,
            lastWarning = data["lastWarning"] as? String ?: "",
            twoFactorEnabled = data["twoFactorEnabled"] as? Boolean ?: false,
            isVerified = isVerifiedAcct,
            isOwner = isOwnerAcct,
            preferredServerRegion = (data["preferredServerRegion"] as? String)?.ifBlank { "AUTO" } ?: "AUTO",
            lastSeenMs = (data["lastSeenMs"] as? Number)?.toLong() ?: 0L,
            readReceiptsEnabled = data["readReceiptsEnabled"] as? Boolean ?: true,
            showLastSeen = data["showLastSeen"] as? Boolean ?: true,
            badges = badgeCodes.map { BadgeDto(code = it, nameAr = it, nameEn = it, unlocked = true) }
        )
    }

    private fun mapPlayerSummary(uid: String, data: Map<String, Any>): PlayerSummary {
        val roleStr = data["role"] as? String ?: "USER"
        val isOwnerAcct = data["isOwner"] as? Boolean == true ||
            roleStr.equals("OWNER", ignoreCase = true) ||
            roleStr.equals("ADMIN", ignoreCase = true)
        val isVerifiedAcct = isOwnerAcct || (data["isVerified"] as? Boolean == true)
        return PlayerSummary(
            id = uid,
            displayName = data["displayName"] as? String ?: "لاعب",
            username = data["username"] as? String,
            photoUrl = data["photoUrl"] as? String,
            bio = data["bio"] as? String ?: "",
            level = (data["level"] as? Number)?.toInt() ?: 1,
            rankScore = (data["rankScore"] as? Number)?.toInt() ?: 1000,
            wins = (data["wins"] as? Number)?.toInt() ?: 0,
            losses = (data["losses"] as? Number)?.toInt() ?: 0,
            isVerified = isVerifiedAcct,
            isOwner = isOwnerAcct,
            countryIso = (data["countryIso"] as? String)?.ifBlank { "IQ" } ?: "IQ",
            preferredServerRegion = (data["preferredServerRegion"] as? String)?.ifBlank { "AUTO" } ?: "AUTO",
            lastSeenMs = (data["lastSeenMs"] as? Number)?.toLong() ?: 0L,
            showLastSeen = data["showLastSeen"] as? Boolean ?: true
        )
    }

    private fun mapChallenge(id: String, d: Map<String, Any?>, myUid: String): ChallengeItem {
        val senderId = d["senderId"] as? String ?: ""
        val receiverId = d["receiverId"] as? String ?: ""
        return ChallengeItem(
            id = id,
            senderId = senderId,
            receiverId = receiverId,
            direction = if (senderId == myUid) "OUTGOING" else "INCOMING",
            status = d["status"] as? String ?: "PENDING",
            categoryId = d["categoryId"] as? String ?: "general_culture",
            difficulty = d["difficulty"] as? String ?: "medium",
            roundsPerPlayer = (d["roundsPerPlayer"] as? Number)?.toInt() ?: 5,
            timeLimitSeconds = (d["timeLimitSeconds"] as? Number)?.toInt() ?: 25,
            roomId = d["roomId"] as? String,
            sender = PlayerSummary(id = senderId, displayName = d["senderName"] as? String ?: "لاعب", level = (d["senderLevel"] as? Number)?.toInt() ?: 1),
            receiver = PlayerSummary(id = receiverId, displayName = d["receiverName"] as? String ?: "لاعب"),
            createdAt = d["createdAt"] as? String ?: ""
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun mapRoom(id: String, d: Map<String, Any?>): RoomDto {
        val rawMembers = (d["members"] as? List<Map<String, Any?>>) ?: emptyList()
        val members = rawMembers.map { m ->
            RoomMember(
                userId = m["userId"] as? String ?: "",
                displayName = m["displayName"] as? String ?: "",
                username = m["username"] as? String,
                photoUrl = m["photoUrl"] as? String,
                level = (m["level"] as? Number)?.toInt() ?: 1,
                role = m["role"] as? String ?: "PLAYER",
                isReady = m["isReady"] as? Boolean ?: false,
                isConnected = m["isConnected"] as? Boolean ?: true,
                inVoice = m["inVoice"] as? Boolean ?: false,
                isMicMuted = m["isMicMuted"] as? Boolean ?: false,
                isVerified = m["isVerified"] as? Boolean ?: false,
                isOwner = m["isOwner"] as? Boolean ?: false
            )
        }
        val playerIds = (d["playerIds"] as? List<String>) ?: members.map { it.userId }
        val spectatorIds = (d["spectatorIds"] as? List<String>) ?: emptyList()
        return RoomDto(
            id = id,
            code = d["code"] as? String ?: "",
            name = d["name"] as? String ?: "",
            hostId = d["hostId"] as? String ?: "",
            visibility = d["visibility"] as? String ?: "PRIVATE",
            maxPlayers = (d["maxPlayers"] as? Number)?.toInt() ?: 2,
            status = d["status"] as? String ?: "WAITING",
            categoryId = d["categoryId"] as? String,
            difficulty = d["difficulty"] as? String ?: "medium",
            roundsPerPlayer = (d["roundsPerPlayer"] as? Number)?.toInt() ?: 5,
            timeLimitSeconds = (d["timeLimitSeconds"] as? Number)?.toInt() ?: 25,
            allowEmbarrassing = d["allowEmbarrassing"] as? Boolean ?: false,
            voiceEnabled = d["voiceEnabled"] as? Boolean ?: true,
            allowSpectators = d["allowSpectators"] as? Boolean ?: false,
            playerIds = playerIds,
            spectatorIds = spectatorIds,
            activeMatchId = d["activeMatchId"] as? String,
            members = members
        )
    }

    private fun memberToMap(m: RoomMember) = mapOf(
        "userId" to m.userId,
        "displayName" to m.displayName,
        "username" to m.username,
        "photoUrl" to m.photoUrl,
        "level" to m.level,
        "role" to m.role,
        "isReady" to m.isReady,
        "isConnected" to m.isConnected,
        "inVoice" to m.inVoice,
        "isMicMuted" to m.isMicMuted,
        "isVerified" to m.isVerified,
        "isOwner" to m.isOwner
    )

    private fun matchPlayerToMap(p: MatchPlayerDto) = mapOf(
        "userId" to p.userId,
        "displayName" to p.displayName,
        "username" to p.username,
        "photoUrl" to p.photoUrl,
        "level" to p.level,
        "turnOrder" to p.turnOrder,
        "score" to p.score,
        "correctAnswers" to p.correctAnswers,
        "totalAnswers" to p.totalAnswers,
        "connected" to p.connected
    )

    @Suppress("UNCHECKED_CAST")
    private fun parseMatchPlayers(raw: Any?): List<MatchPlayerDto> {
        val list = raw as? List<Map<String, Any?>> ?: return emptyList()
        return list.map { m ->
            MatchPlayerDto(
                userId = m["userId"] as? String ?: "",
                displayName = m["displayName"] as? String ?: "",
                username = m["username"] as? String,
                photoUrl = m["photoUrl"] as? String,
                level = (m["level"] as? Number)?.toInt() ?: 1,
                turnOrder = (m["turnOrder"] as? Number)?.toInt() ?: 0,
                score = (m["score"] as? Number)?.toInt() ?: 0,
                correctAnswers = (m["correctAnswers"] as? Number)?.toInt() ?: 0,
                totalAnswers = (m["totalAnswers"] as? Number)?.toInt() ?: 0,
                connected = m["connected"] as? Boolean ?: true
            )
        }
    }

    private fun localQuestionToMap(q: LocalQuestion) = mapOf(
        "id" to q.id,
        "categoryId" to q.categoryId,
        "difficulty" to q.difficulty,
        "questionType" to q.questionType,
        "textAr" to q.textAr,
        "textEn" to q.textEn,
        "optionsAr" to q.optionsAr,
        "optionsEn" to q.optionsEn,
        "correctIndex" to q.correctIndex,
        "explanationAr" to q.explanationAr,
        "explanationEn" to q.explanationEn
    )

    @Suppress("UNCHECKED_CAST")
    private fun parseLocalQuestion(raw: Any?): LocalQuestion {
        val m = raw as? Map<String, Any?> ?: return LocalQuestion()
        return LocalQuestion(
            id = m["id"] as? String ?: "",
            categoryId = m["categoryId"] as? String ?: "",
            difficulty = m["difficulty"] as? String ?: "medium",
            questionType = m["questionType"] as? String ?: "objective",
            textAr = m["textAr"] as? String ?: "",
            textEn = m["textEn"] as? String ?: "",
            optionsAr = m["optionsAr"] as? List<String>,
            optionsEn = m["optionsEn"] as? List<String>,
            correctIndex = (m["correctIndex"] as? Number)?.toInt(),
            explanationAr = m["explanationAr"] as? String ?: "",
            explanationEn = m["explanationEn"] as? String ?: ""
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun parseTurnResult(matchId: String, raw: Any?): TurnResultDto? {
        val m = raw as? Map<String, Any?> ?: return null
        return TurnResultDto(
            matchId = matchId,
            turnNumber = (m["turnNumber"] as? Number)?.toInt() ?: 0,
            playerId = m["playerId"] as? String ?: "",
            isCorrect = m["isCorrect"] as? Boolean ?: false,
            timedOut = m["timedOut"] as? Boolean ?: false,
            pointsAwarded = (m["pointsAwarded"] as? Number)?.toInt() ?: 0,
            explanationAr = m["explanationAr"] as? String ?: "",
            explanationEn = m["explanationEn"] as? String ?: ""
        )
    }

    // --- Persistent Account-Linked Cloud Question History (Survives Phone Switch & Logout/Login) ---
    suspend fun recordCloudQuestionHistory(q: LocalQuestion, wasCorrect: Boolean?) {
        val uid = currentUid() ?: return
        val fp = com.tahaddi.aloqool.data.local.QuestionEngineLogic.normalizeFingerprint(q.textAr)
        val sem = com.tahaddi.aloqool.data.local.QuestionEngineLogic.extractSemanticTokens(q.textAr).take(16)
        val now = nowIso()
        val rec = com.tahaddi.aloqool.data.local.QuestionHistoryRecord(
            questionId = q.id,
            userId = uid,
            seenAt = now,
            categoryId = q.categoryId,
            difficulty = q.difficulty,
            language = session.language,
            countryIso = session.countryIso,
            wasCorrect = wasCorrect,
            seenCount = 1,
            textFingerprint = fp,
            semanticSignature = sem
        )
        session.recordQuestionSeen(rec)
        runCatching {
            val safeId = q.id.replace("/", "_").take(120)
            db.collection("users").document(uid)
                .collection("question_history").document(safeId)
                .set(
                    mapOf(
                        "questionId" to q.id,
                        "userId" to uid,
                        "seenAt" to now,
                        "categoryId" to q.categoryId,
                        "difficulty" to q.difficulty,
                        "language" to session.language,
                        "countryIso" to session.countryIso,
                        "wasCorrect" to (wasCorrect ?: false),
                        "seenCount" to com.google.firebase.firestore.FieldValue.increment(1),
                        "textFingerprint" to fp,
                        "semanticSignature" to sem
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()
        }
        // Quality Calibration Telemetry: aggregate question pass rate for difficulty audit
        if (wasCorrect != null) {
            runCatching {
                val safeId = q.id.replace("/", "_").take(120)
                db.collection("question_stats").document(safeId)
                    .set(
                        mapOf(
                            "questionId" to q.id,
                            "categoryId" to q.categoryId,
                            "difficulty" to q.difficulty,
                            "attempts" to com.google.firebase.firestore.FieldValue.increment(1),
                            "correct" to com.google.firebase.firestore.FieldValue.increment(if (wasCorrect) 1 else 0),
                            "updatedAt" to now
                        ),
                        com.google.firebase.firestore.SetOptions.merge()
                    ).await()
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun syncCloudQuestionHistory() {
        val uid = currentUid() ?: return
        session.activeUserId = uid
        runCatching {
            val snap = db.collection("users").document(uid)
                .collection("question_history")
                .limit(2000)
                .get()
                .await()
            val records = snap.documents.mapNotNull { d ->
                val qid = d.getString("questionId") ?: d.id
                if (qid.isBlank()) return@mapNotNull null
                com.tahaddi.aloqool.data.local.QuestionHistoryRecord(
                    questionId = qid,
                    userId = uid,
                    seenAt = d.getString("seenAt").orEmpty(),
                    categoryId = d.getString("categoryId").orEmpty(),
                    difficulty = d.getString("difficulty") ?: "medium",
                    language = d.getString("language") ?: "ar",
                    countryIso = d.getString("countryIso") ?: "IQ",
                    wasCorrect = d.getBoolean("wasCorrect"),
                    seenCount = (d.getLong("seenCount") ?: 1L).toInt(),
                    textFingerprint = d.getString("textFingerprint").orEmpty(),
                    semanticSignature = (d.get("semanticSignature") as? List<String>) ?: emptyList()
                )
            }
            session.mergeCloudQuestionHistory(uid, records)
        }
    }

    private fun mapToLocalQuestion(m: Map<String, Any?>): LocalQuestion = parseLocalQuestion(m)

    // --- Play & Learn Private Owner-Only Student Lessons (`users/{uid}/lessons`) ---
    suspend fun saveStudentLesson(lesson: com.tahaddi.aloqool.data.local.SavedStudentLesson) {
        val uid = currentUid() ?: throw IllegalStateException("يرجى تسجيل الدخول لحفظ الدرس")
        val docId = lesson.id.ifBlank { "lesson_${System.currentTimeMillis()}" }.replace("/", "_")
        val nowMs = System.currentTimeMillis()
        db.collection("users").document(uid).collection("lessons").document(docId).set(
            mapOf(
                "id" to docId,
                "ownerUid" to uid,
                "title" to lesson.title.take(120),
                "rawText" to lesson.rawText.take(20000),
                "contentType" to lesson.contentType,
                "stage" to lesson.metadata.stage,
                "grade" to lesson.metadata.grade,
                "subject" to lesson.metadata.subject,
                "countryIso" to lesson.metadata.countryIso,
                "curriculum" to lesson.metadata.curriculum,
                "lessonLanguage" to lesson.metadata.lessonLanguage,
                "masteryPercent" to lesson.masteryPercent,
                "questionCount" to lesson.questionCount,
                "createdAtMs" to (if (lesson.createdAtMs > 0L) lesson.createdAtMs else nowMs),
                "updatedAtMs" to nowMs
            ),
            com.google.firebase.firestore.SetOptions.merge()
        ).await()
    }

    suspend fun loadStudentLessons(): List<com.tahaddi.aloqool.data.local.SavedStudentLesson> {
        val uid = currentUid() ?: return emptyList()
        val snap = db.collection("users").document(uid).collection("lessons")
            .orderBy("updatedAtMs", Query.Direction.DESCENDING)
            .limit(40)
            .get()
            .await()
        return snap.documents.map { d ->
            com.tahaddi.aloqool.data.local.SavedStudentLesson(
                id = d.getString("id") ?: d.id,
                title = d.getString("title").orEmpty(),
                rawText = d.getString("rawText").orEmpty(),
                contentType = d.getString("contentType") ?: "GENERAL_LESSON",
                metadata = com.tahaddi.aloqool.data.local.LessonMetadata(
                    stage = d.getString("stage") ?: "MIDDLE",
                    grade = d.getString("grade").orEmpty(),
                    subject = d.getString("subject").orEmpty(),
                    countryIso = d.getString("countryIso") ?: "IQ",
                    curriculum = d.getString("curriculum").orEmpty(),
                    lessonLanguage = d.getString("lessonLanguage") ?: "ar"
                ),
                masteryPercent = (d.getLong("masteryPercent") ?: 0L).toInt(),
                questionCount = (d.getLong("questionCount") ?: 0L).toInt(),
                createdAtMs = d.getLong("createdAtMs") ?: 0L,
                updatedAtMs = d.getLong("updatedAtMs") ?: 0L
            )
        }
    }

    suspend fun deleteStudentLesson(lessonId: String) {
        val uid = currentUid() ?: return
        db.collection("users").document(uid).collection("lessons").document(lessonId).delete().await()
    }

    suspend fun createLessonStudyRoom(
        host: UserProfile,
        lessonTitle: String,
        quizItems: List<com.tahaddi.aloqool.data.local.LessonQuizItem>
    ): RoomDto {
        val code = generateRoomCode()
        val docRef = db.collection("rooms").document()
        val memberMap = mapOf(
            "userId" to host.id,
            "displayName" to host.displayName,
            "username" to host.username,
            "photoUrl" to host.photoUrl,
            "level" to host.level,
            "role" to "HOST",
            "isReady" to true,
            "isConnected" to true,
            "inVoice" to false,
            "isMicMuted" to false
        )
        val lessonQs = quizItems.take(20).mapIndexed { idx, q ->
            localQuestionToMap(
                LocalQuestion(
                    id = "lesson_${docRef.id}_$idx",
                    categoryId = "play_learn_lesson",
                    difficulty = "medium",
                    questionType = "objective",
                    textAr = q.prompt,
                    textEn = q.prompt,
                    optionsAr = q.options,
                    optionsEn = q.options,
                    correctIndex = q.correctIndex,
                    explanationAr = q.explanation,
                    explanationEn = q.explanation
                )
            )
        }
        val data = hashMapOf<String, Any?>(
            "code" to code,
            "name" to "درس: ${lessonTitle.take(40)}",
            "hostId" to host.id,
            "visibility" to "PRIVATE",
            "maxPlayers" to 4,
            "status" to "WAITING",
            "categoryId" to "play_learn_lesson",
            "difficulty" to "medium",
            "roundsPerPlayer" to minOf(6, maxOf(2, lessonQs.size / 2)),
            "timeLimitSeconds" to 30,
            "allowEmbarrassing" to false,
            "voiceEnabled" to true,
            "allowSpectators" to false,
            "playerIds" to listOf(host.id),
            "spectatorIds" to emptyList<String>(),
            "activeMatchId" to null,
            "members" to listOf(memberMap),
            "customLessonQuestions" to lessonQs,
            "createdAt" to nowIso(),
            "updatedAt" to nowIso()
        )
        docRef.set(data).await()
        return mapRoom(docRef.id, data)
    }

    // --- Authentic Human Dialect Voice Packs (`voice_packs/{dialect}`) ---
    suspend fun publishDialectVoiceClip(dialectCode: String, eventKey: String, base64M4a: String) {
        val code = dialectCode.lowercase()
        db.collection("voice_packs").document(code).set(
            mapOf(
                "dialectCode" to code,
                "clip_$eventKey" to base64M4a,
                "updatedAt" to nowIso()
            ),
            com.google.firebase.firestore.SetOptions.merge()
        ).await()
    }

    suspend fun syncDialectVoicePack(dialectCode: String, targetDir: java.io.File): Int {
        val code = dialectCode.lowercase()
        return runCatching {
            val snap = db.collection("voice_packs").document(code).get().await()
            if (!snap.exists()) return 0
            targetDir.mkdirs()
            var installed = 0
            for (ev in com.tahaddi.aloqool.service.DialectVoiceManager.ALL_EVENT_KEYS) {
                val b64 = snap.getString("clip_$ev")
                if (!b64.isNullOrBlank()) {
                    val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                    if (bytes.size > 800) {
                        java.io.File(targetDir, "$ev.m4a").writeBytes(bytes)
                        installed++
                    }
                }
            }
            installed
        }.getOrDefault(0)
    }

    // --- Priority 5: Legal Licensed Audio Tracks (`audio_tracks`) & Consent-Gated Listen Together (`listen_sessions`) ---
    suspend fun getLicensedCloudAudioTracks(): List<com.tahaddi.aloqool.data.local.LicensedAudioTrack> {
        return runCatching {
            val snap = db.collection("audio_tracks").limit(120).get().await()
            snap.documents.mapNotNull { d ->
                val url = d.getString("streamUrl").orEmpty()
                val licUrl = d.getString("licenseUrl") ?: "owner_licensed"
                if (!com.tahaddi.aloqool.data.local.LicensedAudioPolicy.isAllowedLicense(licUrl, url)) return@mapNotNull null
                val durMs = d.getLong("durationMs") ?: 0L
                val kbps = (d.getLong("bitrateKbps") ?: 0L).toInt()
                com.tahaddi.aloqool.data.local.LicensedAudioTrack(
                    id = "fs_aud_${d.id}",
                    title = d.getString("title").orEmpty(),
                    artist = d.getString("artist").orEmpty(),
                    album = d.getString("album").orEmpty(),
                    category = d.getString("category") ?: "latmiyat",
                    streamUrl = url,
                    artworkUrl = d.getString("artworkUrl").orEmpty(),
                    durationMs = durMs,
                    originalDurationMs = durMs,
                    durationLabel = d.getString("durationLabel").orEmpty().ifBlank {
                        if (durMs > 0L) "${com.tahaddi.aloqool.data.local.SmartAudioDiscoveryEngine.formatDuration(durMs)} • كامل" else "كامل • مرخّص"
                    },
                    qualityLabel = d.getString("qualityLabel").orEmpty().ifBlank { if (kbps > 0) "MP3 • $kbps kbps" else "MP3 • سحابي" },
                    bitrateKbps = kbps,
                    contentValidated = true,
                    licenseName = d.getString("licenseName") ?: "مرخّص من المالك",
                    licenseUrl = licUrl,
                    sourceName = d.getString("sourceName") ?: "مكتبة تحدّي العقول المرخّصة"
                )
            }
        }.getOrDefault(emptyList())
    }

    suspend fun adminAddLicensedAudioTrack(
        title: String,
        artist: String,
        album: String,
        category: String,
        streamUrl: String,
        artworkUrl: String = "",
        licenseName: String = "مرخّص من المالك"
    ) {
        if (!isCurrentUserAdmin()) throw SecurityException("صلاحية المدير فقط")
        if (!com.tahaddi.aloqool.data.local.LicensedAudioPolicy.isAllowedStreamUrl(streamUrl)) {
            throw IllegalArgumentException("الرابط غير مسموح به قانونياً — يجب أن يكون رابط HTTPS مباشر ومسموح.")
        }
        val data = mapOf(
            "title" to title.trim(),
            "artist" to artist.trim(),
            "album" to album.trim(),
            "category" to category.trim().ifBlank { "other" },
            "streamUrl" to streamUrl.trim(),
            "artworkUrl" to artworkUrl.trim(),
            "licenseName" to licenseName.trim().ifBlank { "مرخّص من المالك" },
            "licenseUrl" to "owner_licensed",
            "sourceName" to "مكتبة تحدّي العقول المرخّصة",
            "createdAt" to nowIso()
        )
        db.collection("audio_tracks").document().set(data).await()
        adminLogAction("AUDIO_TRACK_ADD", "${title.trim()} — ${artist.trim()}")
    }

    suspend fun createListenInvite(
        me: UserProfile,
        friend: PlayerSummary,
        track: com.tahaddi.aloqool.data.local.LicensedAudioTrack
    ): com.tahaddi.aloqool.data.local.ListenSessionDto {
        if (!com.tahaddi.aloqool.data.local.LicensedAudioPolicy.isAllowedLicense(track.licenseUrl, track.streamUrl)) {
            throw IllegalStateException("المقطع الصوتي غير مرخّص قانونياً")
        }
        val ref = db.collection("listen_sessions").document()
        val nowMs = System.currentTimeMillis()
        val data = mapOf(
            "hostId" to me.id,
            "hostName" to me.displayName,
            "guestId" to friend.id,
            "guestName" to friend.displayName,
            "participants" to listOf(me.id, friend.id),
            "status" to "INVITED",
            "trackId" to track.id,
            "trackTitle" to track.title,
            "trackArtist" to track.artist,
            "trackUrl" to track.streamUrl,
            "artworkUrl" to track.artworkUrl,
            "pickerName" to me.displayName,
            "licenseName" to track.licenseName,
            "isPlaying" to false,
            "positionMs" to 0L,
            "updatedAtMs" to nowMs
        )
        ref.set(data).await()
        pushNotification(
            friend.id,
            "LISTEN_INVITE",
            "صديقك يريد الاستماع معك",
            "Listen Together Invite",
            "صديقك ${me.displayName} يريد الاستماع معك إلى «${track.title}»",
            "${me.displayName} wants to listen together to ${track.title}"
        )
        return com.tahaddi.aloqool.data.local.ListenSessionDto(
            id = ref.id,
            hostId = me.id,
            hostName = me.displayName,
            guestId = friend.id,
            guestName = friend.displayName,
            status = "INVITED",
            trackId = track.id,
            trackTitle = track.title,
            trackArtist = track.artist,
            trackUrl = track.streamUrl,
            artworkUrl = track.artworkUrl,
            pickerName = me.displayName,
            licenseName = track.licenseName,
            isPlaying = false,
            positionMs = 0L,
            updatedAtMs = nowMs
        )
    }

    suspend fun respondListenInvite(sessionId: String, accept: Boolean) {
        val nextStatus = if (accept) "ACCEPTED" else "REJECTED"
        db.collection("listen_sessions").document(sessionId).update(
            mapOf(
                "status" to nextStatus,
                "isPlaying" to accept,
                "positionMs" to 0L,
                "updatedAtMs" to System.currentTimeMillis()
            )
        ).await()
    }

    suspend fun updateListenSessionState(
        sessionId: String,
        track: com.tahaddi.aloqool.data.local.LicensedAudioTrack,
        isPlaying: Boolean,
        positionMs: Long,
        pickerName: String = ""
    ) {
        val updates = mutableMapOf<String, Any>(
            "trackId" to track.id,
            "trackTitle" to track.title,
            "trackArtist" to track.artist,
            "trackUrl" to track.streamUrl,
            "artworkUrl" to track.artworkUrl,
            "licenseName" to track.licenseName,
            "isPlaying" to isPlaying,
            "positionMs" to positionMs.coerceAtLeast(0L),
            "updatedAtMs" to System.currentTimeMillis()
        )
        if (pickerName.isNotBlank()) updates["pickerName"] = pickerName
        db.collection("listen_sessions").document(sessionId).update(updates).await()
    }

    suspend fun endListenSession(sessionId: String) {
        runCatching {
            db.collection("listen_sessions").document(sessionId).update(
                mapOf("status" to "ENDED", "isPlaying" to false, "updatedAtMs" to System.currentTimeMillis())
            ).await()
        }
    }

    private fun mapListenSession(id: String, d: Map<String, Any?>): com.tahaddi.aloqool.data.local.ListenSessionDto =
        com.tahaddi.aloqool.data.local.ListenSessionDto(
            id = id,
            hostId = d["hostId"] as? String ?: "",
            hostName = d["hostName"] as? String ?: "",
            guestId = d["guestId"] as? String ?: "",
            guestName = d["guestName"] as? String ?: "",
            status = d["status"] as? String ?: "ENDED",
            trackId = d["trackId"] as? String ?: "",
            trackTitle = d["trackTitle"] as? String ?: "",
            trackArtist = d["trackArtist"] as? String ?: "",
            trackUrl = d["trackUrl"] as? String ?: "",
            artworkUrl = d["artworkUrl"] as? String ?: "",
            pickerName = d["pickerName"] as? String ?: (d["hostName"] as? String ?: ""),
            licenseName = d["licenseName"] as? String ?: "",
            isPlaying = d["isPlaying"] as? Boolean ?: false,
            positionMs = (d["positionMs"] as? Number)?.toLong() ?: 0L,
            updatedAtMs = (d["updatedAtMs"] as? Number)?.toLong() ?: 0L
        )

    fun observeListenSession(
        sessionId: String,
        onUpdate: (com.tahaddi.aloqool.data.local.ListenSessionDto?) -> Unit
    ): ListenerRegistration {
        return db.collection("listen_sessions").document(sessionId).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) onUpdate(null)
            else onUpdate(mapListenSession(snap.id, snap.data ?: emptyMap()))
        }
    }

    fun observeIncomingListenInvites(
        onInvite: (com.tahaddi.aloqool.data.local.ListenSessionDto?) -> Unit
    ): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("listen_sessions")
            .whereEqualTo("guestId", uid)
            .whereEqualTo("status", "INVITED")
            .limit(5)
            .addSnapshotListener { snap, _ ->
                val latest = snap?.documents
                    ?.map { mapListenSession(it.id, it.data ?: emptyMap()) }
                    ?.maxByOrNull { it.updatedAtMs }
                onInvite(latest)
            }
    }

    // --- Priority 6: Tournaments (Daily, Weekly, Global, Category, Difficulty) ---
    @Suppress("UNCHECKED_CAST")
    suspend fun getTournaments(): List<TournamentDto> {
        val defaultTemplates = listOf(
            TournamentDto(
                id = "tour_daily_all",
                titleAr = "كأس التحدّي اليومي السريع",
                titleEn = "Daily Speed Mind Cup",
                type = "DAILY",
                categoryId = "general_culture",
                difficulty = "medium",
                scheduleLabelAr = "يومي • يُجدد كل 24 ساعة",
                maxParticipants = 64,
                rulesAr = "مباريات متناوبة بلا تعادل، الفوز يمنح +40 نقطة تصنيف ووسام بطل اليوم.",
                prizeAr = "وسام بطل اليوم + 350 XP",
                status = "OPEN"
            ),
            TournamentDto(
                id = "tour_weekly_football",
                titleAr = "بطولة كرة القدم الكبرى الأسبوعية",
                titleEn = "Weekly Football Masters",
                type = "CATEGORY",
                categoryId = "football",
                difficulty = "hard",
                scheduleLabelAr = "أسبوعي • كل جمعة الساعة 9 مساءً",
                maxParticipants = 128,
                rulesAr = "أسئلة كرة قدم عميقة بلا تكرار (دوري الأبطال، كأس العالم، الكرة العربية والعراقية).",
                prizeAr = "كأس أسطورة الملاعب + 600 XP",
                status = "OPEN"
            ),
            TournamentDto(
                id = "tour_global_genius",
                titleAr = "بطولة العباقرة العالمية (TOP 100)",
                titleEn = "Global Genius Championship",
                type = "DIFFICULTY",
                categoryId = "science",
                difficulty = "genius",
                scheduleLabelAr = "موسمي عالمي • مفتوح للمستوى 3+",
                maxParticipants = 100,
                rulesAr = "مستوى العباقرة حصراً — يمنع الأسئلة السهلة، خطأ الإجابة يخصم −8 نقاط.",
                prizeAr = "تاج TOP 1 العالمي + 1000 XP",
                status = "OPEN"
            ),
            TournamentDto(
                id = "tour_islamic_heritage",
                titleAr = "بطولة الثقافة الإسلامية والسيرة",
                titleEn = "Islamic Knowledge Cup",
                type = "WEEKLY",
                categoryId = "religious_islamic",
                difficulty = "hard",
                scheduleLabelAr = "أسبوعي • مفتوح للجميع",
                maxParticipants = 64,
                rulesAr = "أسئلة موثّقة من القرآن الكريم والسيرة والتاريخ الإسلامي مع كسر تعادل.",
                prizeAr = "وسام النور والمعرفة + 500 XP",
                status = "OPEN"
            )
        )
        return runCatching {
            val snap = db.collection("tournaments").limit(20).get().await()
            val remoteById = snap.documents.associate { d ->
                d.id to TournamentDto(
                    id = d.id,
                    titleAr = d.getString("titleAr").orEmpty(),
                    titleEn = d.getString("titleEn").orEmpty(),
                    type = d.getString("type") ?: "DAILY",
                    categoryId = d.getString("categoryId") ?: "general_culture",
                    difficulty = d.getString("difficulty") ?: "medium",
                    scheduleLabelAr = d.getString("scheduleLabelAr").orEmpty(),
                    maxParticipants = (d.getLong("maxParticipants") ?: 64L).toInt(),
                    participantIds = (d.get("participantIds") as? List<String>).orEmpty(),
                    rulesAr = d.getString("rulesAr").orEmpty(),
                    prizeAr = d.getString("prizeAr").orEmpty(),
                    status = d.getString("status") ?: "OPEN"
                )
            }
            val merged = defaultTemplates.map { def -> remoteById[def.id] ?: def } +
                remoteById.values.filter { r -> defaultTemplates.none { it.id == r.id } }
            merged
        }.getOrDefault(defaultTemplates)
    }

    suspend fun joinTournament(tournament: TournamentDto) {
        val uid = currentUid() ?: throw IllegalStateException("يرجى تسجيل الدخول أولاً")
        if (uid in tournament.participantIds) return
        if (tournament.participantIds.size >= tournament.maxParticipants) {
            throw IllegalStateException("اكتمل عدد المشاركين في البطولة")
        }
        val ref = db.collection("tournaments").document(tournament.id)
        val snap = ref.get().await()
        if (!snap.exists()) {
            ref.set(
                mapOf(
                    "titleAr" to tournament.titleAr,
                    "titleEn" to tournament.titleEn,
                    "type" to tournament.type,
                    "categoryId" to tournament.categoryId,
                    "difficulty" to tournament.difficulty,
                    "scheduleLabelAr" to tournament.scheduleLabelAr,
                    "maxParticipants" to tournament.maxParticipants,
                    "participantIds" to listOf(uid),
                    "rulesAr" to tournament.rulesAr,
                    "prizeAr" to tournament.prizeAr,
                    "status" to "OPEN",
                    "updatedAt" to nowIso()
                )
            ).await()
        } else {
            ref.update(
                "participantIds", com.google.firebase.firestore.FieldValue.arrayUnion(uid),
                "updatedAt", nowIso()
            ).await()
        }
    }

    // --- Global Multi-Game Platform: Atomic Transactional Online Game Rooms (DOMINO | LUDO | BILLIARDS) ---
    suspend fun createMiniGameRoom(
        gameType: String,
        visibility: String,
        maxPlayers: Int,
        initialStateJson: String,
        me: UserProfile
    ): GameRoomDto {
        val code = generateRoomCode()
        val ref = db.collection("game_rooms").document()
        val nowMs = System.currentTimeMillis()
        val playerNames = mapOf(me.id to me.displayName)
        val data = hashMapOf<String, Any?>(
            "code" to code,
            "gameType" to gameType.uppercase(),
            "visibility" to visibility.uppercase(),
            "status" to "WAITING",
            "hostId" to me.id,
            "hostName" to me.displayName,
            "maxPlayers" to maxPlayers.coerceIn(2, 4),
            "playerIds" to listOf(me.id),
            "playerNames" to playerNames,
            "lastHeartbeats" to mapOf(me.id to nowMs),
            "stateJson" to initialStateJson,
            "stateVersion" to 1L,
            "winnerId" to null,
            "updatedAtMs" to nowMs
        )
        ref.set(data).await()
        return GameRoomDto(
            id = ref.id,
            code = code,
            gameType = gameType.uppercase(),
            visibility = visibility.uppercase(),
            status = "WAITING",
            hostId = me.id,
            hostName = me.displayName,
            maxPlayers = maxPlayers.coerceIn(2, 4),
            playerIds = listOf(me.id),
            playerNames = playerNames,
            lastHeartbeats = mapOf(me.id to nowMs),
            stateJson = initialStateJson,
            stateVersion = 1L,
            updatedAtMs = nowMs
        )
    }

    suspend fun joinMiniGameRoomByCode(code: String, expectedGameType: String, me: UserProfile): GameRoomDto {
        val clean = code.trim().uppercase()
        if (clean.length < 4) throw IllegalStateException("أدخل كود غرفة صحيح")
        val snap = db.collection("game_rooms")
            .whereEqualTo("code", clean)
            .limit(3)
            .get()
            .await()
        val doc = snap.documents.firstOrNull { d -> (d.getString("status") ?: "WAITING") != "FINISHED" }
            ?: snap.documents.firstOrNull()
            ?: throw IllegalStateException("لم يتم العثور على غرفة بهذا الكود")

        val docRef = doc.reference
        return db.runTransaction { tx ->
            val freshSnap = tx.get(docRef)
            if (!freshSnap.exists()) throw IllegalStateException("انتهت هذه الغرفة ولم تعد متاحة")
            val room = mapGameRoom(freshSnap.id, freshSnap.data ?: emptyMap())
            if (!room.gameType.equals(expectedGameType, ignoreCase = true)) {
                throw IllegalStateException("هذا الكود مخصص للعبة أخرى (${room.gameType})")
            }
            if (room.status == "FINISHED") {
                throw IllegalStateException("هذه المباراة انتهت بالفعل ولا يمكن الدخول إليها")
            }
            val nowMs = System.currentTimeMillis()
            if (me.id in room.playerIds) {
                tx.update(docRef, mapOf("lastHeartbeats.${me.id}" to nowMs, "updatedAtMs" to nowMs))
                return@runTransaction room.copy(
                    lastHeartbeats = room.lastHeartbeats + (me.id to nowMs),
                    updatedAtMs = nowMs
                )
            }
            if (room.playerIds.size >= room.maxPlayers) {
                throw IllegalStateException("الغرفة ممتلئة حالياً")
            }
            val nextIds = room.playerIds + me.id
            val nextNames = room.playerNames.toMutableMap().apply { put(me.id, me.displayName) }
            val nextHb = room.lastHeartbeats.toMutableMap().apply { put(me.id, nowMs) }
            val nextStatus = if (nextIds.size >= room.maxPlayers) "PLAYING" else if (nextIds.size >= 2) "PLAYING" else room.status
            tx.update(
                docRef,
                mapOf(
                    "playerIds" to nextIds,
                    "playerNames" to nextNames,
                    "lastHeartbeats" to nextHb,
                    "status" to nextStatus,
                    "updatedAtMs" to nowMs
                )
            )
            room.copy(
                playerIds = nextIds,
                playerNames = nextNames,
                lastHeartbeats = nextHb,
                status = nextStatus,
                updatedAtMs = nowMs
            )
        }.await()
    }

    suspend fun findOrCreateRandomMiniGameRoom(
        gameType: String,
        maxPlayers: Int,
        initialStateJson: String,
        me: UserProfile
    ): GameRoomDto {
        val snap = db.collection("game_rooms")
            .whereEqualTo("gameType", gameType.uppercase())
            .whereEqualTo("visibility", "PUBLIC")
            .whereEqualTo("status", "WAITING")
            .limit(12)
            .get()
            .await()
        val cutoffMs = System.currentTimeMillis() - 30 * 60_000L // Ignore stale abandoned waiting lobbies older than 30 min
        val candidates = snap.documents.filter { d ->
            val r = mapGameRoom(d.id, d.data ?: emptyMap())
            r.playerIds.size < r.maxPlayers &&
                r.maxPlayers == maxPlayers.coerceIn(2, 4) &&
                me.id !in r.playerIds &&
                r.updatedAtMs >= cutoffMs
        }
        for (openDoc in candidates) {
            val joined = runCatching {
                db.runTransaction { tx ->
                    val fresh = tx.get(openDoc.reference)
                    if (!fresh.exists()) return@runTransaction null
                    val room = mapGameRoom(fresh.id, fresh.data ?: emptyMap())
                    if (room.status != "WAITING" || room.playerIds.size >= room.maxPlayers || me.id in room.playerIds) {
                        return@runTransaction null
                    }
                    val nowMs = System.currentTimeMillis()
                    val nextIds = room.playerIds + me.id
                    val nextNames = room.playerNames.toMutableMap().apply { put(me.id, me.displayName) }
                    val nextHb = room.lastHeartbeats.toMutableMap().apply { put(me.id, nowMs) }
                    val nextStatus = if (nextIds.size >= 2) "PLAYING" else "WAITING"
                    tx.update(
                        openDoc.reference,
                        mapOf(
                            "playerIds" to nextIds,
                            "playerNames" to nextNames,
                            "lastHeartbeats" to nextHb,
                            "status" to nextStatus,
                            "updatedAtMs" to nowMs
                        )
                    )
                    room.copy(
                        playerIds = nextIds,
                        playerNames = nextNames,
                        lastHeartbeats = nextHb,
                        status = nextStatus,
                        updatedAtMs = nowMs
                    )
                }.await()
            }.getOrNull()
            if (joined != null) return joined
        }
        return createMiniGameRoom(gameType, "PUBLIC", maxPlayers, initialStateJson, me)
    }

    /**
     * Extracts canonical `(roundNumber, sequenceNumber)` from any Domino / Ludo / Billiards state JSON
     * so Firestore transactions reject stale/conflicting concurrent writes automatically!
     */
    private fun extractMonotonicOrder(gameType: String, stateJson: String): Pair<Int, Int>? = when (gameType.uppercase()) {
        "DOMINO" -> com.tahaddi.aloqool.data.local.DominoEngine.fromJson(stateJson)?.let { it.roundNumber to it.turnSeq }
        "LUDO" -> com.tahaddi.aloqool.data.local.LudoEngine.fromJson(stateJson)?.let { 1 to it.turnSeq }
        "BILLIARDS" -> com.tahaddi.aloqool.data.local.BilliardsPhysicsEngine.fromJson(stateJson)?.let { 1 to it.shotSeq }
        else -> null
    }

    /**
     * Atomic Conflict-Safe Mini-Game State Commit via Firestore Transaction:
     * - Prevents concurrent players or reconnecting phones from overwriting newer moves!
     * - Blocks writes to already FINISHED rooms unless `allowRematchReset == true`.
     * - On conflict, returns the authoritative latest server `GameRoomDto` so the caller resyncs immediately!
     */
    suspend fun updateMiniGameRoomState(
        roomId: String,
        stateJson: String,
        status: String? = null,
        winnerId: String? = null,
        allowRematchReset: Boolean = false
    ): MiniGameStateWriteResult {
        val docRef = db.collection("game_rooms").document(roomId)
        val uid = currentUid()
        return db.runTransaction { tx ->
            val snap = tx.get(docRef)
            if (!snap.exists()) {
                return@runTransaction MiniGameStateWriteResult(
                    accepted = false,
                    authoritativeRoom = null,
                    conflictReason = "الغرفة لم تعد موجودة على السيرفر"
                )
            }
            val current = mapGameRoom(snap.id, snap.data ?: emptyMap())
            if (uid != null && uid !in current.playerIds) {
                return@runTransaction MiniGameStateWriteResult(
                    accepted = false,
                    authoritativeRoom = current,
                    conflictReason = "أنت لست ضمن لاعبي هذه الغرفة"
                )
            }
            if (current.status == "FINISHED" && !allowRematchReset) {
                return@runTransaction MiniGameStateWriteResult(
                    accepted = false,
                    authoritativeRoom = current,
                    conflictReason = "المباراة انتهت بالفعل على السيرفر"
                )
            }

            if (!allowRematchReset) {
                val curOrd = extractMonotonicOrder(current.gameType, current.stateJson)
                val incOrd = extractMonotonicOrder(current.gameType, stateJson)
                if (curOrd != null && incOrd != null) {
                    val isStale = incOrd.first < curOrd.first ||
                        (incOrd.first == curOrd.first && incOrd.second < curOrd.second)
                    if (isStale) {
                        return@runTransaction MiniGameStateWriteResult(
                            accepted = false,
                            authoritativeRoom = current,
                            conflictReason = "تم رفض حركة قديمة (محلي ${incOrd.first}:${incOrd.second} مقابل السيرفر ${curOrd.first}:${curOrd.second})"
                        )
                    }
                }
            }

            val nowMs = System.currentTimeMillis()
            val nextVersion = current.stateVersion + 1L
            val updates = mutableMapOf<String, Any?>(
                "stateJson" to stateJson,
                "stateVersion" to nextVersion,
                "updatedAtMs" to nowMs
            )
            if (status != null) updates["status"] = status
            if (winnerId != null) updates["winnerId"] = winnerId
            else if (allowRematchReset) updates["winnerId"] = null
            if (uid != null) updates["lastHeartbeats.$uid"] = nowMs

            tx.update(docRef, updates)
            MiniGameStateWriteResult(
                accepted = true,
                authoritativeRoom = current.copy(
                    stateJson = stateJson,
                    stateVersion = nextVersion,
                    status = status ?: current.status,
                    winnerId = if (allowRematchReset && winnerId == null) null else (winnerId ?: current.winnerId),
                    updatedAtMs = nowMs
                )
            )
        }.await()
    }

    /**
     * Server-First Active Match Discovery:
     * Recovers a player's active DOMINO / LUDO / BILLIARDS room directly from Firestore even if local
     * SharedPreferences were cleared, migrated from v11, or the user switched phones!
     */
    suspend fun findMyActiveMiniGameRoom(gameType: String, uid: String): GameRoomDto? = runCatching {
        com.tahaddi.aloqool.service.PerformanceMonitor.recordFirestoreRead()
        val snap = db.collection("game_rooms")
            .whereArrayContains("playerIds", uid)
            .limit(15)
            .get()
            .await()
        val cutoffMs = System.currentTimeMillis() - 24L * 60 * 60_000L
        snap.documents
            .map { mapGameRoom(it.id, it.data ?: emptyMap()) }
            .filter {
                it.gameType.equals(gameType, ignoreCase = true) &&
                    it.status != "FINISHED" &&
                    it.updatedAtMs >= cutoffMs
            }
            .maxByOrNull { it.updatedAtMs }
    }.getOrNull()

    fun observeMiniGameRoom(roomId: String, onUpdate: (GameRoomDto?) -> Unit): ListenerRegistration {
        return db.collection("game_rooms").document(roomId).addSnapshotListener { snap, err ->
            if (err != null) {
                com.tahaddi.aloqool.service.GlobalGameHealthEngine.recordEvent(
                    severity = "WARNING",
                    category = "NETWORK_DISCONNECT",
                    matchId = roomId,
                    reason = "انقطع بث مزامنة الغرفة مؤقتاً: ${err.message}",
                    recoveryAction = "استمرار المراقبة التلقائية لإعادة استلام آخر حالة من السيرفر"
                )
                return@addSnapshotListener
            }
            if (snap == null || !snap.exists()) onUpdate(null)
            else onUpdate(mapGameRoom(snap.id, snap.data ?: emptyMap()))
        }
    }

    suspend fun sendMiniGameChat(
        roomId: String,
        me: UserProfile,
        text: String,
        replyTo: RoomChatMessage? = null,
        stickerId: String? = null
    ) {
        val clean = text.trim()
        if (clean.isEmpty() && stickerId.isNullOrBlank()) return
        db.collection("game_rooms").document(roomId).collection("messages").add(
            mapOf(
                "userId" to me.id,
                "displayName" to me.displayName,
                "message" to clean.ifBlank { "[ملصق]" }.take(350),
                "replyToId" to replyTo?.id,
                "replyToName" to replyTo?.displayName,
                "replyToText" to replyTo?.message?.take(80),
                "stickerId" to stickerId,
                "likedBy" to emptyList<String>(),
                "heartedBy" to emptyList<String>(),
                "createdAt" to nowIso()
            )
        ).await()
    }

    suspend fun toggleMiniGameChatReaction(roomId: String, messageId: String, field: String, add: Boolean) {
        val uid = currentUid() ?: return
        val op = if (add) com.google.firebase.firestore.FieldValue.arrayUnion(uid)
        else com.google.firebase.firestore.FieldValue.arrayRemove(uid)
        db.collection("game_rooms").document(roomId).collection("messages").document(messageId)
            .update(field, op)
            .await()
    }

    fun observeMiniGameChat(roomId: String, onUpdate: (List<RoomChatMessage>) -> Unit): ListenerRegistration {
        return db.collection("game_rooms").document(roomId).collection("messages")
            .orderBy("createdAt")
            .limitToLast(60)
            .addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                @Suppress("UNCHECKED_CAST")
                val list = snap.documents.map { d ->
                    RoomChatMessage(
                        id = d.id,
                        userId = d.getString("userId").orEmpty(),
                        displayName = d.getString("displayName").orEmpty(),
                        message = d.getString("message").orEmpty(),
                        createdAt = d.getString("createdAt").orEmpty(),
                        replyToId = d.getString("replyToId"),
                        replyToName = d.getString("replyToName"),
                        replyToText = d.getString("replyToText"),
                        stickerId = d.getString("stickerId"),
                        likedBy = (d.get("likedBy") as? List<String>).orEmpty(),
                        heartedBy = (d.get("heartedBy") as? List<String>).orEmpty()
                    )
                }
                onUpdate(list)
            }
    }

    @Suppress("UNCHECKED_CAST")
    private fun mapGameRoom(id: String, d: Map<String, Any?>): GameRoomDto {
        val rawNames = (d["playerNames"] as? Map<String, Any?>).orEmpty()
        val rawHb = (d["lastHeartbeats"] as? Map<String, Any?>).orEmpty()
        return GameRoomDto(
            id = id,
            code = d["code"] as? String ?: "",
            gameType = d["gameType"] as? String ?: "DOMINO",
            visibility = d["visibility"] as? String ?: "PRIVATE",
            status = d["status"] as? String ?: "WAITING",
            hostId = d["hostId"] as? String ?: "",
            hostName = d["hostName"] as? String ?: "",
            maxPlayers = (d["maxPlayers"] as? Number)?.toInt() ?: 2,
            playerIds = (d["playerIds"] as? List<String>).orEmpty(),
            playerNames = rawNames.mapValues { it.value?.toString().orEmpty() },
            lastHeartbeats = rawHb.mapValues { (it.value as? Number)?.toLong() ?: 0L },
            stateJson = d["stateJson"] as? String ?: "",
            stateVersion = (d["stateVersion"] as? Number)?.toLong() ?: 0L,
            winnerId = d["winnerId"] as? String,
            updatedAtMs = (d["updatedAtMs"] as? Number)?.toLong() ?: 0L
        )
    }

    suspend fun getMiniGameRoomById(roomId: String): GameRoomDto? {
        com.tahaddi.aloqool.service.PerformanceMonitor.recordFirestoreRead()
        val snap = db.collection("game_rooms").document(roomId).get().await()
        return if (snap.exists()) mapGameRoom(snap.id, snap.data ?: emptyMap()) else null
    }

    suspend fun pingMiniGameRoomHeartbeat(roomId: String) {
        val uid = currentUid() ?: return
        runCatching {
            db.collection("game_rooms").document(roomId)
                .update("lastHeartbeats.$uid", System.currentTimeMillis())
                .await()
        }
    }

    // --- GLOBAL GAME HEALTH ENGINE: Cloud Crash & Stability Telemetry (`system_health_events`) ---
    suspend fun uploadSystemHealthEvent(event: com.tahaddi.aloqool.service.HealthEventRecord) {
        val uid = currentUid() ?: return
        val doc = hashMapOf<String, Any?>(
            "id" to event.id,
            "timestampMs" to event.timestampMs,
            "severity" to event.severity,
            "category" to event.category,
            "screen" to event.screen,
            "gameType" to event.gameType,
            "matchId" to event.matchId,
            "userId" to uid,
            "userName" to event.userName,
            "appVersion" to event.appVersion,
            "appVersionCode" to event.appVersionCode,
            "reason" to event.reason.take(450),
            "technicalDetails" to event.technicalDetails.take(650),
            "recoveryAction" to event.recoveryAction.take(300),
            "usedHeapMb" to event.usedHeapMb,
            "maxHeapMb" to event.maxHeapMb,
            "networkState" to event.networkState,
            "latencyMs" to event.latencyMs
        )
        db.collection("system_health_events").document(event.id).set(doc).await()
    }

    suspend fun adminListSystemHealthEvents(limit: Long = 100L): List<com.tahaddi.aloqool.service.HealthEventRecord> = runCatching {
        com.tahaddi.aloqool.service.PerformanceMonitor.recordFirestoreRead(limit)
        val snap = db.collection("system_health_events")
            .orderBy("timestampMs", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(limit)
            .get()
            .await()
        snap.documents.map { d ->
            com.tahaddi.aloqool.service.HealthEventRecord(
                id = d.id,
                timestampMs = (d.get("timestampMs") as? Number)?.toLong() ?: 0L,
                severity = d.getString("severity") ?: "ERROR",
                category = d.getString("category") ?: "ENGINE_ERROR",
                screen = d.getString("screen") ?: "unknown",
                gameType = d.getString("gameType") ?: "SYSTEM",
                matchId = d.getString("matchId").orEmpty(),
                userId = d.getString("userId").orEmpty(),
                userName = d.getString("userName").orEmpty(),
                appVersion = d.getString("appVersion").orEmpty(),
                appVersionCode = (d.get("appVersionCode") as? Number)?.toInt() ?: 0,
                reason = d.getString("reason").orEmpty(),
                technicalDetails = d.getString("technicalDetails").orEmpty(),
                recoveryAction = d.getString("recoveryAction").orEmpty(),
                usedHeapMb = (d.get("usedHeapMb") as? Number)?.toInt() ?: 0,
                maxHeapMb = (d.get("maxHeapMb") as? Number)?.toInt() ?: 0,
                networkState = d.getString("networkState") ?: "ONLINE",
                latencyMs = (d.get("latencyMs") as? Number)?.toLong() ?: 0L,
                syncedToCloud = true
            )
        }
    }.getOrDefault(emptyList())

    suspend fun adminClearSystemHealthEvents() {
        val snap = db.collection("system_health_events").limit(100).get().await()
        if (snap.isEmpty) return
        val batch = db.batch()
        snap.documents.forEach { batch.delete(it.reference) }
        batch.commit().await()
    }

    suspend fun sendMiniGameInvite(room: GameRoomDto, friendUserId: String, me: UserProfile) {
        val gameAr = when (room.gameType.uppercase()) {
            "DOMINO" -> "الدومنة"
            "LUDO" -> "اللودو"
            "BILLIARDS" -> "البليارد 8-Ball"
            else -> room.gameType
        }
        val nowMs = System.currentTimeMillis()
        db.collection("challenges").add(
            mapOf(
                "senderId" to me.id,
                "senderName" to me.displayName,
                "receiverId" to friendUserId,
                "status" to "PENDING",
                "categoryId" to "mini_game_${room.gameType.lowercase()}",
                "difficulty" to room.code,
                "roomId" to room.id,
                "roundsPerPlayer" to room.maxPlayers,
                "timeLimitSeconds" to 30,
                "createdAt" to nowIso(),
                "createdAtMs" to nowMs
            )
        ).await()
        pushNotification(
            friendUserId,
            "MINI_GAME_INVITE",
            "دعوة للعب $gameAr مع صديق!",
            "$gameAr Invite!",
            "يدعوك ${me.displayName} للعب $gameAr الآن (كود الغرفة: ${room.code})",
            "${me.displayName} invited you to play ${room.gameType} (Code: ${room.code})"
        )
    }

    suspend fun respondMiniGameInvite(inviteId: String, accept: Boolean) {
        db.collection("challenges").document(inviteId).update(
            "status", if (accept) "ACCEPTED" else "REJECTED"
        ).await()
    }

    fun observeIncomingMiniGameInvites(onInvite: (GameInviteDto?) -> Unit): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("challenges")
            .whereEqualTo("receiverId", uid)
            .whereEqualTo("status", "PENDING")
            .limit(10)
            .addSnapshotListener { snap, _ ->
                com.tahaddi.aloqool.service.PerformanceMonitor.recordFirestoreRead((snap?.size() ?: 1).toLong())
                val latest = snap?.documents
                    ?.filter { (it.getString("categoryId") ?: "").startsWith("mini_game_") }
                    ?.map { d ->
                        val gt = (d.getString("categoryId") ?: "").removePrefix("mini_game_").uppercase()
                        GameInviteDto(
                            id = d.id,
                            gameType = gt,
                            roomId = d.getString("roomId").orEmpty(),
                            roomCode = d.getString("difficulty").orEmpty(),
                            senderId = d.getString("senderId").orEmpty(),
                            senderName = d.getString("senderName").orEmpty(),
                            receiverId = uid,
                            status = "PENDING",
                            createdAtMs = (d.get("createdAtMs") as? Number)?.toLong() ?: 0L
                        )
                    }
                    ?.maxByOrNull { it.createdAtMs }
                onInvite(latest)
            }
    }

    // =========================================================================
    // v11.0.0 — Dedicated 1-on-1 Private Voice Calls (`direct_calls/{callId}`),
    // Verification Management, Privacy/Server Preferences, & FCM Token Sync
    // =========================================================================

    private fun mapDirectCall(id: String, d: Map<String, Any?>): DirectCallDto = DirectCallDto(
        id = id,
        callerId = d["callerId"] as? String ?: "",
        callerName = d["callerName"] as? String ?: "مستخدم",
        callerPhotoUrl = d["callerPhotoUrl"] as? String,
        calleeId = d["calleeId"] as? String ?: "",
        calleeName = d["calleeName"] as? String ?: "صديق",
        calleePhotoUrl = d["calleePhotoUrl"] as? String,
        status = d["status"] as? String ?: "RINGING",
        createdAtMs = (d["createdAtMs"] as? Number)?.toLong() ?: 0L,
        acceptedAtMs = (d["acceptedAtMs"] as? Number)?.toLong() ?: 0L,
        endedAtMs = (d["endedAtMs"] as? Number)?.toLong() ?: 0L
    )

    suspend fun startDirectCall(peer: PlayerSummary, me: UserProfile): DirectCallDto {
        val nowMs = System.currentTimeMillis()
        val ref = db.collection("direct_calls").document()
        val payload = mapOf(
            "callerId" to me.id,
            "callerName" to me.displayName,
            "callerPhotoUrl" to me.photoUrl,
            "calleeId" to peer.id,
            "calleeName" to peer.displayName,
            "calleePhotoUrl" to peer.photoUrl,
            "status" to "RINGING",
            "createdAtMs" to nowMs,
            "acceptedAtMs" to 0L,
            "endedAtMs" to 0L
        )
        ref.set(payload).await()
        pushNotification(
            peer.id,
            "INCOMING_CALL",
            "مكالمة صوتية واردة من ${me.displayName}",
            "Incoming call from ${me.displayName}",
            "اضغط للرد على المكالمة الصوتية الآن",
            "Tap to answer voice call"
        )
        return mapDirectCall(ref.id, payload)
    }

    suspend fun updateDirectCallStatus(callId: String, status: String) {
        val nowMs = System.currentTimeMillis()
        val updates = mutableMapOf<String, Any>("status" to status)
        if (status == "ACCEPTED") updates["acceptedAtMs"] = nowMs
        if (status in setOf("ENDED", "REJECTED", "MISSED")) updates["endedAtMs"] = nowMs
        runCatching { db.collection("direct_calls").document(callId).update(updates).await() }
    }

    fun observeIncomingDirectCalls(onCall: (DirectCallDto?) -> Unit): ListenerRegistration? {
        val uid = currentUid() ?: return null
        return db.collection("direct_calls")
            .whereEqualTo("calleeId", uid)
            .whereEqualTo("status", "RINGING")
            .limit(5)
            .addSnapshotListener { snap, _ ->
                val cutoff = System.currentTimeMillis() - 60_000L
                val active = snap?.documents
                    ?.map { mapDirectCall(it.id, it.data ?: emptyMap()) }
                    ?.filter { it.createdAtMs >= cutoff }
                    ?.maxByOrNull { it.createdAtMs }
                onCall(active)
            }
    }

    fun observeDirectCallById(callId: String, onUpdate: (DirectCallDto?) -> Unit): ListenerRegistration {
        return db.collection("direct_calls").document(callId).addSnapshotListener { snap, _ ->
            if (snap == null || !snap.exists()) onUpdate(null)
            else onUpdate(mapDirectCall(snap.id, snap.data ?: emptyMap()))
        }
    }

    fun sendDirectCallSignal(callId: String, targetUid: String, type: String, payload: org.json.JSONObject) {
        val fromUid = currentUid() ?: return
        db.collection("direct_calls").document(callId).collection("signals").add(
            mapOf(
                "from" to fromUid,
                "to" to targetUid,
                "type" to type,
                "payload" to payload.toString(),
                "createdAtMs" to System.currentTimeMillis()
            )
        )
    }

    fun observeDirectCallSignals(
        callId: String,
        onSignal: (fromUid: String, type: String, payload: org.json.JSONObject) -> Unit
    ): ListenerRegistration? {
        val myUid = currentUid() ?: return null
        val seenIds = mutableSetOf<String>()
        return db.collection("direct_calls").document(callId).collection("signals")
            .whereEqualTo("to", myUid)
            .addSnapshotListener { snap, _ ->
                snap?.documentChanges?.forEach { ch ->
                    val doc = ch.document
                    if (seenIds.add(doc.id)) {
                        val from = doc.getString("from") ?: return@forEach
                        val type = doc.getString("type") ?: return@forEach
                        val raw = doc.getString("payload") ?: "{}"
                        runCatching { onSignal(from, type, org.json.JSONObject(raw)) }
                    }
                }
            }
    }

    suspend fun adminSetUserVerified(userId: String, verified: Boolean) {
        db.collection("users").document(userId).update(
            mapOf("isVerified" to verified, "updatedAt" to nowIso())
        ).await()
        adminLogAction(if (verified) "VERIFY_USER" else "UNVERIFY_USER", "uid=$userId")
    }

    suspend fun updatePrivacyAndServerPrefs(
        preferredServerRegion: String? = null,
        readReceiptsEnabled: Boolean? = null,
        showLastSeen: Boolean? = null
    ): UserProfile {
        val uid = currentUid() ?: throw IllegalStateException("Not signed in")
        val updates = mutableMapOf<String, Any>("updatedAt" to nowIso())
        if (!preferredServerRegion.isNullOrBlank()) updates["preferredServerRegion"] = preferredServerRegion.uppercase()
        if (readReceiptsEnabled != null) updates["readReceiptsEnabled"] = readReceiptsEnabled
        if (showLastSeen != null) updates["showLastSeen"] = showLastSeen
        db.collection("users").document(uid).update(updates).await()
        return fetchMe()
    }

    suspend fun pingMyLastSeen() {
        val uid = currentUid() ?: return
        runCatching {
            db.collection("users").document(uid)
                .set(mapOf("lastSeenMs" to System.currentTimeMillis()), SetOptions.merge())
                .await()
        }
    }

    suspend fun syncFcmTokenToFirestore(token: String) {
        val uid = currentUid() ?: return
        if (token.isBlank()) return
        runCatching {
            db.collection("users").document(uid)
                .set(mapOf("fcmToken" to token, "fcmUpdatedAtMs" to System.currentTimeMillis()), SetOptions.merge())
                .await()
        }
    }
}
