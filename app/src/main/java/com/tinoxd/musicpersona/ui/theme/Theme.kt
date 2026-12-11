package com.tinoxd.musicpersona.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * Music Persona palette — a deep-ocean canvas with a sea-glass accent, warm sand for lyrics and
 * a restrained coral for destructive actions. Intentionally not violet/indigo "AI defaults".
 */
object PersonaColors {
    val Canvas = Color(0xFF050B14)
    val CanvasElevated = Color(0xFF0A1420)
    val Surface = Color(0xFF0C1725)
    val SurfaceHigh = Color(0xFF122031)
    val Outline = Color(0xFF1D2E42)
    val Accent = Color(0xFF6FD3C7)
    val AccentDeep = Color(0xFF2E8C86)
    val Ink = Color(0xFFE8F1F8)
    val InkMuted = Color(0xFF8FA4B8)
    val Sand = Color(0xFFE9D5A1)
    val Coral = Color(0xFFFF8A7A)
    val GradientTop = Color(0xFF123247)
    val GradientBottom = Color(0xFF050B14)
}

private val PersonaScheme = darkColorScheme(
    primary = PersonaColors.Accent,
    onPrimary = Color(0xFF04211F),
    primaryContainer = PersonaColors.AccentDeep,
    onPrimaryContainer = Color(0xFFDFFBF6),
    secondary = PersonaColors.Sand,
    onSecondary = Color(0xFF241D08),
    background = PersonaColors.Canvas,
    onBackground = PersonaColors.Ink,
    surface = PersonaColors.Surface,
    onSurface = PersonaColors.Ink,
    surfaceVariant = PersonaColors.SurfaceHigh,
    onSurfaceVariant = PersonaColors.InkMuted,
    outline = PersonaColors.Outline,
    outlineVariant = PersonaColors.Outline,
    error = PersonaColors.Coral,
    onError = Color(0xFF2A0A05)
)

private val PersonaTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 34.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp
    )
)

@Composable
fun MusicPersonaTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    SideEffect {
        (context as? Activity)?.window?.let { window ->
            WindowCompat.setDecorFitsSystemWindows(window, false)
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        }
    }
    // Music Persona is intentionally dark-only: the palette *is* the product identity.
    MaterialTheme(
        colorScheme = PersonaScheme,
        typography = PersonaTypography,
        content = content
    )
}
