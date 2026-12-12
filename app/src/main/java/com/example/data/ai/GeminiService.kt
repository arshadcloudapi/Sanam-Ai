package com.example.data.ai

import android.util.Log
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.ChatMessage
import com.example.data.model.MessageRole
import com.example.data.model.ModelSource
import com.example.data.model.SanamLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class ApiTestResult(
    val status: ApiConnectionStatus,
    val message: String
)

data class StreamChunkEvent(
    val accumulatedText: String,
    val source: ModelSource,
    val isComplete: Boolean
)

class GeminiService {

    // Dedicated OkHttpClient without body/header logging so user API keys never appear in logs
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private fun buildSystemInstruction(language: SanamLanguage): Content {
        val languageDirective = when (language) {
            SanamLanguage.ENGLISH ->
                "Respond primarily in clear, warm, friendly English."
            SanamLanguage.URDU ->
                "ہمیشہ خوبصورت، شائستہ اور آسان اردو (Urdu script) میں جواب دیں۔"
            SanamLanguage.ROMAN_URDU ->
                "Hamesha natural, friendly aur aasaan Roman Urdu mein jawab dein (jaise log Pakistan mein daily baat karte hain)."
        }

        return content {
            text(
                """
                You are SANAM AI, a warm, intelligent, polite, and helpful 3D AI companion and assistant with a cute robot sidekick.
                $languageDirective
                Keep responses concise, natural for both reading and voice playback, and avoid unnecessary markdown clutter when speaking conversationally.
                If the user switches languages mid-conversation between English, Urdu, and Roman Urdu, adapt gracefully while respecting their preferred mode.
                """.trimIndent()
            )
        }
    }

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        language: SanamLanguage
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
            temperature = 0.7f
        },
        systemInstruction = buildSystemInstruction(language)
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFirebaseFallback(
        language: SanamLanguage,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = createFirebaseModel("gemini-4-hydrogen", ThinkingLevel.LOW, language)
        val fallback = createFirebaseModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, language)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Firebase AI model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Firebase AI model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        userMessage: String,
        history: List<ChatMessage>,
        language: SanamLanguage,
        personalApiKey: String?,
        usePersonalKey: Boolean
    ): Flow<StreamChunkEvent> = flow {
        val trimmedKey = personalApiKey?.trim().orEmpty()
        if (usePersonalKey && trimmedKey.isNotBlank()) {
            val reply = generateWithPersonalKey(
                apiKey = trimmedKey,
                userMessage = userMessage,
                history = history,
                language = language
            )
            emit(
                StreamChunkEvent(
                    accumulatedText = reply,
                    source = ModelSource.PERSONAL_GEMINI_KEY,
                    isComplete = true
                )
            )
        } else {
            val chatHistory = history.takeLast(14).map { msg ->
                val role = if (msg.roleEnum == MessageRole.USER) "user" else "model"
                content(role) { text(msg.text) }
            }
            val buffer = StringBuilder()
            runWithFirebaseFallback(language) { model ->
                buffer.clear()
                val chat = model.startChat(history = chatHistory)
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        emit(
                            StreamChunkEvent(
                                accumulatedText = buffer.toString(),
                                source = ModelSource.FIREBASE_AI,
                                isComplete = false
                            )
                        )
                    }
                }
            }
            val finalOutput = buffer.toString().trim()
            if (finalOutput.isBlank()) {
                throw IllegalStateException("Gemini returned an empty response. Please try again.")
            }
            emit(
                StreamChunkEvent(
                    accumulatedText = finalOutput,
                    source = ModelSource.FIREBASE_AI,
                    isComplete = true
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    suspend fun testPersonalApiKey(rawKey: String): ApiTestResult = withContext(Dispatchers.IO) {
        val apiKey = rawKey.trim()
        if (apiKey.length < 20) {
            return@withContext ApiTestResult(
                status = ApiConnectionStatus.INVALID_KEY,
                message = "API key looks too short. Please paste a valid Google Gemini API key."
            )
        }

        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=5")
            .header("x-goog-api-key", apiKey)
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val code = response.code
                val bodyStr = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> ApiTestResult(
                        status = ApiConnectionStatus.CONNECTED,
                        message = "Connected & verified! Your personal Gemini API key is active."
                    )
                    code == 400 || code == 401 || code == 403 -> {
                        val detail = parseGeminiErrorMessage(bodyStr)
                            ?: "Invalid or unauthorized API key (HTTP $code)."
                        ApiTestResult(ApiConnectionStatus.INVALID_KEY, detail)
                    }
                    code == 429 -> ApiTestResult(
                        status = ApiConnectionStatus.QUOTA_EXCEEDED,
                        message = "Key recognized, but quota/rate limit reached (HTTP 429)."
                    )
                    else -> ApiTestResult(
                        status = ApiConnectionStatus.ERROR,
                        message = parseGeminiErrorMessage(bodyStr) ?: "Verification failed (HTTP $code)."
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Network error while testing personal Gemini key: ${e.message}")
            ApiTestResult(
                status = ApiConnectionStatus.ERROR,
                message = "Network error while checking key. Verify internet connectivity."
            )
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error while testing key", e)
            ApiTestResult(
                status = ApiConnectionStatus.ERROR,
                message = e.localizedMessage ?: "Failed to verify API key."
            )
        }
    }

    private suspend fun generateWithPersonalKey(
        apiKey: String,
        userMessage: String,
        history: List<ChatMessage>,
        language: SanamLanguage
    ): String = withContext(Dispatchers.IO) {
        val modelsToTry = listOf("gemini-2.5-flash", "gemini-2.5-flash-lite")
        var lastError: Exception? = null

        for (modelId in modelsToTry) {
            try {
                return@withContext callGeminiRest(
                    apiKey = apiKey,
                    modelId = modelId,
                    userMessage = userMessage,
                    history = history,
                    language = language
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: PersonalKeyFatalException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "Personal key call failed on $modelId: ${e.message}")
            }
        }
        throw lastError ?: IllegalStateException("Failed to reach Gemini API with personal key.")
    }

    private fun callGeminiRest(
        apiKey: String,
        modelId: String,
        userMessage: String,
        history: List<ChatMessage>,
        language: SanamLanguage
    ): String {
        val contentsArray = JSONArray()
        history.takeLast(14).forEach { msg ->
            val role = if (msg.roleEnum == MessageRole.USER) "user" else "model"
            contentsArray.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
                }
            )
        }
        contentsArray.put(
            JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            }
        )

        val systemText = buildSystemInstruction(language).parts
            .joinToString("\n") { (it as? com.google.firebase.ai.type.TextPart)?.text.orEmpty() }

        val rootBody = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemText)))
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.7)
                put("maxOutputTokens", 2048)
            })
        }

        val mediaType = "application/json; charset=utf-8".toMediaType()
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(rootBody.toString().toRequestBody(mediaType))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val bodyString = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = parseGeminiErrorMessage(bodyString) ?: "Gemini API error (HTTP ${response.code})"
                if (response.code in listOf(400, 401, 403)) {
                    throw PersonalKeyFatalException(errMsg)
                }
                throw IOException(errMsg)
            }
            val json = JSONObject(bodyString)
            val candidates = json.optJSONArray("candidates")
            val firstCandidate = candidates?.optJSONObject(0)
            val contentObj = firstCandidate?.optJSONObject("content")
            val parts = contentObj?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val textPart = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (textPart.isNotEmpty()) sb.append(textPart)
                }
            }
            val answer = sb.toString().trim()
            if (answer.isBlank()) {
                throw IOException("Empty response from Gemini API.")
            }
            return answer
        }
    }

    private fun parseGeminiErrorMessage(raw: String): String? {
        return try {
            val obj = JSONObject(raw)
            obj.optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private class PersonalKeyFatalException(message: String) : Exception(message)
}
