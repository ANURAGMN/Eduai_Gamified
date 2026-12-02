package com.ncert7.aitutorandlab.repository

import com.anurag.eduai.uikit.avatar.TutorConfig
import com.ncert7.aitutorandlab.BuildConfig
import com.ncert7.aitutorandlab.domain.avatar.TutorConfigMapper
import com.google.firebase.auth.FirebaseAuth
import com.ncert7.aitutorandlab.config.AppConfig
import com.ncert7.aitutorandlab.data.firebase.model.Streak
import com.ncert7.aitutorandlab.data.firebase.model.User
import com.ncert7.aitutorandlab.debug.DebugLogger
import com.ncert7.aitutorandlab.service.sync.FirestoreSyncUtils
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class FirebaseRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val authIndexCollection = firestore.collection("auth_index")
    private val usersCollection = firestore.collection("users")
    private val streakCollection = firestore.collection("streak")
    private val gardenCollection = firestore.collection("garden")
    private val gamificationCollection = firestore.collection("gamification")
    private val examPlansCollection = firestore.collection("exam_plans")
    private val questsCollection = firestore.collection("quests")
    private val friendCodesCollection = firestore.collection("friend_codes")
    private val friendsCollection = firestore.collection("friends")
    private val pdfNoteAnalyticsCollection = firestore.collection("pdf_note_analytics")

    suspend fun ensureAuthIndex(studentId: String): Boolean {
        val firebaseUid = FirebaseAuth.getInstance().currentUser?.uid ?: return false
        if (studentId.isBlank()) return false
        return try {
            authIndexCollection.document(firebaseUid).set(
                mapOf(
                    "studentId" to studentId,
                    "appName" to AppConfig.APP_NAME,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
            DebugLogger.debugLog("FirebaseRepository", "auth_index updated uid=$firebaseUid studentId=$studentId")
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "auth_index write failed: ${e.message}")
            false
        }
    }

    /**
     * Check if a user exists in Firestore by email (and optional Google subject id).
     * Tries direct document lookup first — legacy profiles are stored at users/{googleSubId}.
     * Migrates missing appName for pre-rebrand accounts.
     */
    suspend fun checkUserExists(email: String, studentId: String? = null): UserCheckResult {
        return try {
            if (email.isBlank()) {
                DebugLogger.errorLog("FirebaseRepository", "Cannot check user: email is empty")
                return UserCheckResult.Error(IllegalArgumentException("User email cannot be empty"))
            }

            if (!studentId.isNullOrBlank()) {
                val direct = usersCollection.document(studentId).get().await()
                if (direct.exists()) {
                    val user = direct.toObject(User::class.java)
                    if (user != null) {
                        DebugLogger.debugLog("FirebaseRepository", "User found by studentId: $studentId")
                        return UserCheckResult.Found(migrateAppNameIfNeeded(direct.reference, user))
                    }
                }
            }

            val query = usersCollection
                .whereEqualTo("email", email)
                .whereEqualTo("appName", AppConfig.APP_NAME)
                .get()
                .await()

            if (query.documents.isNotEmpty()) {
                val user = query.documents.first().toObject(User::class.java)
                if (user != null) {
                    DebugLogger.debugLog("FirebaseRepository", "User found for app: $email - ${AppConfig.APP_NAME}")
                    return UserCheckResult.Found(user)
                }
                return UserCheckResult.Error(Exception("Failed to parse user data"))
            }

            val emailQuery = usersCollection
                .whereEqualTo("email", email)
                .get()
                .await()

            if (emailQuery.documents.isNotEmpty()) {
                val existingDoc = emailQuery.documents.first()
                val user = existingDoc.toObject(User::class.java)
                if (user != null) {
                    if (user.appName.isBlank() || user.appName == AppConfig.APP_NAME) {
                        DebugLogger.debugLog(
                            "FirebaseRepository",
                            "Found legacy user without appName for email: $email, migrating"
                        )
                        return UserCheckResult.Found(migrateAppNameIfNeeded(existingDoc.reference, user))
                    }
                    DebugLogger.debugLog("FirebaseRepository", "User found with email but different app: $email")
                }
            }

            DebugLogger.debugLog("FirebaseRepository", "User not found: $email")
            UserCheckResult.NotFound
        } catch (e: FirebaseNetworkException) {
            DebugLogger.errorLog("FirebaseRepository", "Network error checking user: ${e.message}")
            UserCheckResult.Error(NetworkException("Network error. Please check your connection and try again.", e))
        } catch (e: FirebaseFirestoreException) {
            DebugLogger.errorLog("FirebaseRepository", "Firestore error checking user: ${e.message}")
            when {
                isQuotaExceeded(e) -> UserCheckResult.Error(
                    Exception("Service busy, try again shortly.")
                )
                isPermissionDenied(e) -> UserCheckResult.Error(
                    Exception("Sign-in blocked by server permissions. Please update the app or try again shortly.")
                )
                isNetworkError(e) -> UserCheckResult.Error(
                    NetworkException("Network error. Please check your connection and try again.", e)
                )
                else -> UserCheckResult.Error(e)
            }
        } catch (e: SocketTimeoutException) {
            DebugLogger.errorLog("FirebaseRepository", "Connection timeout checking user: ${e.message}")
            UserCheckResult.Error(NetworkException("Connection timeout. Please try again.", e))
        } catch (e: UnknownHostException) {
            DebugLogger.errorLog("FirebaseRepository", "No internet connection: ${e.message}")
            UserCheckResult.Error(NetworkException("No internet connection. Please check your network.", e))
        } catch (e: IOException) {
            DebugLogger.errorLog("FirebaseRepository", "I/O error checking user: ${e.message}")
            UserCheckResult.Error(NetworkException("Network error occurred. Please try again.", e))
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Unexpected error checking user: ${e.message}")
            UserCheckResult.Error(e)
        }
    }

    private suspend fun migrateAppNameIfNeeded(
        docRef: com.google.firebase.firestore.DocumentReference,
        user: User,
    ): User {
        if (user.appName.isNotBlank()) return user
        docRef.update("appName", AppConfig.APP_NAME).await()
        return user.copy(appName = AppConfig.APP_NAME)
    }

    /**
     * Writes the profile for a first-time registrant.
     * Returns [CreateUserResult.Created] only when a new `users/{id}` doc is written —
     * callers must fire GA4 `sign_up` on Created only (not on Updated / retry merges).
     */
    suspend fun createNewUser(user: User): CreateUserResult {
        return try {
            // Validate user ID is not empty
            if (user.id.isBlank()) {
                DebugLogger.errorLog("FirebaseRepository", "Cannot create user: User ID is empty")
                throw IllegalArgumentException("User ID cannot be empty")
            }

            val appName = AppConfig.APP_NAME
            DebugLogger.debugLog("FirebaseRepository", "Creating/updating user: email=${user.email}, app=$appName")

            val now = System.currentTimeMillis()
            val versionFields = mapOf(
                "appVersionName" to BuildConfig.VERSION_NAME,
                "appVersionCode" to BuildConfig.VERSION_CODE,
                "appVersionUpdatedAt" to now,
                "appVersionFirstSeenName" to BuildConfig.VERSION_NAME,
                "appVersionFirstSeenCode" to BuildConfig.VERSION_CODE,
            )
            val data = mapOf(
                "id" to user.id,
                "email" to user.email,
                "displayName" to user.displayName,
                "profilePictureUri" to user.profilePictureUri,
                "schoolName" to user.schoolName,
                "phoneNumber" to user.phoneNumber,
                "studentClass" to user.studentClass,
                "language" to user.language,
                "createdAt" to user.createdAt,
                "updatedAt" to user.lastLogin,
                "appName" to appName,
            ) + versionFields

            // Check if user already exists by email and appName
            val existingQuery = usersCollection
                .whereEqualTo("email", user.email)
                .whereEqualTo("appName", appName)
                .get()
                .await()

            if (existingQuery.documents.isNotEmpty()) {
                // Existing user: merge only — bare set would wipe onboarding/tutorConfig.
                // Do not overwrite first-seen; syncAppVersion stamps current version fields.
                val docId = existingQuery.documents.first().id
                val update = data - "appVersionFirstSeenName" - "appVersionFirstSeenCode"
                usersCollection.document(docId).set(update, SetOptions.merge()).await()
                DebugLogger.debugLog("FirebaseRepository", "User updated successfully: ${user.email} for app: $appName")
                CreateUserResult.Updated
            } else {
                // New user - use userId (Google ID) as document ID
                usersCollection.document(user.id).set(data).await()
                DebugLogger.debugLog("FirebaseRepository", "User created successfully: ${user.id} for app: $appName")
                CreateUserResult.Created
            }
        } catch (e: FirebaseNetworkException) {
            DebugLogger.errorLog("FirebaseRepository", "Network error creating user: ${e.message}")
            throw NetworkException("Network error. Please check your connection and try again.", e)
        } catch (e: FirebaseFirestoreException) {
            DebugLogger.errorLog("FirebaseRepository", "Firestore error creating user: ${e.message}")
            if (isNetworkError(e)) {
                throw NetworkException("Network error. Please check your connection and try again.", e)
            } else {
                throw e
            }
        } catch (e: SocketTimeoutException) {
            DebugLogger.errorLog("FirebaseRepository", "Connection timeout creating user: ${e.message}")
            throw NetworkException("Connection timeout. Please try again.", e)
        } catch (e: UnknownHostException) {
            DebugLogger.errorLog("FirebaseRepository", "No internet connection: ${e.message}")
            throw NetworkException("No internet connection. Please check your network.", e)
        } catch (e: IOException) {
            DebugLogger.errorLog("FirebaseRepository", "I/O error creating user: ${e.message}")
            throw NetworkException("Network error occurred. Please try again.", e)
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error creating user: ${e.message}")
            throw e
        }
    }

    /**
     * Merges current [BuildConfig] version onto `users/{userId}` for ops upgrade counts.
     * Sets first-seen fields only when missing. Never replaces the whole user doc.
     */
    suspend fun syncAppVersion(userId: String): Boolean {
        if (userId.isBlank()) return false
        return try {
            val docRef = usersCollection.document(userId)
            val snap = docRef.get().await()
            val now = System.currentTimeMillis()
            val payload = mutableMapOf<String, Any>(
                "appVersionName" to BuildConfig.VERSION_NAME,
                "appVersionCode" to BuildConfig.VERSION_CODE,
                "appVersionUpdatedAt" to now,
                "appName" to AppConfig.APP_NAME,
            )
            if (!snap.exists() || snap.get("appVersionFirstSeenCode") == null) {
                payload["appVersionFirstSeenName"] = BuildConfig.VERSION_NAME
                payload["appVersionFirstSeenCode"] = BuildConfig.VERSION_CODE
            }
            docRef.set(payload, SetOptions.merge()).await()
            DebugLogger.debugLog(
                "FirebaseRepository",
                "App version synced for $userId → ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            )
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "app version sync failed: ${e.message}")
            false
        }
    }

    suspend fun fetchTutorConfig(userId: String): TutorConfigMapper.RemoteTutorConfig? {
        if (userId.isBlank()) return null
        return try {
            val snapshot = usersCollection.document(userId).get().await()
            if (!snapshot.exists()) return null
            @Suppress("UNCHECKED_CAST")
            val raw = snapshot.get("tutorConfig") as? Map<String, Any> ?: return null
            TutorConfigMapper.fromFirestoreMap(raw)
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Tutor config fetch failed: ${e.message}")
            null
        }
    }

    suspend fun syncTutorConfig(
        userId: String,
        config: TutorConfig,
        presetId: String?,
        updatedAt: Long = System.currentTimeMillis(),
    ): Boolean {
        if (userId.isBlank()) return false
        return try {
            usersCollection.document(userId)
                .set(
                    mapOf("tutorConfig" to TutorConfigMapper.toFirestoreMap(config, presetId, updatedAt)),
                    com.google.firebase.firestore.SetOptions.merge(),
                )
                .await()
            DebugLogger.debugLog("FirebaseRepository", "Tutor config synced for $userId")
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Tutor config sync failed: ${e.message}")
            false
        }
    }

    /**
     * Persists first-run onboarding picks on `users/{userId}` so reinstall / new devices
     * can skip the intro and hydrate SharedPreferences (P1 §2).
     */
    suspend fun updateOnboardingPicks(
        userId: String,
        subject: String,
        chapter: String,
        world: String,
        picksApplied: Boolean = false,
        subjectId: String? = null,
        chapterId: String? = null,
        completedAt: Long = System.currentTimeMillis(),
    ): Boolean {
        if (userId.isBlank()) return false
        return try {
            val onboarding = mutableMapOf<String, Any>(
                "firstRunCompleted" to true,
                "subject" to subject,
                "chapter" to chapter,
                "world" to world,
                "picksApplied" to picksApplied,
                "completedAt" to completedAt,
            )
            if (!subjectId.isNullOrBlank()) onboarding["subjectId"] = subjectId
            if (!chapterId.isNullOrBlank()) onboarding["chapterId"] = chapterId
            usersCollection.document(userId)
                .set(
                    mapOf(
                        "appName" to AppConfig.APP_NAME,
                        "onboarding" to onboarding,
                    ),
                    SetOptions.merge(),
                )
                .await()
            DebugLogger.debugLog("FirebaseRepository", "Onboarding picks synced for $userId")
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Onboarding picks sync failed: ${e.message}")
            false
        }
    }

    /** Marks cloud onboarding picks as applied after home materializes subject/plan/theme. */
    suspend fun markOnboardingPicksApplied(
        userId: String,
        subjectId: String? = null,
        chapterId: String? = null,
    ): Boolean {
        if (userId.isBlank()) return false
        return try {
            val patch = mutableMapOf<String, Any>(
                "onboarding.picksApplied" to true,
                "appName" to AppConfig.APP_NAME,
            )
            if (!subjectId.isNullOrBlank()) patch["onboarding.subjectId"] = subjectId
            if (!chapterId.isNullOrBlank()) patch["onboarding.chapterId"] = chapterId
            usersCollection.document(userId).update(patch).await()
            true
        } catch (e: Exception) {
            // Nested field update can fail if onboarding map missing — fall back to merge.
            DebugLogger.warnLog("FirebaseRepository", "markOnboardingPicksApplied update failed: ${e.message}")
            try {
                val existing = getOnboardingPicks(userId)
                updateOnboardingPicks(
                    userId = userId,
                    subject = existing?.subject.orEmpty(),
                    chapter = existing?.chapter.orEmpty(),
                    world = existing?.world.orEmpty(),
                    picksApplied = true,
                    subjectId = subjectId ?: existing?.subjectId,
                    chapterId = chapterId ?: existing?.chapterId,
                    completedAt = existing?.completedAt ?: System.currentTimeMillis(),
                )
            } catch (e2: Exception) {
                DebugLogger.errorLog("FirebaseRepository", "markOnboardingPicksApplied failed: ${e2.message}")
                false
            }
        }
    }

    suspend fun getOnboardingPicks(userId: String): OnboardingPicks? {
        if (userId.isBlank()) return null
        return try {
            val snapshot = usersCollection.document(userId).get().await()
            if (!snapshot.exists()) return null
            @Suppress("UNCHECKED_CAST")
            val raw = snapshot.get("onboarding") as? Map<String, Any> ?: return null
            val completed = raw["firstRunCompleted"] as? Boolean ?: false
            if (!completed) return null
            OnboardingPicks(
                subject = raw["subject"] as? String ?: return null,
                chapter = raw["chapter"] as? String ?: "",
                world = raw["world"] as? String ?: "Garden",
                picksApplied = raw["picksApplied"] as? Boolean ?: false,
                subjectId = raw["subjectId"] as? String,
                chapterId = raw["chapterId"] as? String,
                completedAt = (raw["completedAt"] as? Number)?.toLong() ?: 0L,
            )
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Onboarding picks fetch failed: ${e.message}")
            null
        }
    }

    data class OnboardingPicks(
        val subject: String,
        val chapter: String,
        val world: String,
        val picksApplied: Boolean,
        val subjectId: String? = null,
        val chapterId: String? = null,
        val completedAt: Long = 0L,
    )

    suspend fun updateUserProfile(
        userId: String,
        name: String,
        phone: String,
        school: String,
        studentClass: Int,
        updatedAt: Long
    ): Boolean {
        return try {
            usersCollection.document(userId)
                .update(
                    mapOf(
                        "displayName" to name,
                        "phoneNumber" to phone,
                        "schoolName" to school,
                        "studentClass" to studentClass,
                        "updatedAt" to updatedAt
                    )
                )
                .await()
            DebugLogger.debugLog("FirebaseRepository", "User profile updated: $userId")
            true
        } catch (e: FirebaseNetworkException) {
            DebugLogger.errorLog("FirebaseRepository", "Network error updating profile: ${e.message}")
            throw NetworkException("Network error. Please check your connection and try again.", e)
        } catch (e: FirebaseFirestoreException) {
            DebugLogger.errorLog("FirebaseRepository", "Firestore error updating profile: ${e.message}")
            if (isNetworkError(e)) {
                throw NetworkException("Network error. Please check your connection and try again.", e)
            } else {
                throw e
            }
        } catch (e: SocketTimeoutException) {
            DebugLogger.errorLog("FirebaseRepository", "Connection timeout updating profile: ${e.message}")
            throw NetworkException("Connection timeout. Please try again.", e)
        } catch (e: UnknownHostException) {
            DebugLogger.errorLog("FirebaseRepository", "No internet connection: ${e.message}")
            throw NetworkException("No internet connection. Please check your network.", e)
        } catch (e: IOException) {
            DebugLogger.errorLog("FirebaseRepository", "I/O error updating profile: ${e.message}")
            throw NetworkException("Network error occurred. Please try again.", e)
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error updating profile: ${e.message}")
            throw e
        }
    }

    /**
     * Check if a Firestore exception is network-related
     */
    private fun isNetworkError(exception: FirebaseFirestoreException): Boolean {
        return when (exception.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> true
            else -> {
                val message = exception.message?.lowercase() ?: ""
                message.contains("network") ||
                        message.contains("timeout") ||
                        message.contains("connection") ||
                        message.contains("unavailable") ||
                        message.contains("quota")
            }
        }
    }

    private fun isPermissionDenied(exception: FirebaseFirestoreException): Boolean {
        return exception.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
    }

    private fun isQuotaExceeded(exception: FirebaseFirestoreException): Boolean {
        return exception.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ||
            exception.message?.contains("quota", ignoreCase = true) == true
    }


    suspend fun getStreak(userId: String): Streak? {
        return try {
            val studentAppDocId = "${AppConfig.APP_NAME}_$userId"
            val snapshot = streakCollection.document(studentAppDocId)
                .collection("data")
                .document("current")
                .get()
                .await()
            
            if (snapshot.exists()) {
                val streak = snapshot.toObject(Streak::class.java)
                DebugLogger.debugLog("FirebaseRepository", "Streak retrieved from $studentAppDocId: count=${streak?.streakCount}")
                streak
            } else {
                DebugLogger.debugLog("FirebaseRepository", "No streak found for user: $studentAppDocId")
                null
            }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting streak: ${e.message}")
            null
        }
    }

    suspend fun updateStreak(userId: String, streakCount: Int, lastStreakDate: Long): Boolean {
        return try {
            if (userId.isBlank()) {
                DebugLogger.errorLog("FirebaseRepository", "Cannot update streak: User ID is empty")
                return false
            }

            val studentAppDocId = "${AppConfig.APP_NAME}_$userId"
            val now = System.currentTimeMillis()
            val docRef = streakCollection.document(studentAppDocId)
                .collection("data")
                .document("current")

            val mergedCount = firestore.runTransaction { txn ->
                val snap = txn.get(docRef)
                val remoteCount = if (snap.exists()) (snap.getLong("streakCount") ?: 0L).toInt() else 0
                val remoteDate = if (snap.exists()) snap.getLong("lastStreakDate") ?: 0L else 0L
                val merged = com.ncert7.aitutorandlab.domain.gamification.StreakSyncPolicy.mergeCloudWrite(
                    incomingCount = streakCount,
                    incomingLastDate = lastStreakDate,
                    remoteCount = remoteCount,
                    remoteLastDate = remoteDate,
                    nowMs = now,
                )
                val payload = mapOf(
                    "userId" to userId,
                    "streakCount" to merged.streakCount,
                    "lastStreakDate" to merged.lastStreakDate,
                    "updatedAt" to now,
                    "appName" to AppConfig.APP_NAME,
                )
                txn.set(docRef, payload, SetOptions.merge())
                merged.streakCount
            }.await()

            DebugLogger.debugLog(
                "FirebaseRepository",
                "Streak updated for $studentAppDocId: incoming=$streakCount merged=$mergedCount",
            )
            true
        } catch (e: FirebaseNetworkException) {
            DebugLogger.errorLog("FirebaseRepository", "Network error updating streak: ${e.message}")
            false
        } catch (e: FirebaseFirestoreException) {
            DebugLogger.errorLog("FirebaseRepository", "Firestore error updating streak: ${e.message}")
            false
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error updating streak: ${e.message}")
            false
        }
    }

    // ---- Garden / space reward state (mirrors the streak path: garden/{appName_studentId}/...) ----

    suspend fun saveGardenState(
        userId: String,
        theme: String,
        route: String,
        steps: Int,
        preferredSlot: Int,
    ): Boolean {
        return try {
            if (userId.isBlank()) return false
            val docId = "${AppConfig.APP_NAME}_$userId"
            val data =
                mapOf(
                    "studentId" to userId,
                    "theme" to theme,
                    "route" to route,
                    "steps" to steps,
                    "preferredSlot" to preferredSlot,
                    "appName" to AppConfig.APP_NAME,
                    "updatedAt" to System.currentTimeMillis(),
                )
            gardenCollection.document(docId).collection("state").document("current").set(data).await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving garden state: ${e.message}")
            false
        }
    }

    suspend fun getGardenState(userId: String): Map<String, Any?>? {
        return try {
            if (userId.isBlank()) return null
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap =
                gardenCollection.document(docId).collection("state").document("current").get().await()
            if (snap.exists()) snap.data else null
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting garden state: ${e.message}")
            null
        }
    }

    /** Upserts each planted item under garden/{doc}/items/{itemId}. Idempotent (item id is stable). */
    suspend fun saveGardenItems(userId: String, items: List<Map<String, Any?>>): Boolean {
        return try {
            if (userId.isBlank() || items.isEmpty()) return true
            val docId = "${AppConfig.APP_NAME}_$userId"
            val col = gardenCollection.document(docId).collection("items")
            val batch = firestore.batch()
            items.forEach { item ->
                val id = item["id"] as? String ?: return@forEach
                batch.set(col.document(id), item)
            }
            batch.commit().await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving garden items: ${e.message}")
            false
        }
    }

    suspend fun getGardenItems(userId: String): List<Map<String, Any?>> {
        return try {
            if (userId.isBlank()) return emptyList()
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap = gardenCollection.document(docId).collection("items").get().await()
            snap.documents.mapNotNull { it.data }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting garden items: ${e.message}")
            emptyList()
        }
    }

    // ---- Gamification profile (balances are LWW; ledgers stay local/audit) ----

    suspend fun saveGamificationProfile(userId: String, data: Map<String, Any?>): Boolean {
        return try {
            if (userId.isBlank()) return false
            val docId = "${AppConfig.APP_NAME}_$userId"
            gamificationCollection.document(docId)
                .collection("profile")
                .document("current")
                .set(data, SetOptions.merge())
                .await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving gamification profile: ${e.message}")
            false
        }
    }

    suspend fun getGamificationProfile(userId: String): Map<String, Any?>? {
        return try {
            if (userId.isBlank()) return null
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap =
                gamificationCollection.document(docId)
                    .collection("profile")
                    .document("current")
                    .get()
                    .await()
            if (snap.exists()) snap.data else null
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting gamification profile: ${e.message}")
            null
        }
    }

    suspend fun saveExamPlan(
        userId: String,
        plan: Map<String, Any?>,
        days: List<Map<String, Any?>>,
    ): Boolean {
        return try {
            if (userId.isBlank()) return false
            val docId = "${AppConfig.APP_NAME}_$userId"
            val root = examPlansCollection.document(docId)
            root.collection("current").document("plan").set(plan, SetOptions.merge()).await()
            val daysCol = root.collection("days")
            val batch = firestore.batch()
            days.forEach { day ->
                val dayIndex = (day["dayIndex"] as? Number)?.toInt()?.toString() ?: return@forEach
                batch.set(daysCol.document(dayIndex), day, SetOptions.merge())
            }
            if (days.isNotEmpty()) batch.commit().await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving exam plan: ${e.message}")
            false
        }
    }

    suspend fun getExamPlan(userId: String): Map<String, Any?>? {
        return try {
            if (userId.isBlank()) return null
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap =
                examPlansCollection.document(docId)
                    .collection("current")
                    .document("plan")
                    .get()
                    .await()
            if (snap.exists()) snap.data else null
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting exam plan: ${e.message}")
            null
        }
    }

    suspend fun getExamPlanDays(userId: String): List<Map<String, Any?>> {
        return try {
            if (userId.isBlank()) return emptyList()
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap = examPlansCollection.document(docId).collection("days").get().await()
            snap.documents.mapNotNull { it.data }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting exam plan days: ${e.message}")
            emptyList()
        }
    }

    suspend fun saveQuestDaily(
        userId: String,
        questDate: String,
        data: Map<String, Any?>,
    ): Boolean {
        return try {
            if (userId.isBlank() || questDate.isBlank()) return false
            val docId = "${AppConfig.APP_NAME}_$userId"
            questsCollection.document(docId)
                .collection("daily")
                .document(questDate)
                .set(data, SetOptions.merge())
                .await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving quest daily: ${e.message}")
            false
        }
    }

    suspend fun getQuestDaily(userId: String, questDate: String): Map<String, Any?>? {
        return try {
            if (userId.isBlank() || questDate.isBlank()) return null
            val docId = "${AppConfig.APP_NAME}_$userId"
            val snap =
                questsCollection.document(docId)
                    .collection("daily")
                    .document(questDate)
                    .get()
                    .await()
            if (snap.exists()) snap.data else null
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error getting quest daily: ${e.message}")
            null
        }
    }
    suspend fun savePdfNoteAnalytics(
        userId: String,
        payload: Map<String, Any?>,
    ): Boolean {
        return try {
            if (userId.isBlank()) return false
            val docId = "${AppConfig.APP_NAME}_$userId"
            pdfNoteAnalyticsCollection
                .document(docId)
                .set(payload, SetOptions.merge())
                .await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Error saving PDF note analytics: ${e.message}")
            false
        }
    }

    data class RemoteFriendCode(
        val studentId: String,
        val displayName: String,
    )

    data class RemoteFriendConnection(
        val studentId: String,
        val friendStudentId: String,
        val displayName: String,
        val status: String,
        val updatedAt: Long,
    )

    data class RemoteFriendFeedItem(
        val ownerStudentId: String,
        val fromStudentId: String,
        val fromDisplayName: String,
        val eventType: String,
        val message: String,
        val eventKey: String,
        val cheers: Int,
        val createdAt: Long,
    )

    private fun friendDoc(studentId: String) =
        friendsCollection.document(FirestoreSyncUtils.studentAppDocId(studentId))

    suspend fun registerFriendCode(code: String, studentId: String, displayName: String): Boolean {
        if (code.isBlank() || studentId.isBlank()) return false
        return try {
            friendCodesCollection.document(code.uppercase()).set(
                mapOf(
                    "studentId" to studentId,
                    "appName" to AppConfig.APP_NAME,
                    "updatedAt" to System.currentTimeMillis(),
                ),
            ).await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to register friend code: ${e.message}")
            false
        }
    }

    suspend fun lookupFriendCode(code: String): RemoteFriendCode? {
        if (code.isBlank()) return null
        return try {
            val snapshot = friendCodesCollection.document(code.uppercase()).get().await()
            if (!snapshot.exists()) return null
            val appName = snapshot.getString("appName").orEmpty()
            if (appName != AppConfig.APP_NAME) return null
            RemoteFriendCode(
                studentId = snapshot.getString("studentId").orEmpty(),
                displayName = "",
            ).takeIf { it.studentId.isNotBlank() }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Friend code lookup failed: ${e.message}")
            null
        }
    }

    suspend fun fetchUserDisplayName(userId: String): String? {
        if (userId.isBlank()) return null
        return try {
            val snapshot = usersCollection.document(userId).get().await()
            if (!snapshot.exists()) return null
            snapshot.getString("displayName")?.trim()?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to fetch user display name: ${e.message}")
            null
        }
    }

    suspend fun fetchFriendCodeDisplayName(studentId: String): String? {
        if (studentId.isBlank()) return null
        return try {
            val snapshot =
                friendCodesCollection
                    .whereEqualTo("studentId", studentId)
                    .whereEqualTo("appName", AppConfig.APP_NAME)
                    .limit(1)
                    .get()
                    .await()
            snapshot.documents.firstOrNull()?.getString("displayName")?.trim()?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to fetch friend-code display name: ${e.message}")
            null
        }
    }

    suspend fun upsertFriendConnection(
        ownerStudentId: String,
        friendStudentId: String,
        displayName: String,
    ): Boolean {
        if (ownerStudentId.isBlank() || friendStudentId.isBlank()) return false
        return try {
            friendDoc(ownerStudentId)
                .collection("connections")
                .document(friendStudentId)
                .set(
                    mapOf(
                        "studentId" to ownerStudentId,
                        "friendStudentId" to friendStudentId,
                        "displayName" to displayName,
                        "status" to "ACCEPTED",
                        "appName" to AppConfig.APP_NAME,
                        "updatedAt" to System.currentTimeMillis(),
                    ),
                ).await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to upsert friend connection: ${e.message}")
            false
        }
    }

    suspend fun publishFriendFeedItem(
        ownerStudentId: String,
        fromStudentId: String,
        fromDisplayName: String,
        eventType: String,
        message: String,
        eventKey: String,
        createdAt: Long = System.currentTimeMillis(),
    ): Boolean {
        if (ownerStudentId.isBlank() || eventKey.isBlank()) return false
        return try {
            friendDoc(ownerStudentId)
                .collection("feed")
                .document(eventKey)
                .set(
                    mapOf(
                        "ownerStudentId" to ownerStudentId,
                        "fromStudentId" to fromStudentId,
                        "fromDisplayName" to fromDisplayName,
                        "eventType" to eventType,
                        "message" to message,
                        "eventKey" to eventKey,
                        "cheers" to 0,
                        "createdAt" to createdAt,
                        "appName" to AppConfig.APP_NAME,
                    ),
                ).await()
            true
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to publish friend feed item: ${e.message}")
            false
        }
    }

    suspend fun fetchFriendConnections(ownerStudentId: String): List<RemoteFriendConnection> {
        if (ownerStudentId.isBlank()) return emptyList()
        return try {
            val snapshot =
                friendDoc(ownerStudentId)
                    .collection("connections")
                    .get()
                    .await()
            snapshot.documents.mapNotNull { doc ->
                val studentId = doc.getString("studentId").orEmpty()
                val friendStudentId = doc.getString("friendStudentId").orEmpty()
                if (studentId.isBlank() || friendStudentId.isBlank()) return@mapNotNull null
                RemoteFriendConnection(
                    studentId = studentId,
                    friendStudentId = friendStudentId,
                    displayName = doc.getString("displayName").orEmpty(),
                    status = doc.getString("status") ?: "ACCEPTED",
                    updatedAt = doc.getLong("updatedAt") ?: 0L,
                )
            }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to fetch friend connections: ${e.message}")
            emptyList()
        }
    }

    suspend fun fetchFriendFeed(ownerStudentId: String, limit: Int = 20): List<RemoteFriendFeedItem> {
        if (ownerStudentId.isBlank()) return emptyList()
        return try {
            val snapshot =
                friendDoc(ownerStudentId)
                    .collection("feed")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(limit.toLong())
                    .get()
                    .await()
            snapshot.documents.mapNotNull { doc ->
                val ownerId = doc.getString("ownerStudentId").orEmpty()
                val eventKey = doc.getString("eventKey").orEmpty()
                if (ownerId.isBlank() || eventKey.isBlank()) return@mapNotNull null
                RemoteFriendFeedItem(
                    ownerStudentId = ownerId,
                    fromStudentId = doc.getString("fromStudentId").orEmpty(),
                    fromDisplayName = doc.getString("fromDisplayName").orEmpty(),
                    eventType = doc.getString("eventType").orEmpty(),
                    message = doc.getString("message").orEmpty(),
                    eventKey = eventKey,
                    cheers = doc.getLong("cheers")?.toInt() ?: 0,
                    createdAt = doc.getLong("createdAt") ?: 0L,
                )
            }
        } catch (e: Exception) {
            DebugLogger.errorLog("FirebaseRepository", "Failed to fetch friend feed: ${e.message}")
            emptyList()
        }
    }

}

/**
 * Result type for user existence check
 */
sealed class UserCheckResult {
    data class Found(val user: User) : UserCheckResult()
    object NotFound : UserCheckResult()
    data class Error(val exception: Throwable) : UserCheckResult()
}

/** Outcome of [FirebaseRepository.createNewUser] — use Created to gate GA4 `sign_up`. */
sealed class CreateUserResult {
    data object Created : CreateUserResult()
    data object Updated : CreateUserResult()
}

/**
 * Custom exception for network-related errors
 */
class NetworkException(message: String, cause: Throwable? = null) : Exception(message, cause)
