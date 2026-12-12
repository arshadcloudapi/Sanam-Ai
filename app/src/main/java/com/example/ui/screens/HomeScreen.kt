package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Whatsapp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.model.ApiConnectionStatus
import com.example.data.model.AppPublicConfig
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterMode
import com.example.data.model.SanamLanguage
import com.example.data.model.UserProfile
import com.example.ui.ApiSettingsUiState
import com.example.ui.components.CompanionStage
import com.example.ui.components.SanamBrandLogo
import com.example.ui.theme.AmberContainerLight
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MintBorder
import com.example.ui.theme.MintCardSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMintSurface
import com.example.ui.theme.WhatsAppGreen
import com.example.utils.UpdateHelper
import com.example.utils.WhatsAppHelper
import com.example.voice.VoiceEngineState

@Composable
fun HomeScreen(
    userProfile: UserProfile?,
    selectedLanguage: SanamLanguage,
    characterMode: CharacterMode,
    expression: CharacterExpression,
    voiceState: VoiceEngineState,
    isThinking: Boolean,
    aiPowerActive: Boolean,
    speakerEnabled: Boolean,
    apiSettings: ApiSettingsUiState,
    remoteConfig: AppPublicConfig,
    updateBannerDismissed: Boolean,
    onSelectLanguage: (SanamLanguage) -> Unit,
    onCompanionTap: () -> Unit,
    onTogglePower: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenRemote: () -> Unit,
    onOpenApiSettings: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissUpdateBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hasUpdate = UpdateHelper.isUpdateAvailable(remoteConfig)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header with SANAM AI Logo + Account Avatar + Settings Button
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SanamBrandLogo(
                    subtitle = "Salam, ${userProfile?.displayName?.substringBefore(" ") ?: "Friend"}"
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_settings_icon_button")
                    ) {
                        if (!userProfile?.photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = userProfile?.photoUrl,
                                contentDescription = "User Profile & Settings",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MintCardSurface,
                                border = BorderStroke(1.dp, MintBorder),
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Settings,
                                        contentDescription = "Settings",
                                        tint = EmeraldPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Language Quick Selector (Urdu, Roman Urdu, English)
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SanamLanguage.entries.forEach { lang ->
                    val selected = lang == selectedLanguage
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectLanguage(lang) },
                        label = {
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EmeraldPrimary,
                            selectedLabelColor = PureWhite,
                            containerColor = SoftMintSurface,
                            labelColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MintBorder,
                            selectedBorderColor = EmeraldPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lang_chip_${lang.name.lowercase()}")
                    )
                }
            }
        }

        // Admin Announcement Banner (managed remotely via ARSHAD ADMIN PANEL)
        if (remoteConfig.announcementActive && remoteConfig.announcementMessage.isNotBlank()) {
            item {
                Surface(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = MintCardSurface,
                    border = BorderStroke(1.dp, EmeraldPrimary.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "Announcement",
                            tint = EmeraldPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = remoteConfig.announcementTitle.ifBlank { "SANAM AI Notice" },
                                style = MaterialTheme.typography.titleSmall,
                                color = EmeraldDeep
                            )
                            Text(
                                text = remoteConfig.announcementMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Optional Update Available Banner
        if (hasUpdate && !remoteConfig.mandatoryUpdate && !updateBannerDismissed) {
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberContainerLight),
                    border = BorderStroke(1.dp, AmberNotice.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Update available",
                                tint = AmberNotice
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Update Available • v${remoteConfig.latestVersionName}",
                                style = MaterialTheme.typography.titleSmall,
                                color = AmberNotice
                            )
                        }
                        if (remoteConfig.whatsNew.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = remoteConfig.whatsNew,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { UpdateHelper.launchSecureUpdate(context, remoteConfig) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Update Now")
                            }
                            TextButton(onClick = onDismissUpdateBanner) {
                                Text("Later", color = AmberNotice)
                            }
                        }
                    }
                }
            }
        }

        // Interactive 3D AI Girl & Cute Robot Stage
        item {
            CompanionStage(
                characterMode = characterMode,
                expression = expression,
                isSpeaking = voiceState.isSpeaking,
                isListening = voiceState.isListening,
                isThinking = isThinking,
                aiPowerActive = aiPowerActive,
                speechPulse = voiceState.speechPulse,
                micRmsLevel = voiceState.micRmsLevel,
                onCompanionTap = onCompanionTap,
                modifier = Modifier.widthIn(max = 600.dp)
            )
        }

        // Quick Remote Deck (Power, Mic, Speaker)
        item {
            Surface(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = SoftMintSurface,
                border = BorderStroke(1.dp, MintBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    QuickDeckChip(
                        icon = Icons.Rounded.PowerSettingsNew,
                        label = if (aiPowerActive) "AI ON" else "AI OFF",
                        active = aiPowerActive,
                        testTag = "quick_power_button",
                        onClick = onTogglePower
                    )
                    QuickDeckChip(
                        icon = if (voiceState.isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        label = if (voiceState.isListening) "Listening" else "Mic",
                        active = voiceState.isListening,
                        testTag = "quick_mic_button",
                        onClick = onToggleMic
                    )
                    QuickDeckChip(
                        icon = if (speakerEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        label = if (speakerEnabled) "Speaker" else "Muted",
                        active = speakerEnabled,
                        testTag = "quick_speaker_button",
                        onClick = onToggleSpeaker
                    )
                }
            }
        }

        // Primary Action Grid: AI Chat, Voice Assistant, Remote Control, WhatsApp, Gemini API Settings, Settings
        item {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeActionTile(
                        title = "AI Chat",
                        subtitle = "Urdu • Roman • EN",
                        icon = Icons.AutoMirrored.Rounded.Chat,
                        containerColor = EmeraldPrimary,
                        contentColor = PureWhite,
                        testTag = "home_chat_button",
                        onClick = onOpenChat,
                        modifier = Modifier.weight(1f)
                    )
                    HomeActionTile(
                        title = "Voice Assistant",
                        subtitle = if (remoteConfig.voiceEnabled) "Real-time Speech" else "Paused",
                        icon = Icons.Rounded.Mic,
                        containerColor = MintCardSurface,
                        contentColor = EmeraldDeep,
                        borderColor = MintBorder,
                        testTag = "home_voice_button",
                        onClick = onOpenVoice,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeActionTile(
                        title = "Remote Control",
                        subtitle = "AI, Volume & Modes",
                        icon = Icons.Rounded.SettingsRemote,
                        containerColor = PureWhite,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        borderColor = MintBorder,
                        testTag = "home_remote_button",
                        onClick = onOpenRemote,
                        modifier = Modifier.weight(1f)
                    )

                    // Preserved WhatsApp Button with authentic green branding & real WhatsApp service launch
                    if (remoteConfig.whatsappEnabled) {
                        HomeActionTile(
                            title = "WhatsApp",
                            subtitle = "Instant Support",
                            icon = Icons.Rounded.Whatsapp,
                            containerColor = WhatsAppGreen,
                            contentColor = PureWhite,
                            testTag = "home_whatsapp_button",
                            onClick = {
                                WhatsAppHelper.openWhatsAppSupport(
                                    context = context,
                                    phoneNumber = remoteConfig.whatsappSupportNumber,
                                    prefilledMessage = remoteConfig.whatsappDefaultMessage
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        HomeActionTile(
                            title = "Settings",
                            subtitle = "Profile & Updates",
                            icon = Icons.Rounded.Settings,
                            containerColor = PureWhite,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            borderColor = MintBorder,
                            testTag = "home_settings_tile_button",
                            onClick = onOpenSettings,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val keyBadge = when {
                        apiSettings.usePersonalKey && apiSettings.connectionStatus == ApiConnectionStatus.CONNECTED ->
                            "Personal Key Active"
                        apiSettings.hasSavedKey -> "Key Saved (${apiSettings.savedKeyHint})"
                        else -> "Cloud Gemini Ready"
                    }
                    HomeActionTile(
                        title = "Gemini API Settings",
                        subtitle = keyBadge,
                        icon = Icons.Rounded.Key,
                        containerColor = SoftMintSurface,
                        contentColor = EmeraldDeep,
                        borderColor = EmeraldPrimary.copy(alpha = 0.35f),
                        testTag = "home_api_settings_button",
                        onClick = onOpenApiSettings,
                        modifier = Modifier.weight(1f)
                    )
                    HomeActionTile(
                        title = "Settings",
                        subtitle = "Account & Updates",
                        icon = Icons.Rounded.Settings,
                        containerColor = PureWhite,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        borderColor = MintBorder,
                        testTag = "home_settings_button",
                        onClick = onOpenSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickDeckChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (active) EmeraldPrimary else PureWhite,
            contentColor = if (active) PureWhite else EmeraldDeep
        ),
        border = BorderStroke(1.dp, if (active) EmeraldPrimary else MintBorder),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun HomeActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color? = null,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(112.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = borderColor?.let { BorderStroke(1.dp, it) },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = if (containerColor == PureWhite || containerColor == SoftMintSurface || containerColor == MintCardSurface) {
                    EmeraldContainer
                } else {
                    PureWhite.copy(alpha = 0.22f)
                },
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (containerColor == PureWhite || containerColor == SoftMintSurface || containerColor == MintCardSurface) {
                            EmeraldPrimary
                        } else {
                            PureWhite
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.82f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
