package com.zul3.pixpress.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Teal = Color(0xFF0E7C6B)
val TealDark = Color(0xFF0A5A4E)
val Coral = Color(0xFFFF7A59)
val Cream = Color(0xFFFFF8F0)

private val Light = lightColorScheme(
    primary = Teal, onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFE8), onPrimaryContainer = Color(0xFF00382F),
    secondary = Coral, onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE1D8), onSecondaryContainer = Color(0xFF5A1A08),
    background = Cream, onBackground = Color(0xFF1C1B1A),
    surface = Cream, onSurface = Color(0xFF1C1B1A),
    surfaceVariant = Color(0xFFF1EAE1), onSurfaceVariant = Color(0xFF5C5650),
    surfaceContainer = Color(0xFFF7F0E8), surfaceContainerHigh = Color(0xFFF1EAE1),
    error = Color(0xFFC62828), errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    outlineVariant = Color(0xFFDCD3C8),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF6FD6C2), onPrimary = Color(0xFF00382F),
    primaryContainer = TealDark, onPrimaryContainer = Color(0xFFCDEFE8),
    secondary = Color(0xFFFFAB91), onSecondary = Color(0xFF5A1A08),
    secondaryContainer = Color(0xFF7A2E17), onSecondaryContainer = Color(0xFFFFE1D8),
    background = Color(0xFF141312), onBackground = Color(0xFFEDE6DF),
    surface = Color(0xFF141312), onSurface = Color(0xFFEDE6DF),
    surfaceVariant = Color(0xFF2A2725), onSurfaceVariant = Color(0xFFCFC6BC),
    surfaceContainer = Color(0xFF1E1C1B), surfaceContainerHigh = Color(0xFF2A2725),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    outlineVariant = Color(0xFF48443F),
)

@Composable
fun PixPressTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
