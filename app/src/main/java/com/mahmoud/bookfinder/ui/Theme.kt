package com.mahmoud.bookfinder.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mahmoud.bookfinder.data.Prefs

val Brass = Color(0xFFB07A1C)
val BrassDark = Color(0xFFE6B95F)

private val Light = lightColorScheme(
    primary = Color(0xFF2B4FD8), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5FF), onPrimaryContainer = Color(0xFF14267A),
    secondaryContainer = Color(0xFFE6ECFA), onSecondaryContainer = Color(0xFF1B2F6B),
    background = Color(0xFFF4F6FB), onBackground = Color(0xFF131A2E),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF131A2E),
    surfaceVariant = Color(0xFFE9EEF9), onSurfaceVariant = Color(0xFF59647E),
    outline = Color(0xFFD5DCEC), error = Color(0xFFB3261E),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8FA8FF), onPrimary = Color(0xFF0B1230),
    primaryContainer = Color(0xFF1E2C66), onPrimaryContainer = Color(0xFFDDE5FF),
    secondaryContainer = Color(0xFF212C4D), onSecondaryContainer = Color(0xFFC9D5FF),
    background = Color(0xFF0B1020), onBackground = Color(0xFFE8ECF8),
    surface = Color(0xFF151C32), onSurface = Color(0xFFE8ECF8),
    surfaceVariant = Color(0xFF212A45), onSurfaceVariant = Color(0xFF9DA9C6),
    outline = Color(0xFF2B3656), error = Color(0xFFFF9A93),
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun isDarkNow(): Boolean = when (Prefs.theme) {
    1 -> false
    2 -> true
    else -> isSystemInDarkTheme()
}

@Composable
fun BookTheme(content: @Composable () -> Unit) {
    val dark = isDarkNow()
    val dir = if (Prefs.lang == "ar") LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides dir) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, shapes = AppShapes, content = content)
    }
}

@Composable
fun brass(): Color = if (isDarkNow()) BrassDark else Brass
