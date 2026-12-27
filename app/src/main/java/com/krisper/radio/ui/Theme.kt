package com.krisper.radio.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Dunkel, eine Akzentfarbe, grosse Schrift: wie die Skala eines alten Radios. */
private val Scheme = darkColorScheme(
    primary = Color(0xFFFFB454),
    onPrimary = Color(0xFF14110D),
    primaryContainer = Color(0xFF4A3214),
    onPrimaryContainer = Color(0xFFFFE3BD),
    background = Color(0xFF14110D),
    onBackground = Color(0xFFEDE6DC),
    surface = Color(0xFF211C16),
    onSurface = Color(0xFFEDE6DC),
    surfaceVariant = Color(0xFF2C261E),
    onSurfaceVariant = Color(0xFFB3A898),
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
