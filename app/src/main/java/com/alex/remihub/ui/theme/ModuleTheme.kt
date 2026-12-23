package com.alex.remihub.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private data class Identity(val light: Color, val dark: Color, val darkInk: Color = Color(0xFF172A35))

private fun identityFor(route: String): Identity = when {
    route.startsWith("vehicles") -> Identity(Color(0xFF9A3B25), Color(0xFFFFB59D))
    route.startsWith("christmas") -> Identity(Color(0xFF16664C), Color(0xFF91DABC))
    route.startsWith("plex") -> Identity(Color(0xFF6550A4), Color(0xFFCBBBFF))
    route.startsWith("adventures") -> Identity(Color(0xFF426B38), Color(0xFFB4D99E))
    route.startsWith("service_health") || route.startsWith("agent") || route.startsWith("rh_storage") ->
        Identity(Color(0xFF205D76), Color(0xFFA0D3EB))
    route.startsWith("finance") || route.startsWith("kids_investing") ->
        Identity(Color(0xFF29664F), Color(0xFFA1D9B6))
    route.startsWith("fitness") || route.startsWith("weightlifting") || route.startsWith("drink_tracker") ->
        Identity(Color(0xFF8A4637), Color(0xFFFFB4A2))
    route.startsWith("speedtest") || route.startsWith("autologin") ->
        Identity(Color(0xFF355F9A), Color(0xFFAECAFF))
    route.startsWith("weather") || route.startsWith("pool_monitor") || route.startsWith("fieldwatch") ->
        Identity(Color(0xFF176486), Color(0xFF91D3F3))
    route.startsWith("mead") -> Identity(Color(0xFF815B18), Color(0xFFF4CF83))
    route.startsWith("humidor") -> Identity(Color(0xFF77522E), Color(0xFFE9C697))
    route.startsWith("spotify") -> Identity(Color(0xFF206A4E), Color(0xFF8FDCB5))
    route.startsWith("race_day") -> Identity(Color(0xFF9B3A31), Color(0xFFFFB4AA))
    route.startsWith("autographs") -> Identity(Color(0xFF705798), Color(0xFFD9BEFF))
    else -> Identity(DeepSea, Color(0xFF9BD7DD))
}

/** A restrained accent for each module; feature layouts remain free to express their own identity. */
@Composable
fun ModuleTheme(route: String, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val identity = identityFor(route)
    val dark = isSystemInDarkTheme()
    val accent = if (dark) identity.dark else identity.light
    MaterialTheme(
        colorScheme = base.copy(
            primary = accent,
            onPrimary = if (dark) identity.darkInk else Color.White,
            primaryContainer = lerp(base.primaryContainer, accent, 0.18f),
            onPrimaryContainer = if (dark) Color.White else identity.light,
            background = lerp(base.background, accent, if (dark) 0.05f else 0.025f),
            surfaceVariant = lerp(base.surfaceVariant, accent, if (dark) 0.10f else 0.06f)
        ),
        typography = MaterialTheme.typography,
        content = content
    )
}
