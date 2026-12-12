package com.alex.remihub.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF9BD7DD), onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF17454D), onPrimaryContainer = Color(0xFFC5EDF0),
    secondary = Color(0xFFBBCBD0), onSecondary = Color(0xFF25363B),
    secondaryContainer = Color(0xFF35474D), onSecondaryContainer = Color(0xFFD7E6EA),
    tertiary = Color(0xFFD7C39B), onTertiary = Color(0xFF3B2F12),
    tertiaryContainer = Color(0xFF514427), onTertiaryContainer = Color(0xFFF5E3B7),
    background = Color(0xFF101B20), onBackground = Color(0xFFE3EAEC),
    surface = Color(0xFF19272D), onSurface = Color(0xFFE3EAEC),
    surfaceVariant = Color(0xFF2B3A40), onSurfaceVariant = Color(0xFFC1CDD0),
    outline = Color(0xFF8B9DA1)
)

private val LightColorScheme = lightColorScheme(
    primary = DeepSea, onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EBED), onPrimaryContainer = Color(0xFF10434C),
    secondary = Color(0xFF50676C), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEAEC), onSecondaryContainer = Color(0xFF213E44),
    tertiary = Color(0xFF79602E), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF6E8C9), onTertiaryContainer = Color(0xFF554015),
    background = Paper, onBackground = Ink,
    surface = Color.White, onSurface = Ink,
    surfaceVariant = Mist, onSurfaceVariant = Color(0xFF465B61),
    outline = Color(0xFF71878D)
)

@Composable
fun RemiHubTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Dynamic color is available on Android 12+
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
