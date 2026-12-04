package com.vpnsentinel.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val ObsidianBg = Color(0xFF0A0E14)
val SlateSurface = Color(0xFF121821)
val CardBg = Color(0xFF182230)
val BorderSubtle = Color(0xFF263345)
val CyanAccent = Color(0xFF06B6D4)
val EmeraldSafe = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val CrimsonAlert = Color(0xFFEF4444)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)

private val SentinelDarkScheme = darkColorScheme(
    primary = CyanAccent,
    onPrimary = Color(0xFF042F38),
    secondary = EmeraldSafe,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = CardBg,
    onSurfaceVariant = TextSecondary,
    error = CrimsonAlert
)

@Composable
fun VpnSentinelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SentinelDarkScheme,
        content = content
    )
}
