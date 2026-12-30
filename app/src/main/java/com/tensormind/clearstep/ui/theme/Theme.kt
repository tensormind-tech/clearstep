package com.tensormind.clearstep.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ClearStepColors {
    val Canvas = Color(0xFFF7F6F2)
    val Surface = Color(0xFFFFFFFF)
    val SurfaceSubtle = Color(0xFFF1F0EA)
    val Border = Color(0xFFE5E3DA)
    val BorderStrong = Color(0xFFD4D1C6)

    val Ink = Color(0xFF152623)
    val Body = Color(0xFF3E4E4B)
    val Muted = Color(0xFF64736F)

    val Teal = Color(0xFF0E8074)
    val TealDark = Color(0xFF0A5F56)
    val TealSoft = Color(0xFFE6F4F2)
    val TealBorder = Color(0xFFB5DDD7)

    // Matches the uploaded final reference CTA & progress gradient
    val GradientStart = Color(0xFF6C5CF0)
    val GradientEnd = Color(0xFF1C9E8E)

    val Tier1Bg = Color(0xFFE8F5EF)
    val Tier1Fg = Color(0xFF0E7A56)
    val Tier1Border = Color(0xFFBCE3D2)

    val Tier2Bg = Color(0xFFE6F2F6)
    val Tier2Fg = Color(0xFF136D7D)
    val Tier2Border = Color(0xFFBCDCE6)

    val Tier3Bg = Color(0xFFFDECEB)
    val Tier3Fg = Color(0xFFC43E32)
    val Tier3Border = Color(0xFFF5C4C0)

    val WarnBg = Color(0xFFFFF8E8)
    val WarnFg = Color(0xFF9C5407)
    val WarnBorder = Color(0xFFF5D89B)

    val ExitBg = Color(0xFFC83E3B)
    val ExitRedSoft = Color(0xFFFDECEA)

    val BrandGradient = Brush.horizontalGradient(listOf(GradientStart, GradientEnd))
}

private val LightColors = lightColorScheme(
    primary = ClearStepColors.Teal,
    onPrimary = Color.White,
    primaryContainer = ClearStepColors.TealSoft,
    onPrimaryContainer = ClearStepColors.TealDark,
    secondary = ClearStepColors.GradientStart,
    onSecondary = Color.White,
    background = ClearStepColors.Canvas,
    onBackground = ClearStepColors.Ink,
    surface = ClearStepColors.Surface,
    onSurface = ClearStepColors.Ink,
    surfaceVariant = ClearStepColors.SurfaceSubtle,
    onSurfaceVariant = ClearStepColors.Muted,
    outline = ClearStepColors.Border,
    error = ClearStepColors.Tier3Fg,
    errorContainer = ClearStepColors.Tier3Bg
)

private val ClearStepTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 27.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.5).sp,
        color = ClearStepColors.Ink
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.4).sp,
        color = ClearStepColors.Ink
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.25).sp,
        color = ClearStepColors.Ink
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = ClearStepColors.Ink
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        color = ClearStepColors.Body
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = ClearStepColors.Body
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = ClearStepColors.Ink
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = ClearStepColors.Muted
    )
)

@Composable
fun ClearStepTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = ClearStepTypography,
        content = content
    )
}
