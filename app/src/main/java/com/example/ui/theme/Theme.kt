package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FelsgriffColorScheme = darkColorScheme(
    primary = SafetyOrange,
    onPrimary = ChalkWhite,
    primaryContainer = ColorTokens.PrimaryContainer,
    onPrimaryContainer = ChalkWhite,
    secondary = CarabinerGold,
    onSecondary = SlateDeep,
    secondaryContainer = SlateCard,
    onSecondaryContainer = ChalkWhite,
    tertiary = AlpinePine,
    onTertiary = ChalkWhite,
    background = SlateDeep,
    onBackground = ChalkWhite,
    surface = SlateSurface,
    onSurface = ChalkWhite,
    surfaceVariant = SlateCard,
    onSurfaceVariant = SandMuted,
    outline = SlateBorder,
    error = GripOverhang,
    onError = ChalkWhite
)

private object ColorTokens {
    val PrimaryContainer = androidx.compose.ui.graphics.Color(0xFF4B2818)
}

val FelsgriffShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FelsgriffTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = FelsgriffColorScheme,
        typography = Typography,
        shapes = FelsgriffShapes,
        content = content
    )
}
