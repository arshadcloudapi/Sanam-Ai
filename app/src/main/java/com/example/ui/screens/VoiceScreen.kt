package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterMode
import com.example.data.model.SanamLanguage
import com.example.ui.components.CompanionStage
import com.example.ui.theme.AmberContainerLight
import com.example.ui.theme.AmberNotice
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MintBorder
import com.example.ui.theme.MintCardSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMintSurface
import com.example.voice.VoiceEngineState

@Composable
fun VoiceScreen(
    characterMode: CharacterMode,
    expression: CharacterExpression,
    selectedLanguage: SanamLanguage,
    voiceState: VoiceEngineState,
    isThinking: Boolean,
    aiPowerActive: Boolean,
    speakerEnabled: Boolean,
    lastAssistantReply: String,
    streamingReply: String,
    voiceFeatureEnabled: Boolean,
    onStartListening: () -> Unit,
    onStopListening: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onStopSpeaking: () -> Unit,
    onCompanionTap: () -> Unit,
    onClearVoiceError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var permissionDenied by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionDenied = !granted
        if (granted) {
            onStartListening()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(PureWhite)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "SANAM Voice Assistant",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${voiceState.activeVoiceName} • ${selectedLanguage.nativeLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldPrimary
                    )
                }
            }

            if (!voiceFeatureEnabled) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberContainerLight,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Voice Assistant has been paused by the administrator.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberNotice,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            CompanionStage(
                characterMode = characterMode,
                expression = expression,
                isSpeaking = voiceState.isSpeaking,
                isListening = voiceState.isListening,
                isThinking = isThinking,
                aiPowerActive = aiPowerActive,
                speechPulse = voiceState.speechPulse,
                micRmsLevel = voiceState.micRmsLevel,
                onCompanionTap = onCompanionTap
            )

            // Live Speech Transcript or Latest Response
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = SoftMintSurface),
                border = BorderStroke(1.dp, MintBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = when {
                            voiceState.isListening -> "Listening (${selectedLanguage.nativeLabel})..."
                            isThinking -> "SANAM AI is thinking..."
                            voiceState.isSpeaking -> "SANAM AI is speaking..."
                            else -> "Latest Voice Response"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldDeep,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val displayBody = when {
                        voiceState.isListening && voiceState.partialTranscript.isNotBlank() ->
                            "\"${voiceState.partialTranscript}\""
                        voiceState.isListening ->
                            "Speak clearly into your microphone now..."
                        streamingReply.isNotBlank() -> streamingReply
                        lastAssistantReply.isNotBlank() -> lastAssistantReply
                        else -> selectedLanguage.greeting
                    }
                    Text(
                        text = displayBody,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            if (permissionDenied) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MintCardSurface,
                    border = BorderStroke(1.dp, MintBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Microphone access is required for real-time voice conversation.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            }
                        ) {
                            Text("Allow", color = EmeraldPrimary)
                        }
                    }
                }
            }

            if (!voiceState.voiceError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = voiceState.voiceError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onClearVoiceError) {
                            Text("OK")
                        }
                    }
                }
            }

            // Primary Voice Controls: Start Listening / Stop Listening + Voice Interruption
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        if (voiceState.isListening) {
                            onStopListening()
                        } else {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                permissionDenied = false
                                onStartListening()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                    },
                    enabled = voiceFeatureEnabled,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState.isListening) EmeraldDeep else EmeraldPrimary,
                        contentColor = PureWhite
                    ),
                    contentPadding = PaddingValues(vertical = 16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("voice_listen_button")
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            voiceState.isListening -> "Stop Listening"
                            voiceState.isSpeaking -> "Interrupt & Speak"
                            else -> "Start Listening"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = onToggleSpeaker,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.2.dp, MintBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (speakerEnabled) PureWhite else MintCardSurface,
                        contentColor = EmeraldDeep
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    modifier = Modifier.testTag("voice_mute_button")
                ) {
                    Icon(
                        imageVector = if (speakerEnabled) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        contentDescription = if (speakerEnabled) "Mute Speaker" else "Unmute Speaker"
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (speakerEnabled) "Mute" else "Unmute")
                }
            }

            if (voiceState.isSpeaking) {
                OutlinedButton(
                    onClick = onStopSpeaking,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, EmeraldPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_stop_speaking_button")
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, tint = EmeraldPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Stop AI Speaking", color = EmeraldPrimary)
                }
            }
        }
    }
}
