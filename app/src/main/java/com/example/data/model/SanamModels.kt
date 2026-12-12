package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SanamLanguage(
    val displayName: String,
    val nativeLabel: String,
    val speechLocaleTag: String,
    val greeting: String
) {
    ENGLISH(
        displayName = "English",
        nativeLabel = "English",
        speechLocaleTag = "en-US",
        greeting = "Hello! I am SANAM AI, your friendly smart companion."
    ),
    URDU(
        displayName = "Urdu",
        nativeLabel = "اردو",
        speechLocaleTag = "ur-PK",
        greeting = "السلام علیکم! میں صنم اے آئی ہوں، آپ کی دوستانہ اسمارٹ ساتھی۔"
    ),
    ROMAN_URDU(
        displayName = "Roman Urdu",
        nativeLabel = "Roman Urdu",
        speechLocaleTag = "ur-PK",
        greeting = "Assalam-o-Alaikum! Main SANAM AI hoon, aapki dost aur smart assistant."
    );

    companion object {
        fun fromString(raw: String?): SanamLanguage =
            entries.firstOrNull { it.name == raw } ?: ENGLISH
    }
}

enum class CharacterMode(val label: String) {
    DUO("AI Girl + Robot"),
    AI_GIRL("SANAM AI Girl"),
    ROBOT("Buddy Bot");

    companion object {
        fun fromString(raw: String?): CharacterMode =
            entries.firstOrNull { it.name == raw } ?: DUO
    }
}

enum class CharacterExpression(val label: String) {
    WELCOME("Friendly & Ready"),
    HAPPY("Happy"),
    LISTENING("Listening..."),
    THINKING("Thinking..."),
    SPEAKING("Speaking"),
    MUTED("Speaker Muted"),
    STOPPED("AI Paused")
}

enum class ApiConnectionStatus(val label: String) {
    NOT_TESTED("Not Tested"),
    CONNECTED("Connected & Verified"),
    INVALID_KEY("Invalid API Key"),
    QUOTA_EXCEEDED("Quota Reached"),
    ERROR("Connection Error");

    companion object {
        fun fromString(raw: String?): ApiConnectionStatus =
            entries.firstOrNull { it.name == raw } ?: NOT_TESTED
    }
}

enum class ModelSource(val label: String) {
    FIREBASE_AI("Cloud Gemini"),
    PERSONAL_GEMINI_KEY("Personal Gemini Key"),
    SYSTEM("System");

    companion object {
        fun fromString(raw: String?): ModelSource =
            entries.firstOrNull { it.name == raw } ?: FIREBASE_AI
    }
}

enum class MessageRole {
    USER,
    ASSISTANT;

    companion object {
        fun fromString(raw: String?): MessageRole =
            entries.firstOrNull { it.name == raw } ?: USER
    }
}

enum class InteractionMode(val label: String) {
    VOICE("Voice Mode"),
    TEXT("Text Mode")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val photoUrl: String? = null,
    val preferredLanguage: String = SanamLanguage.ENGLISH.name,
    val voiceEnabled: Boolean = true,
    val speechRate: Double = 1.0,
    val aiCharacterMode: String = CharacterMode.DUO.name,
    val hasPersonalApiKey: Boolean = false,
    val apiKeyLastFour: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val languageEnum: SanamLanguage
        get() = SanamLanguage.fromString(preferredLanguage)

    val characterModeEnum: CharacterMode
        get() = CharacterMode.fromString(aiCharacterMode)
}

@Keep
@IgnoreExtraProperties
data class PrivateApiSetting(
    val userId: String = "",
    val encryptedKeyBlob: String = "",
    val keyHint: String = "",
    val connectionStatus: String = ApiConnectionStatus.NOT_TESTED.name,
    val usePersonalKey: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: ApiConnectionStatus
        get() = ApiConnectionStatus.fromString(connectionStatus)
}

@Keep
@IgnoreExtraProperties
data class ChatSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val language: String = SanamLanguage.ENGLISH.name,
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val languageEnum: SanamLanguage
        get() = SanamLanguage.fromString(language)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = MessageRole.USER.name,
    val text: String = "",
    val language: String = SanamLanguage.ENGLISH.name,
    val modelSource: String = ModelSource.FIREBASE_AI.name,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val roleEnum: MessageRole
        get() = MessageRole.fromString(role)

    val languageEnum: SanamLanguage
        get() = SanamLanguage.fromString(language)

    val modelSourceEnum: ModelSource
        get() = ModelSource.fromString(modelSource)
}

@Keep
@IgnoreExtraProperties
data class AppPublicConfig(
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val mandatoryUpdate: Boolean = false,
    val whatsNew: String = "SANAM AI initial release with Urdu, Roman Urdu & English support.",
    val apkDownloadUrl: String = "",
    val announcementActive: Boolean = false,
    val announcementTitle: String = "",
    val announcementMessage: String = "",
    val voiceEnabled: Boolean = true,
    val whatsappEnabled: Boolean = true,
    val whatsappSupportNumber: String = "+923000000000",
    val whatsappDefaultMessage: String = "Assalam-o-Alaikum! I am contacting from SANAM AI app.",
    val maintenanceMode: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
