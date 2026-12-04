package com.queststore.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

private val Colors = darkColorScheme(
    primary = Color(0xFF8EA8FF),
    onPrimary = Color(0xFF0B1230),
    primaryContainer = Color(0xFF2B3A67),
    onPrimaryContainer = Color(0xFFDCE2FF),
    secondary = Color(0xFF6FD6B8),
    onSecondary = Color(0xFF00382B),
    tertiary = Color(0xFFFFC56E),
    background = Color(0xFF101318),
    onBackground = Color(0xFFE3E6EE),
    surface = Color(0xFF171B22),
    onSurface = Color(0xFFE3E6EE),
    surfaceVariant = Color(0xFF232935),
    onSurfaceVariant = Color(0xFFB4BBCB),
    surfaceContainer = Color(0xFF1C212A),
    surfaceContainerHigh = Color(0xFF232935),
    outline = Color(0xFF4A5366),
    error = Color(0xFFFF8A80),
)

/** Шрифты чуть крупнее стандартных — в шлеме текст читается хуже, чем на телефоне. */
private val VrTypography = Typography().let { t ->
    t.copy(
        headlineSmall = t.headlineSmall.copy(fontSize = 26.sp),
        titleLarge = t.titleLarge.copy(fontSize = 24.sp),
        titleMedium = t.titleMedium.copy(fontSize = 19.sp),
        bodyLarge = t.bodyLarge.copy(fontSize = 18.sp),
        bodyMedium = t.bodyMedium.copy(fontSize = 16.sp),
        bodySmall = t.bodySmall.copy(fontSize = 14.sp),
        labelLarge = t.labelLarge.copy(fontSize = 16.sp),
        labelMedium = t.labelMedium.copy(fontSize = 14.sp),
    )
}

@Composable
fun QuestStoreTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = VrTypography, content = content)
}
