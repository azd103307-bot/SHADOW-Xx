package com.shadowx.queen.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Background = Color(0xFF140B2B)
private val Surface = Color(0xFF211638)
private val Gold = Color(0xFFF2C66D)
private val Pink = Color(0xFFF08AB7)
private val Teal = Color(0xFF62D6C7)

@Composable
fun QueenTheme(
    accentName: String = "gold",
    content: @Composable () -> Unit
) {
    val accent = when (accentName) {
        "pink" -> Pink
        "teal" -> Teal
        else -> Gold
    }
    val scheme = darkColorScheme(
        primary = accent,
        onPrimary = Color(0xFF24162A),
        secondary = Pink,
        onSecondary = Color(0xFF28142A),
        background = Background,
        onBackground = Color(0xFFFFF8FF),
        surface = Surface,
        onSurface = Color(0xFFFFF8FF),
        surfaceVariant = Color(0xFF302147),
        onSurfaceVariant = Color(0xFFD8CDE7),
        outline = Color(0xFF8D7CA6)
    )

    MaterialTheme(
        colorScheme = scheme,
        typography = Typography(),
        content = content
    )
}
