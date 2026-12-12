package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.ai.ApiTestResult
import com.example.data.ai.GeminiService
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppPublicConfig
import com.example.data.model.CharacterMode
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.MessageRole
import com.example.data.model.ModelSource
import com.example.data.model.PrivateApiSetting
import com.example.data.model.SanamLanguage
import com.example.data.model.UserProfile
import com.example.data.security.EncryptedApiKeyVault
import com.example.data.security.StoredLocalApiConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "SanamRepository"

class SanamRepository(
    private val db: FirebaseFirestore,
    private val vault: EncryptedApiKeyVault,
    val geminiService: GeminiService,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        vault = EncryptedApiKeyVault(context.applicationContext),
        geminiService = GeminiService()
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing cloud data.")
    }

    // --- USER PROFILE ---
    suspend fun ensureUserProfile(firebaseUser: FirebaseUser): Result<Unit> {
        val uid = firebaseUser.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val safeName = firebaseUser.displayName?.trim().takeIf { !it.isNullOrBlank() }
                ?: firebaseUser.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "SANAM User"
            val safeEmail = firebaseUser.email.orEmpty().take(160)
            val safePhoto = firebaseUser.photoUrl?.toString()?.take(600)

            if (!existing.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName.take(100),
                    "email" to safeEmail,
                    "preferredLanguage" to SanamLanguage.ENGLISH.name,
                    "voiceEnabled" to true,
                    "speechRate" to 1.0,
                    "aiCharacterMode" to CharacterMode.DUO.name,
                    "hasPersonalApiKey" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safePhoto.isNullOrBlank()) {
                    payload["photoUrl"] = safePhoto
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName.take(100),
                    "email" to safeEmail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!safePhoto.isNullOrBlank()) {
                    updates["photoUrl"] = safePhoto
                }
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun updateUserPreferences(
        userId: String,
        displayName: String? = null,
        language: SanamLanguage? = null,
        voiceEnabled: Boolean? = null,
        speechRate: Double? = null,
        characterMode: CharacterMode? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            displayName?.trim()?.take(100)?.takeIf { it.isNotEmpty() }?.let {
                updates["displayName"] = it
            }
            language?.let { updates["preferredLanguage"] = it.name }
            voiceEnabled?.let { updates["voiceEnabled"] = it }
            speechRate?.let { updates["speechRate"] = it.coerceIn(0.5, 2.0) }
            characterMode?.let { updates["aiCharacterMode"] = it.name }

            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- PRIVATE PER-USER GEMINI API KEY SETTINGS ---
    suspend fun loadLocalApiConfig(userId: String): StoredLocalApiConfig {
        return vault.readLocalApiConfig(userId)
    }

    suspend fun savePersonalApiKey(
        userId: String,
        rawKey: String,
        status: ApiConnectionStatus,
        usePersonalKey: Boolean
    ): Result<StoredLocalApiConfig> {
        val cleanedKey = rawKey.trim()
        val path = "users/$userId/private_settings/gemini_api"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cannot store API key for another user." }
            require(cleanedKey.length >= 20) { "Please enter a valid Google Gemini API key." }

            // 1. Encrypt & store locally in hardware-backed Android Keystore vault
            vault.saveLocalApiKey(uid, cleanedKey, status, usePersonalKey)

            // 2. Store user-scoped encrypted backup in Firestore private_settings/gemini_api
            val keyHint = EncryptedApiKeyVault.maskApiKey(cleanedKey)
            val encryptedBlob = vault.encryptForCloudBackup(uid, cleanedKey)
            val settingRef = db.collection("users").document(uid)
                .collection("private_settings").document("gemini_api")
            val existing = settingRef.get().await()

            if (!existing.exists()) {
                settingRef.set(
                    mapOf(
                        "userId" to uid,
                        "encryptedKeyBlob" to encryptedBlob,
                        "keyHint" to keyHint,
                        "connectionStatus" to status.name,
                        "usePersonalKey" to usePersonalKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                settingRef.update(
                    mapOf(
                        "encryptedKeyBlob" to encryptedBlob,
                        "keyHint" to keyHint,
                        "connectionStatus" to status.name,
                        "usePersonalKey" to usePersonalKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // 3. Update profile summary flags (never full key!)
            val lastFour = cleanedKey.takeLast(4).take(12)
            db.collection("users").document(uid).update(
                mapOf(
                    "hasPersonalApiKey" to true,
                    "apiKeyLastFour" to lastFour,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                StoredLocalApiConfig(
                    apiKey = cleanedKey,
                    keyHint = keyHint,
                    connectionStatus = status,
                    usePersonalKey = usePersonalKey
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun testPersonalApiKey(userId: String, rawKey: String, saveStatusIfSaved: Boolean): ApiTestResult {
        val result = geminiService.testPersonalApiKey(rawKey)
        if (saveStatusIfSaved) {
            try {
                val uid = auth.currentUser?.uid
                if (uid == userId) {
                    val currentLocal = vault.readLocalApiConfig(uid)
                    if (currentLocal.apiKey.isNotBlank()) {
                        val usePersonal = result.status == ApiConnectionStatus.CONNECTED || currentLocal.usePersonalKey
                        vault.updateLocalStatus(uid, result.status, usePersonal)
                        val settingRef = db.collection("users").document(uid)
                            .collection("private_settings").document("gemini_api")
                        if (settingRef.get().await().exists()) {
                            settingRef.update(
                                mapOf(
                                    "connectionStatus" to result.status.name,
                                    "usePersonalKey" to usePersonal,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            ).await()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Unable to persist connection test status: ${e.message}")
            }
        }
        return result
    }

    suspend fun setUsePersonalKey(userId: String, usePersonalKey: Boolean): Result<Unit> {
        val path = "users/$userId/private_settings/gemini_api"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch" }
            val local = vault.readLocalApiConfig(uid)
            vault.updateLocalStatus(uid, local.connectionStatus, usePersonalKey)
            val settingRef = db.collection("users").document(uid)
                .collection("private_settings").document("gemini_api")
            if (settingRef.get().await().exists()) {
                settingRef.update(
                    mapOf(
                        "usePersonalKey" to usePersonalKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePersonalApiKey(userId: String): Result<Unit> {
        val path = "users/$userId/private_settings/gemini_api"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Cannot delete another user's key." }
            vault.deleteLocalApiKey(uid)
            db.collection("users").document(uid)
                .collection("private_settings").document("gemini_api")
                .delete().await()
            db.collection("users").document(uid).update(
                mapOf(
                    "hasPersonalApiKey" to false,
                    "apiKeyLastFour" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun restorePersonalApiKeySettings(userId: String): Result<StoredLocalApiConfig?> {
        val path = "users/$userId/private_settings/gemini_api"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "User mismatch" }

            // Check encrypted Firestore private backup first
            val snapshot = db.collection("users").document(uid)
                .collection("private_settings").document("gemini_api")
                .get().await()

            if (snapshot.exists()) {
                val remote = snapshot.toObject(
                    PrivateApiSetting::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (remote != null && remote.encryptedKeyBlob.isNotBlank()) {
                    val decrypted = vault.decryptFromCloudBackup(uid, remote.encryptedKeyBlob)
                    if (!decrypted.isNullOrBlank()) {
                        vault.saveLocalApiKey(
                            userId = uid,
                            apiKey = decrypted,
                            status = remote.statusEnum,
                            usePersonalKey = remote.usePersonalKey
                        )
                        return Result.success(
                            StoredLocalApiConfig(
                                apiKey = decrypted,
                                keyHint = remote.keyHint,
                                connectionStatus = remote.statusEnum,
                                usePersonalKey = remote.usePersonalKey
                            )
                        )
                    }
                }
            }

            // Fallback to local Keystore vault
            val local = vault.readLocalApiConfig(uid)
            Result.success(if (local.apiKey.isNotBlank()) local else null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    // --- CHAT SESSIONS & MESSAGES ---
    fun observeChatSessions(userId: String): Flow<List<ChatSession>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/chat_sessions"
        emitAll(
            db.collection("users").document(userId).collection("chat_sessions")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatSession::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, sessionId: String): Flow<List<ChatMessage>> = flow {
        require(userId.isNotBlank() && sessionId.isNotBlank())
        val path = "users/$userId/chat_sessions/$sessionId/messages"
        emitAll(
            db.collection("users").document(userId)
                .collection("chat_sessions").document(sessionId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createChatSession(
        userId: String,
        title: String,
        language: SanamLanguage
    ): Result<String> {
        val path = "users/$userId/chat_sessions"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid)
                .collection("chat_sessions").document()
            val safeTitle = title.trim().ifBlank { "New Conversation" }.take(120)
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "language" to language.name,
                    "lastMessagePreview" to "",
                    "messageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveMessageAndUpdateSession(
        userId: String,
        sessionId: String,
        role: MessageRole,
        text: String,
        language: SanamLanguage,
        modelSource: ModelSource,
        existingMessageCount: Long,
        sessionTitleOverride: String? = null
    ): Result<Unit> {
        val cleanText = text.trim().take(16000)
        if (cleanText.isEmpty()) return Result.success(Unit)
        val path = "users/$userId/chat_sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val sessionRef = db.collection("users").document(uid)
                .collection("chat_sessions").document(sessionId)
            val msgRef = sessionRef.collection("messages").document()

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "userId" to uid,
                    "sessionId" to sessionId,
                    "role" to role.name,
                    "text" to cleanText,
                    "language" to language.name,
                    "modelSource" to modelSource.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val sessionUpdate = mutableMapOf<String, Any>(
                "lastMessagePreview" to cleanText.take(200),
                "language" to language.name,
                "messageCount" to (existingMessageCount + 1L).coerceAtMost(100000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            sessionTitleOverride?.trim()?.take(120)?.takeIf { it.isNotEmpty() }?.let {
                sessionUpdate["title"] = it
            }
            batch.update(sessionRef, sessionUpdate)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearSessionMessages(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/chat_sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val sessionRef = db.collection("users").document(uid)
                .collection("chat_sessions").document(sessionId)
            val messages = sessionRef.collection("messages").get().await()
            if (!messages.isEmpty) {
                val batch = db.batch()
                messages.documents.forEach { batch.delete(it.reference) }
                batch.update(
                    sessionRef,
                    mapOf(
                        "lastMessagePreview" to "",
                        "messageCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            } else {
                sessionRef.update(
                    mapOf(
                        "lastMessagePreview" to "",
                        "messageCount" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(userId: String, sessionId: String): Result<Unit> {
        val path = "users/$userId/chat_sessions/$sessionId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val sessionRef = db.collection("users").document(uid)
                .collection("chat_sessions").document(sessionId)
            val messages = sessionRef.collection("messages").get().await()
            val batch = db.batch()
            messages.documents.forEach { batch.delete(it.reference) }
            batch.delete(sessionRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- REMOTE ARSHAD ADMIN PANEL CONFIG (READ-ONLY FOR REGULAR USERS) ---
    suspend fun fetchRemoteAppConfig(): Result<AppPublicConfig> {
        val path = "app_config/public"
        return try {
            requireUserId()
            val snap = db.collection("app_config").document("public").get().await()
            if (snap.exists()) {
                val config = snap.toObject(
                    AppPublicConfig::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: AppPublicConfig()
                Result.success(config)
            } else {
                // Default local config until ARSHAD ADMIN PANEL publishes /app_config/public
                Result.success(AppPublicConfig())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }
}
