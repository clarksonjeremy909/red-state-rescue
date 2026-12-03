package com.redstaterescue.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Red = Color(0xFFFF5252)
private val RedDark = Color(0xFFB71C1C)
private val Teal = Color(0xFF00C896)

private val DarkColors = darkColorScheme(
    primary = Red,
    secondary = Teal,
    background = Color(0xFF101014),
    surface = Color(0xFF1A1A20),
    error = Color(0xFFFF6E6E),
)

private val LightColors = lightColorScheme(
    primary = RedDark,
    secondary = Teal,
)

@Composable
fun RescueTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
