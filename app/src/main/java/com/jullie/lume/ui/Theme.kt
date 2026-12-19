package com.jullie.lume.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFFC4553B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD0),
    onPrimaryContainer = Color(0xFF3B0A00),
    secondary = Color(0xFF6E5D52),
    secondaryContainer = Color(0xFFF3E3D6),
    onSecondaryContainer = Color(0xFF2A1E16),
    tertiary = Color(0xFF4F7A57),
    background = Color(0xFFFBF6EF),
    onBackground = Color(0xFF221C18),
    surface = Color(0xFFFBF6EF),
    onSurface = Color(0xFF221C18),
    surfaceVariant = Color(0xFFF0E7DD),
    onSurfaceVariant = Color(0xFF6B5F57),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F0E7),
    surfaceContainer = Color(0xFFF3EBE1),
    surfaceContainerHigh = Color(0xFFEDE4D9),
    surfaceContainerHighest = Color(0xFFE7DDD1),
    outline = Color(0xFFB3A59A),
    outlineVariant = Color(0xFFE2D6CA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFF0947A),
    onPrimary = Color(0xFF4A1405),
    primaryContainer = Color(0xFF6B2B1A),
    onPrimaryContainer = Color(0xFFFFDBD0),
    secondary = Color(0xFFD8C2B4),
    secondaryContainer = Color(0xFF3A2F28),
    onSecondaryContainer = Color(0xFFF3E3D6),
    tertiary = Color(0xFF9CC7A3),
    background = Color(0xFF161312),
    onBackground = Color(0xFFEDE0D8),
    surface = Color(0xFF161312),
    onSurface = Color(0xFFEDE0D8),
    surfaceVariant = Color(0xFF2A2421),
    onSurfaceVariant = Color(0xFFBFB0A6),
    surfaceContainerLowest = Color(0xFF110E0D),
    surfaceContainerLow = Color(0xFF1E1A18),
    surfaceContainer = Color(0xFF231E1C),
    surfaceContainerHigh = Color(0xFF2D2826),
    surfaceContainerHighest = Color(0xFF383230),
    outline = Color(0xFF8A7D74),
    outlineVariant = Color(0xFF3F3632),
)

val Serif = FontFamily.Serif

private val AppTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineLarge = t.headlineLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineMedium = t.headlineMedium.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        headlineSmall = t.headlineSmall.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        titleLarge = t.titleLarge.copy(fontFamily = Serif, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun LumeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
