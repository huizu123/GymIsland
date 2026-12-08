package com.gymisland.timer

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class GymColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val workingBlue: Color,
    val alertOrange: Color,
    val trackBg: Color
)

val LocalGymColors = staticCompositionLocalOf {
    buildGymColors(isDark = true, accentTheme = AccentTheme.LIME)
}

fun buildGymColors(isDark: Boolean, accentTheme: AccentTheme): GymColors {
    val accent = Color(accentTheme.primaryHex)
    val onAccent = Color(accentTheme.darkOnPrimaryHex)
    // 浅色模式下荧光绿稍微加深保证文字对比度
    val effectiveAccent = if (!isDark && accentTheme == AccentTheme.LIME) Color(0xFF4D7C0F) else accent
    val effectiveOnAccent = if (!isDark && accentTheme == AccentTheme.LIME) Color.White else onAccent

    return if (isDark) {
        GymColors(
            isDark = true,
            background = Color(0xFF0B0D12),
            surface = Color(0xFF141821),
            surfaceElevated = Color(0xFF1C222E),
            border = Color(0xFF242B38),
            textPrimary = Color(0xFFF1F5F9),
            textSecondary = Color(0xFF8B96A8),
            accent = effectiveAccent,
            onAccent = effectiveOnAccent,
            workingBlue = Color(0xFF38BDF8),
            alertOrange = Color(0xFFFF6B35),
            trackBg = Color(0xFF222938)
        )
    } else {
        GymColors(
            isDark = false,
            background = Color(0xFFF4F6FA),
            surface = Color(0xFFFFFFFF),
            surfaceElevated = Color(0xFFEDF1F7),
            border = Color(0xFFE2E8F0),
            textPrimary = Color(0xFF0F172A),
            textSecondary = Color(0xFF64748B),
            accent = effectiveAccent,
            onAccent = effectiveOnAccent,
            workingBlue = Color(0xFF0284C7),
            alertOrange = Color(0xFFEA580C),
            trackBg = Color(0xFFE2E8F0)
        )
    }
}

@Composable
fun GymIslandTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val isDark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colors = buildGymColors(isDark = isDark, accentTheme = settings.accentTheme)

    val scheme = if (isDark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            surface = colors.surface,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.onAccent,
            background = colors.background,
            surface = colors.surface,
            onBackground = colors.textPrimary,
            onSurface = colors.textPrimary
        )
    }

    CompositionLocalProvider(LocalGymColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
