package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val StudioColorScheme = darkColorScheme(
    primary = StudioGold,
    onPrimary = StudioBackground,
    primaryContainer = StudioGoldContainer,
    onPrimaryContainer = StudioGold,
    secondary = StudioSecondaryGold,
    onSecondary = StudioBackground,
    secondaryContainer = StudioCardElevated,
    onSecondaryContainer = StudioPrimaryText,
    tertiary = StudioGold,
    onTertiary = StudioBackground,
    background = StudioBackground,
    onBackground = StudioPrimaryText,
    surface = StudioSecondary,
    onSurface = StudioPrimaryText,
    surfaceVariant = StudioCard,
    onSurfaceVariant = StudioSecondaryText,
    surfaceContainerLowest = StudioBackground,
    surfaceContainerLow = StudioSecondary,
    surfaceContainer = StudioCard,
    surfaceContainerHigh = StudioCardElevated,
    outline = StudioBorder,
    outlineVariant = StudioGoldBorder,
    error = StudioError,
    onError = StudioBackground
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun AiStoryStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
