package com.krisper.radio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Lavender on night blue, large type. */
private val Scheme = darkColorScheme(
    primary = Color(0xFFB8A4F5),
    onPrimary = Color(0xFF12163A),
    primaryContainer = Color(0xFF3F3780),
    onPrimaryContainer = Color(0xFFE6E6FA),
    secondaryContainer = Color(0xFF343B7A),
    onSecondaryContainer = Color(0xFFE6E6FA),
    background = Color(0xFF12163A),
    onBackground = Color(0xFFE6E6FA),
    surface = Color(0xFF1B2150),
    onSurface = Color(0xFFE6E6FA),
    surfaceVariant = Color(0xFF262D66),
    onSurfaceVariant = Color(0xFFABA9D6),
    surfaceContainer = Color(0xFF1F2558),
    outline = Color(0xFF7D7BB0),
    outlineVariant = Color(0xFF454B86),
    error = Color(0xFFFF8A80),
)

private val Type = Typography(
    titleLarge = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, lineHeight = 32.sp),
    titleMedium = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Medium, lineHeight = 25.sp),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun RadioTheme(content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
