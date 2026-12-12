package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsRemote
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.ai.GeminiService
import com.example.data.auth.signOutUser
import com.example.data.model.CharacterExpression
import com.example.data.model.InteractionMode
import com.example.data.model.MessageRole
import com.example.data.repository.SanamRepository
import com.example.data.security.EncryptedApiKeyVault
import com.example.ui.screens.ApiSettingsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.RemoteControlScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceScreen
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.InkMuted
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMintSurface
import com.example.utils.UpdateHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object SanamRoutes {
    const val HOME = "home"
    const val CHAT = "chat"
    const val VOICE = "voice"
    const val REMOTE = "remote"
    const val SETTINGS = "settings"
    const val API_SETTINGS = "api_settings"
}

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val PrimaryTabs = listOf(
    NavTab(SanamRoutes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    NavTab(SanamRoutes.CHAT, "Chat", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat, "nav_chat"),
    NavTab(SanamRoutes.VOICE, "Voice", Icons.Filled.Mic, Icons.Outlined.Mic, "nav_voice"),
    NavTab(SanamRoutes.REMOTE, "Remote", Icons.Filled.SettingsRemote, Icons.Outlined.SettingsRemote, "nav_remote"),
    NavTab(SanamRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun SanamApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedSanamShell(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedSanamShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: SanamViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repository = SanamRepository(
                    db = db,
                    vault = EncryptedApiKeyVault(app),
                    geminiService = GeminiService()
                )
                SanamViewModel(
                    repository = repository,
                    currentUserId = currentUserId,
                    appContext = app
                )
            }
        }
    )

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val sessionsState by viewModel.sessionsState.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val characterMode by viewModel.characterMode.collectAsStateWithLifecycle()
    val manualExpression by viewModel.manualExpression.collectAsStateWithLifecycle()
    val aiPowerActive by viewModel.aiPowerActive.collectAsStateWithLifecycle()
    val speakerEnabled by viewModel.speakerEnabled.collectAsStateWithLifecycle()
    val interactionMode by viewModel.interactionMode.collectAsStateWithLifecycle()
    val volumeRatio by viewModel.volumeRatio.collectAsStateWithLifecycle()
    val speechRate by viewModel.speechRate.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val chatError by viewModel.chatError.collectAsStateWithLifecycle()
    val apiSettings by viewModel.apiSettingsState.collectAsStateWithLifecycle()
    val remoteConfig by viewModel.remoteConfig.collectAsStateWithLifecycle()
    val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToastMessage.collectAsStateWithLifecycle()

    val userProfile = (profileState as? CloudState.Success)?.data
    val messages = (messagesState as? CloudState.Success)?.data ?: emptyList()
    val lastAssistantReply = messages.lastOrNull { it.roleEnum == MessageRole.ASSISTANT }?.text.orEmpty()

    val computedExpression = when {
        !aiPowerActive -> CharacterExpression.STOPPED
        voiceState.isListening -> CharacterExpression.LISTENING
        isGenerating -> CharacterExpression.THINKING
        voiceState.isSpeaking -> CharacterExpression.SPEAKING
        !speakerEnabled -> CharacterExpression.MUTED
        manualExpression != null -> manualExpression!!
        else -> CharacterExpression.WELCOME
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: SanamRoutes.HOME
    val snackbarHostState = remember { SnackbarHostState() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.startListening()
    }

    LaunchedEffect(statusToast) {
        val msg = statusToast
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusToast()
        }
    }

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun handleQuickMicToggle() {
        if (voiceState.isListening) {
            viewModel.stopListening()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                viewModel.startListening()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    val showChromeNav = currentRoute != SanamRoutes.API_SETTINGS

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 720.dp

        Scaffold(
            containerColor = PureWhite,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isExpandedWidth && showChromeNav) {
                    NavigationBar(
                        containerColor = SoftMintSurface,
                        tonalElevation = 2.dp
                    ) {
                        PrimaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldDeep,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = InkMuted,
                                    unselectedTextColor = InkMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedWidth && showChromeNav) {
                    NavigationRail(
                        containerColor = SoftMintSurface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        PrimaryTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldDeep,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = InkMuted,
                                    unselectedTextColor = InkMuted
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = SanamRoutes.HOME
                    ) {
                        composable(SanamRoutes.HOME) {
                            HomeScreen(
                                userProfile = userProfile,
                                selectedLanguage = selectedLanguage,
                                characterMode = characterMode,
                                expression = computedExpression,
                                voiceState = voiceState,
                                isThinking = isGenerating,
                                aiPowerActive = aiPowerActive,
                                speakerEnabled = speakerEnabled,
                                apiSettings = apiSettings,
                                remoteConfig = remoteConfig,
                                updateBannerDismissed = updateBannerDismissed,
                                onSelectLanguage = viewModel::selectLanguage,
                                onCompanionTap = viewModel::triggerFriendlyReaction,
                                onTogglePower = { viewModel.setAiPower(!aiPowerActive) },
                                onToggleMic = ::handleQuickMicToggle,
                                onToggleSpeaker = { viewModel.setSpeakerEnabled(!speakerEnabled) },
                                onOpenChat = { navigateToTab(SanamRoutes.CHAT) },
                                onOpenVoice = { navigateToTab(SanamRoutes.VOICE) },
                                onOpenRemote = { navigateToTab(SanamRoutes.REMOTE) },
                                onOpenApiSettings = { navController.navigate(SanamRoutes.API_SETTINGS) },
                                onOpenSettings = { navigateToTab(SanamRoutes.SETTINGS) },
                                onDismissUpdateBanner = viewModel::dismissOptionalUpdateBanner
                            )
                        }

                        composable(SanamRoutes.CHAT) {
                            BackHandler { navigateToTab(SanamRoutes.HOME) }
                            ChatScreen(
                                messagesState = messagesState,
                                sessionsState = sessionsState,
                                activeSessionId = activeSessionId,
                                selectedLanguage = selectedLanguage,
                                streamingReply = streamingReply,
                                isGenerating = isGenerating,
                                chatError = chatError,
                                voiceState = voiceState,
                                onSelectLanguage = viewModel::selectLanguage,
                                onSendMessage = { text -> viewModel.sendChatMessage(text) },
                                onNewChat = viewModel::startNewChat,
                                onClearChat = viewModel::clearActiveChat,
                                onSelectSession = viewModel::selectChatSession,
                                onDeleteSession = viewModel::deleteChatSession,
                                onSpeakMessage = viewModel::interruptAndSpeak,
                                onStopSpeaking = viewModel::stopSpeaking,
                                onStartVoiceInput = viewModel::startListening,
                                onStopVoiceInput = viewModel::stopListening,
                                onDismissError = viewModel::clearChatError
                            )
                        }

                        composable(SanamRoutes.VOICE) {
                            BackHandler { navigateToTab(SanamRoutes.HOME) }
                            VoiceScreen(
                                characterMode = characterMode,
                                expression = computedExpression,
                                selectedLanguage = selectedLanguage,
                                voiceState = voiceState,
                                isThinking = isGenerating,
                                aiPowerActive = aiPowerActive,
                                speakerEnabled = speakerEnabled,
                                lastAssistantReply = lastAssistantReply,
                                streamingReply = streamingReply,
                                voiceFeatureEnabled = remoteConfig.voiceEnabled,
                                onStartListening = viewModel::startListening,
                                onStopListening = viewModel::stopListening,
                                onToggleSpeaker = { viewModel.setSpeakerEnabled(!speakerEnabled) },
                                onStopSpeaking = viewModel::stopSpeaking,
                                onCompanionTap = viewModel::triggerFriendlyReaction,
                                onClearVoiceError = viewModel.voiceController::clearVoiceError
                            )
                        }

                        composable(SanamRoutes.REMOTE) {
                            BackHandler { navigateToTab(SanamRoutes.HOME) }
                            RemoteControlScreen(
                                characterMode = characterMode,
                                expression = computedExpression,
                                voiceState = voiceState,
                                isThinking = isGenerating,
                                aiPowerActive = aiPowerActive,
                                speakerEnabled = speakerEnabled,
                                interactionMode = interactionMode,
                                volumeRatio = volumeRatio,
                                speechRate = speechRate,
                                onStartAi = { viewModel.setAiPower(true) },
                                onStopAi = { viewModel.setAiPower(false) },
                                onToggleMic = ::handleQuickMicToggle,
                                onToggleSpeaker = { viewModel.setSpeakerEnabled(!speakerEnabled) },
                                onVolumeChange = viewModel::updateVolume,
                                onSelectInteractionMode = { mode ->
                                    viewModel.setInteractionMode(mode)
                                    if (mode == InteractionMode.VOICE) {
                                        navigateToTab(SanamRoutes.VOICE)
                                    } else {
                                        navigateToTab(SanamRoutes.CHAT)
                                    }
                                },
                                onSelectCharacterMode = viewModel::selectCharacterMode,
                                onTriggerGreeting = viewModel::triggerFriendlyReaction,
                                onSpeechRateChange = viewModel::updateSpeechRate,
                                onCompanionTap = viewModel::triggerFriendlyReaction
                            )
                        }

                        composable(SanamRoutes.SETTINGS) {
                            BackHandler { navigateToTab(SanamRoutes.HOME) }
                            SettingsScreen(
                                userProfile = userProfile,
                                selectedLanguage = selectedLanguage,
                                apiSettings = apiSettings,
                                remoteConfig = remoteConfig,
                                onSelectLanguage = viewModel::selectLanguage,
                                onUpdateDisplayName = viewModel::updateDisplayName,
                                onOpenApiSettings = { navController.navigate(SanamRoutes.API_SETTINGS) },
                                onCheckUpdates = { viewModel.checkForRemoteUpdates(silent = false) },
                                onSignOut = {
                                    viewModel.setAiPower(false)
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }

                        composable(SanamRoutes.API_SETTINGS) {
                            BackHandler { navController.popBackStack() }
                            ApiSettingsScreen(
                                uiState = apiSettings,
                                userEmail = userProfile?.email.orEmpty(),
                                onBack = { navController.popBackStack() },
                                onApiKeyChange = viewModel::onApiKeyInputChanged,
                                onSaveApiKey = viewModel::saveApiKey,
                                onTestApiKey = viewModel::testApiKey,
                                onEditApiKey = { viewModel.setApiEditingMode(true) },
                                onDeleteApiKey = viewModel::deleteApiKey,
                                onRestoreSavedSettings = viewModel::restoreSavedApiKeySettings,
                                onToggleUsePersonalKey = viewModel::toggleUsePersonalKey
                            )
                        }
                    }
                }
            }
        }
    }

    // Mandatory App Update Gate (when ARSHAD ADMIN PANEL marks an update mandatory)
    if (remoteConfig.mandatoryUpdate && UpdateHelper.isUpdateAvailable(remoteConfig)) {
        AlertDialog(
            onDismissRequest = { /* Mandatory update cannot be dismissed */ },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = EmeraldPrimary
                )
            },
            title = { Text("Required Update v${remoteConfig.latestVersionName}") },
            text = {
                Column {
                    Text(
                        text = "A mandatory update is required to keep using SANAM AI. Your account, chats, and personal Gemini API key settings will be preserved."
                    )
                    if (remoteConfig.whatsNew.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "What's New:\n${remoteConfig.whatsNew}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { UpdateHelper.launchSecureUpdate(context, remoteConfig) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Update Now")
                }
            }
        )
    }
}
