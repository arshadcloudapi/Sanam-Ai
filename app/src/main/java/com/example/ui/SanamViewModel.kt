package com.example.ui

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppPublicConfig
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterMode
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.InteractionMode
import com.example.data.model.MessageRole
import com.example.data.model.ModelSource
import com.example.data.model.SanamLanguage
import com.example.data.model.UserProfile
import com.example.data.repository.SanamRepository
import com.example.data.security.StoredLocalApiConfig
import com.example.utils.UpdateHelper
import com.example.voice.VoiceController
import com.example.voice.VoiceEngineState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "SanamViewModel"

sealed interface CloudState<out T> {
    data object Loading : CloudState<Nothing>
    data class Success<T>(val data: T) : CloudState<T>
    data class Error(val message: String) : CloudState<Nothing>
}

data class ApiSettingsUiState(
    val apiKeyInput: String = "",
    val savedKeyHint: String = "",
    val hasSavedKey: Boolean = false,
    val usePersonalKey: Boolean = false,
    val connectionStatus: ApiConnectionStatus = ApiConnectionStatus.NOT_TESTED,
    val isTesting: Boolean = false,
    val isSaving: Boolean = false,
    val isEditing: Boolean = true,
    val statusBanner: String? = null
)

class SanamViewModel(
    private val repository: SanamRepository,
    private val currentUserId: String,
    appContext: Context
) : ViewModel() {

    val voiceController = VoiceController(appContext) { spokenText ->
        onVoiceTranscriptReceived(spokenText)
    }

    val voiceState: StateFlow<VoiceEngineState> = voiceController.state

    val userProfileState: StateFlow<CloudState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, CloudState<UserProfile?>> { CloudState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing profile", root)
                emit(CloudState.Error(root.message ?: "Unable to load profile"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudState.Loading
            )

    val sessionsState: StateFlow<CloudState<List<ChatSession>>> =
        repository.observeChatSessions(currentUserId)
            .map<List<ChatSession>, CloudState<List<ChatSession>>> { CloudState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Error observing chat sessions", root)
                emit(CloudState.Error(root.message ?: "Unable to load chat history"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudState.Loading
            )

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<CloudState<List<ChatMessage>>> =
        _activeSessionId.flatMapLatest { sessionId ->
            if (sessionId.isNullOrBlank()) {
                flowOf(CloudState.Success(emptyList()))
            } else {
                repository.observeMessages(currentUserId, sessionId)
                    .map<List<ChatMessage>, CloudState<List<ChatMessage>>> { CloudState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", root)
                        emit(CloudState.Error(root.message ?: "Unable to load messages"))
                    }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudState.Success(emptyList())
        )

    private val _selectedLanguage = MutableStateFlow(SanamLanguage.ENGLISH)
    val selectedLanguage: StateFlow<SanamLanguage> = _selectedLanguage.asStateFlow()

    private val _characterMode = MutableStateFlow(CharacterMode.DUO)
    val characterMode: StateFlow<CharacterMode> = _characterMode.asStateFlow()

    private val _manualExpression = MutableStateFlow<CharacterExpression?>(null)
    val manualExpression: StateFlow<CharacterExpression?> = _manualExpression.asStateFlow()

    private val _aiPowerActive = MutableStateFlow(true)
    val aiPowerActive: StateFlow<Boolean> = _aiPowerActive.asStateFlow()

    private val _speakerEnabled = MutableStateFlow(true)
    val speakerEnabled: StateFlow<Boolean> = _speakerEnabled.asStateFlow()

    private val _interactionMode = MutableStateFlow(InteractionMode.TEXT)
    val interactionMode: StateFlow<InteractionMode> = _interactionMode.asStateFlow()

    private val _volumeRatio = MutableStateFlow(voiceController.getVolumeRatio())
    val volumeRatio: StateFlow<Float> = _volumeRatio.asStateFlow()

    private val _speechRate = MutableStateFlow(1.0f)
    val speechRate: StateFlow<Float> = _speechRate.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _apiSettingsState = MutableStateFlow(ApiSettingsUiState())
    val apiSettingsState: StateFlow<ApiSettingsUiState> = _apiSettingsState.asStateFlow()

    private val _remoteConfig = MutableStateFlow(AppPublicConfig())
    val remoteConfig: StateFlow<AppPublicConfig> = _remoteConfig.asStateFlow()

    private val _updateBannerDismissed = MutableStateFlow(false)
    val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

    private val _statusToastMessage = MutableStateFlow<String?>(null)
    val statusToastMessage: StateFlow<String?> = _statusToastMessage.asStateFlow()

    private var activeGenerationJob: Job? = null

    init {
        initializeUserSession()
    }

    private fun initializeUserSession() {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                repository.ensureUserProfile(user)
            }
            val localApi = repository.loadLocalApiConfig(currentUserId)
            applyLocalApiConfig(localApi)
            checkForRemoteUpdates(silent = true)
        }

        // Sync preferences whenever profile loads
        viewModelScope.launch {
            userProfileState.collect { state ->
                if (state is CloudState.Success) {
                    val profile = state.data ?: return@collect
                    _selectedLanguage.value = profile.languageEnum
                    _characterMode.value = profile.characterModeEnum
                    _speakerEnabled.value = profile.voiceEnabled
                    _speechRate.value = profile.speechRate.toFloat().coerceIn(0.6f, 1.8f)
                    voiceController.configureVoice(
                        profile.languageEnum,
                        _speechRate.value
                    )
                }
            }
        }
    }

    private fun applyLocalApiConfig(config: StoredLocalApiConfig) {
        val hasKey = config.apiKey.isNotBlank()
        _apiSettingsState.value = ApiSettingsUiState(
            apiKeyInput = if (hasKey) config.apiKey else "",
            savedKeyHint = config.keyHint,
            hasSavedKey = hasKey,
            usePersonalKey = config.usePersonalKey && hasKey,
            connectionStatus = config.connectionStatus,
            isEditing = !hasKey,
            statusBanner = null
        )
    }

    fun selectLanguage(language: SanamLanguage) {
        _selectedLanguage.value = language
        voiceController.configureVoice(language, _speechRate.value)
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, language = language)
        }
    }

    fun selectCharacterMode(mode: CharacterMode) {
        _characterMode.value = mode
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, characterMode = mode)
        }
    }

    fun triggerFriendlyReaction() {
        if (!_aiPowerActive.value) return
        _manualExpression.value = CharacterExpression.HAPPY
        if (_speakerEnabled.value) {
            voiceController.speak(_selectedLanguage.value.greeting)
        }
    }

    fun setAiPower(active: Boolean) {
        _aiPowerActive.value = active
        if (!active) {
            activeGenerationJob?.cancel()
            _isGenerating.value = false
            _streamingReply.value = ""
            voiceController.stopListening()
            voiceController.stopSpeaking()
            _manualExpression.value = CharacterExpression.STOPPED
        } else {
            _manualExpression.value = CharacterExpression.WELCOME
        }
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        _speakerEnabled.value = enabled
        if (!enabled) {
            voiceController.stopSpeaking()
        }
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, voiceEnabled = enabled)
        }
    }

    fun setInteractionMode(mode: InteractionMode) {
        _interactionMode.value = mode
        if (mode == InteractionMode.TEXT && voiceState.value.isListening) {
            voiceController.stopListening()
        }
    }

    fun updateVolume(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        _volumeRatio.value = clamped
        voiceController.setVolumeRatio(clamped)
    }

    fun updateSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.8f)
        _speechRate.value = clamped
        voiceController.configureVoice(_selectedLanguage.value, clamped)
        viewModelScope.launch {
            repository.updateUserPreferences(currentUserId, speechRate = clamped.toDouble())
        }
    }

    fun updateDisplayName(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val res = repository.updateUserPreferences(currentUserId, displayName = trimmed)
            _statusToastMessage.value = if (res.isSuccess) {
                "Profile name updated."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Failed to update name."
            }
        }
    }

    // --- VOICE ASSISTANT ---
    fun startListening() {
        if (!_remoteConfig.value.voiceEnabled) {
            _statusToastMessage.value = "Voice Assistant is temporarily paused by administrator."
            return
        }
        if (!_aiPowerActive.value) {
            _aiPowerActive.value = true
        }
        _manualExpression.value = null
        voiceController.startListening(_selectedLanguage.value)
    }

    fun stopListening() {
        voiceController.stopListening()
    }

    fun interruptAndSpeak(text: String) {
        if (!_aiPowerActive.value || !_speakerEnabled.value) return
        voiceController.speak(text)
    }

    fun stopSpeaking() {
        voiceController.stopSpeaking()
    }

    private fun onVoiceTranscriptReceived(spokenText: String) {
        sendChatMessage(spokenText, autoSpeakReply = _speakerEnabled.value)
    }

    // --- CHAT & SESSIONS ---
    fun selectChatSession(sessionId: String) {
        _activeSessionId.value = sessionId
        _chatError.value = null
    }

    fun startNewChat() {
        activeGenerationJob?.cancel()
        _isGenerating.value = false
        _streamingReply.value = ""
        _chatError.value = null
        voiceController.stopSpeaking()

        viewModelScope.launch {
            val title = when (_selectedLanguage.value) {
                SanamLanguage.ENGLISH -> "New Chat"
                SanamLanguage.URDU -> "نئی گفتگو"
                SanamLanguage.ROMAN_URDU -> "Nayi Guftagu"
            }
            val res = repository.createChatSession(currentUserId, title, _selectedLanguage.value)
            res.onSuccess { newId ->
                _activeSessionId.value = newId
            }.onFailure { err ->
                _chatError.value = err.localizedMessage ?: "Could not create a new chat."
            }
        }
    }

    fun clearActiveChat() {
        val sessionId = _activeSessionId.value ?: return
        activeGenerationJob?.cancel()
        _isGenerating.value = false
        _streamingReply.value = ""
        voiceController.stopSpeaking()
        viewModelScope.launch {
            val res = repository.clearSessionMessages(currentUserId, sessionId)
            res.onFailure { err ->
                _chatError.value = err.localizedMessage ?: "Could not clear messages."
            }
        }
    }

    fun deleteChatSession(sessionId: String) {
        viewModelScope.launch {
            repository.deleteSession(currentUserId, sessionId)
            if (_activeSessionId.value == sessionId) {
                _activeSessionId.value = null
            }
        }
    }

    fun sendChatMessage(rawPrompt: String, autoSpeakReply: Boolean = _speakerEnabled.value) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        if (!_aiPowerActive.value) {
            _aiPowerActive.value = true
        }
        if (_remoteConfig.value.maintenanceMode) {
            _chatError.value = "SANAM AI is currently in scheduled maintenance. Please check back shortly."
            return
        }

        _chatError.value = null
        _manualExpression.value = null
        activeGenerationJob?.cancel()

        activeGenerationJob = viewModelScope.launch {
            try {
                // Ensure an active session exists in Firestore
                var sessionId = _activeSessionId.value
                val currentMessages = (activeMessagesState.value as? CloudState.Success)?.data ?: emptyList()
                var msgCount = currentMessages.size.toLong()

                if (sessionId.isNullOrBlank()) {
                    val autoTitle = prompt.take(44).ifBlank { "New Conversation" }
                    val createResult = repository.createChatSession(
                        userId = currentUserId,
                        title = autoTitle,
                        language = _selectedLanguage.value
                    )
                    sessionId = createResult.getOrElse { err ->
                        _chatError.value = err.localizedMessage ?: "Failed to create chat session."
                        return@launch
                    }
                    _activeSessionId.value = sessionId
                    msgCount = 0L
                }

                // Persist user message immediately
                val titleOverride = if (msgCount == 0L) prompt.take(44) else null
                val userSave = repository.saveMessageAndUpdateSession(
                    userId = currentUserId,
                    sessionId = sessionId,
                    role = MessageRole.USER,
                    text = prompt,
                    language = _selectedLanguage.value,
                    modelSource = ModelSource.SYSTEM,
                    existingMessageCount = msgCount,
                    sessionTitleOverride = titleOverride
                )
                if (userSave.isFailure) {
                    _chatError.value = userSave.exceptionOrNull()?.localizedMessage ?: "Failed to save message."
                    return@launch
                }
                msgCount += 1L

                // Run Gemini inference (Personal Key if enabled, else Firebase AI Logic)
                _isGenerating.value = true
                _streamingReply.value = ""

                val apiConfig = _apiSettingsState.value
                val usePersonal = apiConfig.usePersonalKey && apiConfig.apiKeyInput.isNotBlank()
                var finalReply = ""
                var usedSource = if (usePersonal) ModelSource.PERSONAL_GEMINI_KEY else ModelSource.FIREBASE_AI

                repository.geminiService.streamAssistantReply(
                    userMessage = prompt,
                    history = currentMessages,
                    language = _selectedLanguage.value,
                    personalApiKey = apiConfig.apiKeyInput,
                    usePersonalKey = usePersonal
                ).collect { chunk ->
                    _streamingReply.value = chunk.accumulatedText
                    usedSource = chunk.source
                    if (chunk.isComplete) {
                        finalReply = chunk.accumulatedText
                    }
                }

                _isGenerating.value = false
                _streamingReply.value = ""

                if (finalReply.isNotBlank()) {
                    repository.saveMessageAndUpdateSession(
                        userId = currentUserId,
                        sessionId = sessionId,
                        role = MessageRole.ASSISTANT,
                        text = finalReply,
                        language = _selectedLanguage.value,
                        modelSource = usedSource,
                        existingMessageCount = msgCount
                    )
                    if (autoSpeakReply && _speakerEnabled.value && _aiPowerActive.value) {
                        voiceController.speak(finalReply)
                    }
                }
            } catch (e: CancellationException) {
                _isGenerating.value = false
                _streamingReply.value = ""
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _isGenerating.value = false
                _streamingReply.value = ""
                _chatError.value = e.localizedMessage ?: "Failed to get response from Gemini."
            }
        }
    }

    // --- PERSONAL GEMINI API KEY SETTINGS ---
    fun onApiKeyInputChanged(newValue: String) {
        _apiSettingsState.value = _apiSettingsState.value.copy(
            apiKeyInput = newValue,
            statusBanner = null
        )
    }

    fun setApiEditingMode(editing: Boolean) {
        _apiSettingsState.value = _apiSettingsState.value.copy(
            isEditing = editing,
            statusBanner = null
        )
    }

    fun toggleUsePersonalKey(enabled: Boolean) {
        val current = _apiSettingsState.value
        if (enabled && !current.hasSavedKey && current.apiKeyInput.trim().length < 20) {
            _apiSettingsState.value = current.copy(
                statusBanner = "Save a valid Gemini API key first to enable Personal Key mode."
            )
            return
        }
        _apiSettingsState.value = current.copy(usePersonalKey = enabled)
        viewModelScope.launch {
            repository.setUsePersonalKey(currentUserId, enabled)
        }
    }

    fun saveApiKey() {
        val key = _apiSettingsState.value.apiKeyInput.trim()
        if (key.length < 20) {
            _apiSettingsState.value = _apiSettingsState.value.copy(
                statusBanner = "Please enter a valid Google Gemini API key (at least 20 characters)."
            )
            return
        }
        viewModelScope.launch {
            _apiSettingsState.value = _apiSettingsState.value.copy(isSaving = true, statusBanner = null)
            val testResult = repository.testPersonalApiKey(currentUserId, key, saveStatusIfSaved = false)
            val usePersonal = testResult.status == ApiConnectionStatus.CONNECTED
            val saveRes = repository.savePersonalApiKey(
                userId = currentUserId,
                rawKey = key,
                status = testResult.status,
                usePersonalKey = usePersonal
            )
            saveRes.onSuccess { stored ->
                _apiSettingsState.value = ApiSettingsUiState(
                    apiKeyInput = stored.apiKey,
                    savedKeyHint = stored.keyHint,
                    hasSavedKey = true,
                    usePersonalKey = stored.usePersonalKey,
                    connectionStatus = stored.connectionStatus,
                    isEditing = false,
                    isSaving = false,
                    statusBanner = "Saved securely! ${testResult.message}"
                )
            }.onFailure { err ->
                _apiSettingsState.value = _apiSettingsState.value.copy(
                    isSaving = false,
                    statusBanner = err.localizedMessage ?: "Failed to save API key."
                )
            }
        }
    }

    fun testApiKey() {
        val key = _apiSettingsState.value.apiKeyInput.trim()
        if (key.isBlank()) {
            _apiSettingsState.value = _apiSettingsState.value.copy(
                statusBanner = "Enter or paste a Google Gemini API key to test."
            )
            return
        }
        viewModelScope.launch {
            _apiSettingsState.value = _apiSettingsState.value.copy(isTesting = true, statusBanner = null)
            val result = repository.testPersonalApiKey(
                userId = currentUserId,
                rawKey = key,
                saveStatusIfSaved = _apiSettingsState.value.hasSavedKey
            )
            _apiSettingsState.value = _apiSettingsState.value.copy(
                isTesting = false,
                connectionStatus = result.status,
                usePersonalKey = if (result.status == ApiConnectionStatus.CONNECTED && _apiSettingsState.value.hasSavedKey) {
                    true
                } else {
                    _apiSettingsState.value.usePersonalKey
                },
                statusBanner = result.message
            )
        }
    }

    fun deleteApiKey() {
        viewModelScope.launch {
            _apiSettingsState.value = _apiSettingsState.value.copy(isSaving = true)
            val res = repository.deletePersonalApiKey(currentUserId)
            res.onSuccess {
                _apiSettingsState.value = ApiSettingsUiState(
                    apiKeyInput = "",
                    savedKeyHint = "",
                    hasSavedKey = false,
                    usePersonalKey = false,
                    connectionStatus = ApiConnectionStatus.NOT_TESTED,
                    isEditing = true,
                    isSaving = false,
                    statusBanner = "Personal API key deleted. Using Cloud Gemini by default."
                )
            }.onFailure { err ->
                _apiSettingsState.value = _apiSettingsState.value.copy(
                    isSaving = false,
                    statusBanner = err.localizedMessage ?: "Failed to delete API key."
                )
            }
        }
    }

    fun restoreSavedApiKeySettings() {
        viewModelScope.launch {
            _apiSettingsState.value = _apiSettingsState.value.copy(isTesting = true, statusBanner = null)
            val res = repository.restorePersonalApiKeySettings(currentUserId)
            res.onSuccess { restored ->
                if (restored != null) {
                    _apiSettingsState.value = ApiSettingsUiState(
                        apiKeyInput = restored.apiKey,
                        savedKeyHint = restored.keyHint,
                        hasSavedKey = true,
                        usePersonalKey = restored.usePersonalKey,
                        connectionStatus = restored.connectionStatus,
                        isEditing = false,
                        statusBanner = "Restored saved Gemini API key settings (${restored.keyHint})."
                    )
                } else {
                    _apiSettingsState.value = _apiSettingsState.value.copy(
                        isTesting = false,
                        statusBanner = "No saved personal API key backup found for this account."
                    )
                }
            }.onFailure { err ->
                _apiSettingsState.value = _apiSettingsState.value.copy(
                    isTesting = false,
                    statusBanner = err.localizedMessage ?: "Failed to restore API settings."
                )
            }
        }
    }

    // --- REMOTE ADMIN CONFIG & UPDATES ---
    fun checkForRemoteUpdates(silent: Boolean = false) {
        viewModelScope.launch {
            val res = repository.fetchRemoteAppConfig()
            res.onSuccess { config ->
                _remoteConfig.value = config
                if (!silent) {
                    _updateBannerDismissed.value = false
                    _statusToastMessage.value = if (UpdateHelper.isUpdateAvailable(config)) {
                        "Update v${config.latestVersionName} is available!"
                    } else {
                        "SANAM AI is up to date."
                    }
                }
            }.onFailure { err ->
                if (!silent) {
                    _statusToastMessage.value = err.localizedMessage ?: "Unable to check for updates."
                }
            }
        }
    }

    fun dismissOptionalUpdateBanner() {
        _updateBannerDismissed.value = true
    }

    fun clearStatusToast() {
        _statusToastMessage.value = null
    }

    fun clearChatError() {
        _chatError.value = null
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        voiceController.release()
    }
}
