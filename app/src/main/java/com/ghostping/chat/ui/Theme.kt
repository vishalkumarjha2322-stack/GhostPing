package com.ghostping.chat.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object GhostColors {
    val Background = Color(0xFF0B141A)
    val Surface = Color(0xFF1F2C34)
    val SurfaceElevated = Color(0xFF233138)
    val InputBg = Color(0xFF2A3942)
    val OutgoingBubble = Color(0xFF005C4B)
    val IncomingBubble = Color(0xFF202C33)
    val Accent = Color(0xFF00A884)
    val OnlineGreen = Color(0xFF25D366)
    val TickBlue = Color(0xFF53BDEB)
    val TextPrimary = Color(0xFFE9EDEF)
    val TextSecondary = Color(0xFF8696A0)
    val Danger = Color(0xFFF15C6D)
    val Divider = Color(0xFF222E35)
    val ReplyBg = Color(0x33000000)
}

private val GhostDarkScheme = darkColorScheme(
    primary = GhostColors.Accent,
    onPrimary = Color.Black,
    background = GhostColors.Background,
    onBackground = GhostColors.TextPrimary,
    surface = GhostColors.Surface,
    onSurface = GhostColors.TextPrimary,
    surfaceVariant = GhostColors.SurfaceElevated,
    onSurfaceVariant = GhostColors.TextSecondary,
    error = GhostColors.Danger
)

@Composable
fun GhostPingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GhostDarkScheme,
        content = content
    )
}
