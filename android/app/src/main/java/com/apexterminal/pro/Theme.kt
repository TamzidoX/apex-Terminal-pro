package com.apexterminal.pro

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ObsidianColors {
    val Background = Color(0xFF0B0E14)
    val Surface = Color(0xFF131722)
    val Elevated = Color(0xFF1E222D)
    val Border = Color(0xFF2A2E39)
    val WinBuy = Color(0xFF089981)
    val LossSell = Color(0xFFF23645)
    val Primary = Color(0xFF2962FF)
    val SmcPurple = Color(0xFF8B5CF6)
    val TextPrimary = Color(0xFFE6EDF3)
    val TextSecondary = Color(0xFF8B949E)
    val WarningAmber = Color(0xFFF59E0B)
}

private val ObsidianDarkScheme = darkColorScheme(
    primary = ObsidianColors.Primary,
    secondary = ObsidianColors.SmcPurple,
    background = ObsidianColors.Background,
    surface = ObsidianColors.Surface,
    surfaceVariant = ObsidianColors.Elevated,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = ObsidianColors.TextPrimary,
    onSurface = ObsidianColors.TextPrimary,
    onSurfaceVariant = ObsidianColors.TextSecondary,
    outline = ObsidianColors.Border,
    error = ObsidianColors.LossSell
)

val TabularNumberStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontFeatureSettings = "tnum",
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    color = ObsidianColors.TextPrimary
)

@Composable
fun ApexTerminalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ObsidianDarkScheme,
        content = content
    )
}
