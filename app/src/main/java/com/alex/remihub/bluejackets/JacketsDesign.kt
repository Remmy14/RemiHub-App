package com.alex.remihub.bluejackets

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

internal val UnionBlue = Color(0xFF002654)
internal val JacketsRed = Color(0xFFCE1126)
internal val Ice = Color(0xFFF3F6FA)
internal val Steel = Color(0xFF9AA9B9)

// Keep this module's established type scale independent of the RemiHub shell refresh.
private val JacketsBaseTypography = Typography(
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp)
)

private val LightJacketsColors = lightColorScheme(
    primary = UnionBlue,
    onPrimary = Color.White,
    secondary = JacketsRed,
    onSecondary = Color.White,
    background = Ice,
    onBackground = Color(0xFF14263C),
    surface = Color.White,
    onSurface = Color(0xFF14263C),
    surfaceVariant = Color(0xFFE6EDF4),
    onSurfaceVariant = Color(0xFF46576B),
    outline = Color(0xFF8292A4),
    error = Color(0xFFB00020)
)

private val DarkJacketsColors = darkColorScheme(
    primary = Color(0xFF9FC7F3),
    onPrimary = UnionBlue,
    secondary = Color(0xFFFF7886),
    onSecondary = Color(0xFF4F0010),
    background = Color(0xFF081A30),
    onBackground = Color(0xFFF4F7FC),
    surface = Color(0xFF122A47),
    onSurface = Color(0xFFF4F7FC),
    surfaceVariant = Color(0xFF213B59),
    onSurfaceVariant = Color(0xFFC7D6E7),
    outline = Color(0xFF93A9BF),
    error = Color(0xFFFF8A95)
)

@Composable
internal fun JacketsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkJacketsColors else LightJacketsColors,
        typography = JacketsBaseTypography.copy(
            displaySmall = TextStyle(fontSize = 40.sp, lineHeight = 43.sp, fontWeight = FontWeight.Black),
            headlineMedium = TextStyle(fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold),
            titleLarge = TextStyle(fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold),
            titleMedium = TextStyle(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold),
            labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
        ),
        content = content
    )
}
