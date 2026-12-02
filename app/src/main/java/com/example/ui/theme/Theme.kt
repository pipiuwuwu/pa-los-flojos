package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = OnCyan,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = Color(0xFFB3F7FF),
    secondary = FishGold,
    onSecondary = OnFishGold,
    secondaryContainer = FishGoldContainer,
    onSecondaryContainer = Color(0xFFFFDF99),
    tertiary = NatesCrimson,
    onTertiary = Color.White,
    tertiaryContainer = NatesCrimsonContainer,
    onTertiaryContainer = Color(0xFFFFD9DF),
    background = AbyssBackground,
    onBackground = TextPrimaryDark,
    surface = AbyssSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = AbyssSurfaceVariant,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = AbyssSurfaceHigh,
    outline = AbyssOutline
)

private val LightColorScheme = lightColorScheme(
    primary = LightCyan,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCCF3FF),
    onPrimaryContainer = Color(0xFF001F27),
    secondary = LightGold,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE5B5),
    onSecondaryContainer = Color(0xFF2A1800),
    tertiary = LightCrimson,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFD9DF),
    onTertiaryContainer = Color(0xFF3F0010),
    background = LightBackground,
    onBackground = Color(0xFF0F172A),
    surface = LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1)
)

@Composable
fun AutoPulsoTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme || isSystemInDarkTheme()) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
