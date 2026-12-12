package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterMode
import com.example.data.model.InteractionMode
import com.example.ui.components.CompanionStage
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MintBorder
import com.example.ui.theme.MintCardSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMintSurface
import com.example.voice.VoiceEngineState
import kotlin.math.roundToInt

@Composable
fun RemoteControlScreen(
    characterMode: CharacterMode,
    expression: CharacterExpression,
    voiceState: VoiceEngineState,
    isThinking: Boolean,
    aiPowerActive: Boolean,
    speakerEnabled: Boolean,
    interactionMode: InteractionMode,
    volumeRatio: Float,
    speechRate: Float,
    onStartAi: () -> Unit,
    onStopAi: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onSelectInteractionMode: (InteractionMode) -> Unit,
    onSelectCharacterMode: (CharacterMode) -> Unit,
    onTriggerGreeting: () -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onCompanionTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) onToggleMic()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 580.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "SANAM Remote Control",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )

            CompanionStage(
                characterMode = characterMode,
                expression = expression,
                isSpeaking = voiceState.isSpeaking,
                isListening = voiceState.isListening,
                isThinking = isThinking,
                aiPowerActive = aiPowerActive,
                speechPulse = voiceState.speechPulse,
                micRmsLevel = voiceState.micRmsLevel,
                compact = true,
                onCompanionTap = onCompanionTap
            )

            // Hardware Remote Console Card
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(containerColor = SoftMintSurface),
                border = BorderStroke(1.2.dp, MintBorder),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Start AI / Stop AI Power Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = onStartAi,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (aiPowerActive) EmeraldPrimary else PureWhite,
                                contentColor = if (aiPowerActive) PureWhite else EmeraldDeep
                            ),
                            border = if (aiPowerActive) null else BorderStroke(1.dp, MintBorder),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_start_ai_button")
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start AI", fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            onClick = onStopAi,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!aiPowerActive) MaterialTheme.colorScheme.error else PureWhite,
                                contentColor = if (!aiPowerActive) PureWhite else MaterialTheme.colorScheme.error
                            ),
                            border = if (!aiPowerActive) null else BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_stop_ai_button")
                        ) {
                            Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stop AI", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Microphone ON/OFF & Speaker ON/OFF
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onToggleMic()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (voiceState.isListening) EmeraldContainer else PureWhite,
                                contentColor = EmeraldDeep
                            ),
                            border = BorderStroke(
                                1.2.dp,
                                if (voiceState.isListening) EmeraldPrimary else MintBorder
                            ),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_mic_button")
                        ) {
                            Icon(
                                imageVector = if (voiceState.isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (voiceState.isListening) "Mic ON" else "Mic OFF")
                        }

                        OutlinedButton(
                            onClick = onToggleSpeaker,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (speakerEnabled) EmeraldContainer else PureWhite,
                                contentColor = EmeraldDeep
                            ),
                            border = BorderStroke(
                                1.2.dp,
                                if (speakerEnabled) EmeraldPrimary else MintBorder
                            ),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("remote_speaker_button")
                        ) {
                            Icon(
                                imageVector = if (speakerEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (speakerEnabled) "Speaker ON" else "Speaker OFF")
                        }
                    }

                    // Real Android Audio Volume Control
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PureWhite,
                        border = BorderStroke(1.dp, MintBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Device Volume",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "${(volumeRatio * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = EmeraldPrimary
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { onVolumeChange((volumeRatio - 0.1f).coerceIn(0f, 1f)) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Volume Down", tint = EmeraldDeep)
                                }
                                Slider(
                                    value = volumeRatio,
                                    onValueChange = onVolumeChange,
                                    colors = SliderDefaults.colors(
                                        thumbColor = EmeraldPrimary,
                                        activeTrackColor = EmeraldPrimary,
                                        inactiveTrackColor = EmeraldContainer
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("remote_volume_slider")
                                )
                                IconButton(
                                    onClick = { onVolumeChange((volumeRatio + 0.1f).coerceIn(0f, 1f)) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Volume Up", tint = EmeraldDeep)
                                }
                            }
                        }
                    }

                    // Voice Mode / Text Mode Toggle
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PureWhite,
                        border = BorderStroke(1.dp, MintBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "Interaction Mode",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilterChip(
                                    selected = interactionMode == InteractionMode.VOICE,
                                    onClick = { onSelectInteractionMode(InteractionMode.VOICE) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.RecordVoiceOver,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text("Voice Mode") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = PureWhite,
                                        selectedLeadingIconColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("remote_voice_mode_chip")
                                )
                                FilterChip(
                                    selected = interactionMode == InteractionMode.TEXT,
                                    onClick = { onSelectInteractionMode(InteractionMode.TEXT) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Chat,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    label = { Text("Text Mode") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldPrimary,
                                        selectedLabelColor = PureWhite,
                                        selectedLeadingIconColor = PureWhite
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("remote_text_mode_chip")
                                )
                            }
                        }
                    }

                    // AI Character Controls
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = PureWhite,
                        border = BorderStroke(1.dp, MintBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "AI Character Controls",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CharacterMode.entries.forEach { mode ->
                                    val selected = mode == characterMode
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectCharacterMode(mode) },
                                        label = {
                                            Text(
                                                text = when (mode) {
                                                    CharacterMode.DUO -> "Duo"
                                                    CharacterMode.AI_GIRL -> "AI Girl"
                                                    CharacterMode.ROBOT -> "Robot"
                                                },
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (mode == CharacterMode.ROBOT) {
                                                    Icons.Rounded.SmartToy
                                                } else {
                                                    Icons.Rounded.AutoAwesome
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldPrimary,
                                            selectedLabelColor = PureWhite,
                                            selectedLeadingIconColor = PureWhite,
                                            containerColor = MintCardSurface
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Voice Speed", style = MaterialTheme.typography.bodyMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0.85f to "Slow", 1.0f to "Normal", 1.2f to "Fast").forEach { (rate, label) ->
                                        val active = kotlin.math.abs(speechRate - rate) < 0.05f
                                        Surface(
                                            shape = CircleShape,
                                            color = if (active) EmeraldPrimary else MintCardSurface,
                                            onClick = { onSpeechRateChange(rate) }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (active) PureWhite else EmeraldDeep,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = onTriggerGreeting,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("remote_greet_button")
                            ) {
                                Text("Wave & Speak Greeting")
                            }
                        }
                    }
                }
            }
        }
    }
}
