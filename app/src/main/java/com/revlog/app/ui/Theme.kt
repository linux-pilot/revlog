package com.revlog.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.revlog.app.domain.Status

/** Filled buttons keep one blue in both themes. White text on it has a contrast of 4.7 to 1. */
val ButtonBlue = Color(0xFF0071E3)

private val Light = lightColorScheme(
    primary = Color(0xFF0066CC), onPrimary = Color.White,
    primaryContainer = Color(0xFFE3EFFC), onPrimaryContainer = Color(0xFF003E7E),
    secondary = Color(0xFF6E6E73), onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3EFFC), onSecondaryContainer = Color(0xFF003E7E),
    background = Color(0xFFF5F5F7), onBackground = Color(0xFF1D1D1F),
    surface = Color.White, onSurface = Color(0xFF1D1D1F),
    surfaceVariant = Color(0xFFE8E8ED), onSurfaceVariant = Color(0xFF66666B),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF5F5F7),
    surfaceContainer = Color.White, surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFE8E8ED),
    outline = Color(0xFF86868B), outlineVariant = Color(0xFFD2D2D7),
    error = Color(0xFFD70015), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF409CFF), onPrimary = Color.Black,
    primaryContainer = Color(0xFF00305F), onPrimaryContainer = Color(0xFFD5E8FF),
    secondary = Color(0xFFA1A1A6), onSecondary = Color.Black,
    secondaryContainer = Color(0xFF00305F), onSecondaryContainer = Color(0xFFD5E8FF),
    background = Color.Black, onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF1D1D1F), onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF2C2C2E), onSurfaceVariant = Color(0xFFA1A1A6),
    surfaceContainerLowest = Color(0xFF636366), surfaceContainerLow = Color(0xFF0B0B0C),
    surfaceContainer = Color(0xFF1D1D1F), surfaceContainerHigh = Color(0xFF1D1D1F),
    surfaceContainerHighest = Color(0xFF2C2C2E),
    outline = Color(0xFF86868B), outlineVariant = Color(0xFF424245),
    error = Color(0xFFFF6961), onError = Color.Black,
)

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight)

/** Few sizes, nothing smaller than 15sp except the date picker's own labels. */
private val Type = Typography(
    displaySmall = style(44, 50, FontWeight.SemiBold),
    headlineLarge = style(32, 38, FontWeight.SemiBold),
    headlineSmall = style(24, 30, FontWeight.SemiBold),
    titleLarge = style(19, 25),
    titleMedium = style(17, 23, FontWeight.SemiBold),
    titleSmall = style(17, 23, FontWeight.Medium),
    bodyLarge = style(17, 25),
    bodyMedium = style(17, 25),
    bodySmall = style(15, 21),
    labelLarge = style(17, 23),
)

@Composable
fun RevLogTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)

@Composable
fun Status.color(): Color {
    val dark = isSystemInDarkTheme()
    return when (this) {
        Status.OVERDUE -> MaterialTheme.colorScheme.error
        Status.DUE -> if (dark) Color(0xFFFFB340) else Color(0xFFB64400)
        Status.DUE_SOON -> if (dark) Color(0xFFFFD426) else Color(0xFF7A5C00)
        Status.DONE -> if (dark) Color(0xFF30DB5B) else Color(0xFF007A09)
        Status.OK, Status.UNKNOWN, Status.NOT_SET -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}
