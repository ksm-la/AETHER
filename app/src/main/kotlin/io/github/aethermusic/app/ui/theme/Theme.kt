package io.github.aethermusic.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AetherColors {
    val Void = Color(0xFF06070B)
    val DeepSlate = Color(0xFF0D1018)
    val SurfaceGlass = Color(0xFF141822)
    val AccentGold = Color(0xFFE8B84B)
    val AccentGoldBright = Color(0xFFF6D780)
    val GoldSurface = Color(0xFF16130B)
    val AccentIce = Color(0xFF7CD4FF)
    val AccentAurora = Color(0xFF9DE6C5)
    val TextPrimary = Color(0xFFF4F6FB)
    val TextSecondary = Color(0xFF9AA5BA)
    val TextMuted = Color(0xFF6B758A)
    val Danger = Color(0xFFFF7A85)
}

private val AetherDarkColorScheme = darkColorScheme(
    primary = AetherColors.AccentIce,
    onPrimary = Color(0xFF041A26),
    secondary = AetherColors.AccentAurora,
    onSecondary = Color(0xFF062116),
    background = AetherColors.Void,
    onBackground = AetherColors.TextPrimary,
    surface = AetherColors.DeepSlate,
    onSurface = AetherColors.TextPrimary,
    surfaceVariant = AetherColors.SurfaceGlass,
    onSurfaceVariant = AetherColors.TextSecondary,
    error = AetherColors.Danger,
    onError = Color(0xFF2E070B),
    outline = Color.White.copy(alpha = 0.16f),
    outlineVariant = Color.White.copy(alpha = 0.08f),
)

private val AetherTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
        color = AetherColors.TextPrimary,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp,
        color = AetherColors.TextPrimary,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.3).sp,
        color = AetherColors.TextPrimary,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp,
        color = AetherColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp,
        color = AetherColors.TextPrimary,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        color = AetherColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = AetherColors.TextPrimary,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = AetherColors.TextSecondary,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = AetherColors.TextPrimary,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
        color = AetherColors.TextSecondary,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp,
        color = AetherColors.TextSecondary,
    ),
)

@Composable
fun AetherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AetherDarkColorScheme,
        typography = AetherTypography,
        content = content,
    )
}
