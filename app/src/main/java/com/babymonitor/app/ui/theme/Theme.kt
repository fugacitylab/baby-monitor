package com.babymonitor.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val MidnightBg = Color(0xFF090E1A)
val MidnightSurface = Color(0xFF131B2E)
val MidnightSurfaceVariant = Color(0xFF1A2540)
val MidnightBorder = Color(0xFF263557)
val MoonbeamAmber = Color(0xFFFBBF24)
val SkyTeal = Color(0xFF38BDF8)
val SereneEmerald = Color(0xFF34D399)
val SoftCoral = Color(0xFFFB7185)
val TextPrimary = Color(0xFFF1F5F9)
val TextSecondary = Color(0xFF94A3B8)

private val BabyMonitorDarkColors = darkColorScheme(
    primary = SkyTeal,
    onPrimary = Color(0xFF061B2B),
    secondary = MoonbeamAmber,
    onSecondary = Color(0xFF241A02),
    tertiary = SereneEmerald,
    background = MidnightBg,
    onBackground = TextPrimary,
    surface = MidnightSurface,
    onSurface = TextPrimary,
    surfaceVariant = MidnightSurfaceVariant,
    onSurfaceVariant = TextSecondary,
    outline = MidnightBorder,
    error = SoftCoral,
    onError = Color(0xFF2A050D)
)

@Composable
fun BabyMonitorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BabyMonitorDarkColors,
        content = content
    )
}
