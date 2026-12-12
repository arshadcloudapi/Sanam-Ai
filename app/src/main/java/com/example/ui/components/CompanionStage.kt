package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CharacterExpression
import com.example.data.model.CharacterMode
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldGlow
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.MintBorder
import com.example.ui.theme.MintCardSurface
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftMintSurface

@Composable
fun CompanionStage(
    characterMode: CharacterMode,
    expression: CharacterExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    aiPowerActive: Boolean,
    speechPulse: Float,
    micRmsLevel: Float,
    compact: Boolean = false,
    onCompanionTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "companion_idle")
    val floatOffset by infinite.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )
    val robotFloatOffset by infinite.animateFloat(
        initialValue = 4f,
        targetValue = -5f,
        animationSpec = infiniteRepeatable(
            animation = tween(1850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot_float_y"
    )
    val auraScale by animateFloatAsState(
        targetValue = when {
            isSpeaking -> 1.04f + (speechPulse * 0.12f)
            isListening -> 1.05f + (micRmsLevel * 0.16f)
            isThinking -> 1.04f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 350f),
        label = "aura_scale"
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            !aiPowerActive -> MaterialTheme.colorScheme.outline
            isListening -> EmeraldBright
            isSpeaking -> EmeraldPrimary
            isThinking -> EmeraldDeep
            else -> EmeraldPrimary
        },
        label = "status_color"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("companion_stage_card"),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.2.dp, MintBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(PureWhite, SoftMintSurface, PureWhite)
                    )
                )
        ) {
            // Subtle decorative ambient banner wave
            Image(
                painter = painterResource(id = R.drawable.img_sanam_banner_1797086366429),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 110.dp else 136.dp)
                    .alpha(0.32f),
                contentScale = ContentScale.Crop
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (compact) 14.dp else 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top expression status chip
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (aiPowerActive) EmeraldContainer else Color(0xFFF1F5F3),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val statusIcon = when {
                            !aiPowerActive -> Icons.Rounded.PowerSettingsNew
                            isListening -> Icons.Rounded.Hearing
                            isSpeaking -> Icons.Rounded.RecordVoiceOver
                            expression == CharacterExpression.MUTED -> Icons.Rounded.VolumeOff
                            else -> Icons.Rounded.AutoAwesome
                        }
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = expression.label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (aiPowerActive) EmeraldDeep else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3D AI Girl & Cute Robot Companion Stage
                val girlSize = if (compact) 128.dp else 164.dp
                val robotSize = if (compact) 92.dp else 112.dp

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCompanionTap() }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (characterMode == CharacterMode.DUO || characterMode == CharacterMode.AI_GIRL) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset(y = if (aiPowerActive) floatOffset.dp else 0.dp)
                        ) {
                            // Outer animated listening/talking halo
                            if (aiPowerActive && (isSpeaking || isListening || isThinking)) {
                                Box(
                                    modifier = Modifier
                                        .size(girlSize + 18.dp)
                                        .scale(auraScale)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.radialGradient(
                                                colors = listOf(
                                                    EmeraldGlow.copy(alpha = 0.34f),
                                                    EmeraldPrimary.copy(alpha = 0.06f),
                                                    Color.Transparent
                                                )
                                            )
                                        )
                                )
                            }

                            Surface(
                                shape = CircleShape,
                                color = PureWhite,
                                border = BorderStroke(
                                    width = if (isSpeaking || isListening) 3.dp else 2.dp,
                                    color = if (aiPowerActive) statusColor else MintBorder
                                ),
                                shadowElevation = 6.dp,
                                modifier = Modifier
                                    .size(girlSize)
                                    .alpha(if (aiPowerActive) 1f else 0.62f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_sanam_girl_1797086366335),
                                    contentDescription = "SANAM AI 3D Friendly Girl Companion",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Synchronized Speech / Mouth Movement Indicator Pill
                            if (aiPowerActive && isSpeaking) {
                                SpeechMouthSyncIndicator(
                                    pulse = speechPulse,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .offset(y = 8.dp)
                                )
                            } else if (aiPowerActive && isListening) {
                                ListeningWaveformBadge(
                                    rms = micRmsLevel,
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .offset(y = 8.dp)
                                )
                            }
                        }
                    }

                    if (characterMode == CharacterMode.DUO) {
                        Spacer(modifier = Modifier.width(10.dp))
                    }

                    if (characterMode == CharacterMode.DUO || characterMode == CharacterMode.ROBOT) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .offset(y = if (aiPowerActive) robotFloatOffset.dp else 0.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(26.dp),
                                color = PureWhite,
                                border = BorderStroke(1.8.dp, if (aiPowerActive) EmeraldBright.copy(alpha = 0.6f) else MintBorder),
                                shadowElevation = 5.dp,
                                modifier = Modifier
                                    .size(robotSize)
                                    .alpha(if (aiPowerActive) 1f else 0.62f)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_sanam_robot_1797086364939),
                                    contentDescription = "SANAM Cute AI Robot Companion",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Cute Robot status LED dot
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (aiPowerActive) EmeraldGlow else Color.Gray)
                                    .border(1.5.dp, PureWhite, CircleShape)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = if (aiPowerActive) {
                        "Tap SANAM or Buddy Bot to say Salam"
                    } else {
                        "AI Assistant is paused • Tap Start AI in Remote"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpeechMouthSyncIndicator(
    pulse: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = EmeraldPrimary,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val heights = listOf(
                8.dp + (10.dp * pulse),
                12.dp + (14.dp * pulse),
                7.dp + (12.dp * (1f - pulse * 0.4f)),
                10.dp + (12.dp * pulse)
            )
            heights.forEach { barH ->
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .height(barH)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PureWhite)
                )
            }
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "Speaking",
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ListeningWaveformBadge(
    rms: Float,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = EmeraldDeep,
        shadowElevation = 4.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = EmeraldGlow,
                modifier = Modifier
                    .size(16.dp)
                    .scale(1f + rms * 0.28f)
            )
            Text(
                text = "Listening",
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SanamBrandLogo(
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = EmeraldPrimary,
            shadowElevation = 2.dp,
            modifier = Modifier.size(40.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.sanam_icon_fg_1797086364844),
                contentDescription = "SANAM AI Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "SANAM",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MintCardSurface,
                    border = BorderStroke(1.dp, MintBorder)
                ) {
                    Text(
                        text = "AI",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
