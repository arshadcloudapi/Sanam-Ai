package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SanamLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = TealAccent,
    onSecondary = PureWhite,
    secondaryContainer = TealContainer,
    onSecondaryContainer = OnTealContainer,
    tertiary = EmeraldBright,
    onTertiary = PureWhite,
    tertiaryContainer = MintCardSurface,
    onTertiaryContainer = EmeraldDeep,
    background = PureWhite,
    onBackground = InkDark,
    surface = PureWhite,
    onSurface = InkDark,
    surfaceVariant = SoftMintSurface,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = SoftMintSurface,
    surfaceContainer = MintCardSurface,
    surfaceContainerHigh = EmeraldContainer,
    outline = OutlineSubtle,
    outlineVariant = MintBorder,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorContainerLight
)

val SanamShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun SanamAiTheme(
    content: @Composable () -> Unit
) {
    // White & Green Light Theme by default as specified
    MaterialTheme(
        colorScheme = SanamLightColorScheme,
        typography = Typography,
        shapes = SanamShapes,
        content = content
    )
}
