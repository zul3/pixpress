package com.zul3.pixpress.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** PixPress brand: night violet with a cyan to pink glow. */
val Night = Color(0xFF1B1446)
val Grape = Color(0xFF3A1C8C)
val Violet = Color(0xFF6C3BFF)
val Pink = Color(0xFFFF4F81)
val Cyan = Color(0xFF22D3EE)
val Gold = Color(0xFFFFD166)
val Mist = Color(0xFFF7F5FF)

/** The logo's glow, for hero cards and badges. */
val BrandGlow = Brush.linearGradient(listOf(Night, Grape, Violet))
val AccentGlow = Brush.linearGradient(listOf(Cyan, Color(0xFFA78BFA), Pink))

private val Light = lightColorScheme(
    primary = Violet, onPrimary = Color.White,
    primaryContainer = Color(0xFFE6DEFF), onPrimaryContainer = Color(0xFF21005D),
    secondary = Pink, onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2), onSecondaryContainer = Color(0xFF3F0018),
    tertiary = Color(0xFF0891B2), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCFF6FC), onTertiaryContainer = Color(0xFF00363F),
    background = Mist, onBackground = Color(0xFF1A1730),
    surface = Mist, onSurface = Color(0xFF1A1730),
    surfaceVariant = Color(0xFFECE8F8), onSurfaceVariant = Color(0xFF55506B),
    surfaceContainer = Color(0xFFF0EDFA), surfaceContainerHigh = Color(0xFFE9E5F6),
    error = Color(0xFFC62828), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    outlineVariant = Color(0xFFD6D0EA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB9A4FF), onPrimary = Color(0xFF2A0A78),
    primaryContainer = Grape, onPrimaryContainer = Color(0xFFE6DEFF),
    secondary = Color(0xFFFF8FAE), onSecondary = Color(0xFF5E0027),
    secondaryContainer = Color(0xFF7A1238), onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = Color(0xFF67E8F9), onTertiary = Color(0xFF00363F),
    tertiaryContainer = Color(0xFF0E4F5C), onTertiaryContainer = Color(0xFFCFF6FC),
    background = Color(0xFF0F0C20), onBackground = Color(0xFFE8E4F7),
    surface = Color(0xFF0F0C20), onSurface = Color(0xFFE8E4F7),
    surfaceVariant = Color(0xFF26213D), onSurfaceVariant = Color(0xFFC9C3DE),
    surfaceContainer = Color(0xFF1A1630), surfaceContainerHigh = Color(0xFF231E3B),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    outlineVariant = Color(0xFF3D3757),
)

@Composable
fun PixPressTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
