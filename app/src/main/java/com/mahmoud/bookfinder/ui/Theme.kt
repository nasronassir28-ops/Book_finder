package com.mahmoud.bookfinder.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

val Brass = Color(0xFFA8741A)
val BrassDark = Color(0xFFE0B15A)

// نفس ألوان نسخة الويب (لازورد ونحاسي) في الوضعين الفاتح والداكن
private val Light = lightColorScheme(
    primary = Color(0xFF1D3A6B), onPrimary = Color.White,
    secondaryContainer = Color(0xFFE3EAF5), onSecondaryContainer = Color(0xFF1D3A6B),
    background = Color(0xFFEEF2F7), onBackground = Color(0xFF14213A),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14213A),
    surfaceVariant = Color(0xFFE3EAF5), onSurfaceVariant = Color(0xFF5D6B85),
    outline = Color(0xFFD3DBE8), error = Color(0xFFA32B2B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FB0EE), onPrimary = Color(0xFF0F1626),
    secondaryContainer = Color(0xFF22304D), onSecondaryContainer = Color(0xFF8FB0EE),
    background = Color(0xFF0F1626), onBackground = Color(0xFFE8EDF7),
    surface = Color(0xFF172138), onSurface = Color(0xFFE8EDF7),
    surfaceVariant = Color(0xFF22304D), onSurfaceVariant = Color(0xFF9AA8C4),
    outline = Color(0xFF2A3856), error = Color(0xFFFF8F8F),
)

@Composable
fun BookTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}

@Composable
fun brass(): Color = if (isSystemInDarkTheme()) BrassDark else Brass
