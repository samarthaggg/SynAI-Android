package com.samartha.synai.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

val Violet = Color(0xFF7C5CFF)
val Cyan = Color(0xFF19C9E8)
val Ink = Color(0xFF0B0B14)
val Panel = Color(0xFF14141F)
val PanelHi = Color(0xFF1E1E2D)

val BrandBrush = Brush.linearGradient(listOf(Violet, Cyan))
val BubbleBrush = Brush.linearGradient(listOf(Color(0xFF6C4DFF), Color(0xFF3D7BFF)))

private val Dark = darkColorScheme(
    primary = Violet, onPrimary = Color.White,
    secondary = Cyan, onSecondary = Ink,
    background = Ink, onBackground = Color(0xFFECECF5),
    surface = Panel, onSurface = Color(0xFFECECF5),
    surfaceVariant = PanelHi, onSurfaceVariant = Color(0xFFB4B4C7),
    outline = Color(0xFF3A3A50), error = Color(0xFFFF6B7A),
)

@Composable
fun SynAITheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Dark, content = content)
}
