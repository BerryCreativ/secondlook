package com.berrycreative.secondlook.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF14161F)
private val Teal = Color(0xFF0F8B8D)
private val TealLight = Color(0xFF5FD3D4)

private val Light = lightColorScheme(primary = Teal, secondary = Color(0xFF3D5A80), background = Color(0xFFF7F8FA), surface = Color.White)
private val Dark = darkColorScheme(primary = TealLight, secondary = Color(0xFF98C1D9), background = Ink, surface = Color(0xFF1E2130))

@Composable
fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Dark else Light, typography = Typography(), content = content)
}
