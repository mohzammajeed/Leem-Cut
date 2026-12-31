package com.leemcut.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.leemcut.app.localization.AppLanguage

object LeemColors {
    val Background = Color(0xFF09090B)
    val Surface = Color(0xFF131317)
    val SurfaceElevated = Color(0xFF1C1C22)
    val Border = Color(0xFF272730)
    val Mint = Color(0xFF16F2B3)
    val MintDim = Color(0xFF0C3B2E)
    val Sky = Color(0xFF38BDF8)
    val Amber = Color(0xFFFBBF24)
    val Rose = Color(0xFFFB7185)
    val Purple = Color(0xFFA78BFA)
    val TextPrimary = Color(0xFFF4F4F5)
    val TextMuted = Color(0xFF9CA3AF)
}

private val LeemColorScheme = darkColorScheme(
    primary = LeemColors.Mint,
    onPrimary = Color(0xFF042219),
    secondary = LeemColors.Sky,
    onSecondary = Color(0xFF041D2E),
    background = LeemColors.Background,
    onBackground = LeemColors.TextPrimary,
    surface = LeemColors.Surface,
    onSurface = LeemColors.TextPrimary,
    surfaceVariant = LeemColors.SurfaceElevated,
    onSurfaceVariant = LeemColors.TextMuted,
    error = LeemColors.Rose,
    outline = LeemColors.Border
)

@Composable
fun LeemCutTheme(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    val fontFamily = language.fontFamily()
    val typography = Typography(
        headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp),
        titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 26.sp),
        titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp),
        bodyLarge = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, lineHeight = 21.sp),
        bodyMedium = TextStyle(fontFamily = fontFamily, fontSize = 13.sp, lineHeight = 19.sp),
        labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
        labelSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 10.sp, lineHeight = 14.sp)
    )
    val layoutDirection = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        MaterialTheme(
            colorScheme = LeemColorScheme,
            typography = typography,
            content = content
        )
    }
}
