package com.tarazara.app

import android.view.View
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection

/**
 * Centralized brand tokens. Keep feature-specific colors out of screens.
 * Values are aligned with DESIGN_SYSTEM.md and remain subject to contrast review.
 */
internal object TarazaraColors {
    val Navy = Color(0xFF10264A)
    val Teal = Color(0xFF13A6A1)
    val Gold = Color(0xFFD9A441)

    val CanvasLight = Color(0xFFF5F7FA)
    val SurfaceLight = Color(0xFFFFFFFF)
    val SurfaceSubtleLight = Color(0xFFEEF2F6)
    val TextPrimaryLight = Color(0xFF172334)
    val TextSecondaryLight = Color(0xFF647184)
    val BorderLight = Color(0xFFDCE3EA)

    val CanvasDark = Color(0xFF0B1424)
    val SurfaceDark = Color(0xFF142238)
    val SurfaceSubtleDark = Color(0xFF1C2D45)
    val TextPrimaryDark = Color(0xFFF2F5F9)
    val TextSecondaryDark = Color(0xFFB4C0D0)
    val BorderDark = Color(0xFF33445C)

    val Success = Color(0xFF16845B)
    val Warning = Color(0xFFB7791F)
    val Danger = Color(0xFFC43D4B)
    val Info = Color(0xFF2864A5)
}

private val LightColors = lightColorScheme(
    primary = TarazaraColors.Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F2F0),
    onPrimaryContainer = TarazaraColors.Navy,
    secondary = TarazaraColors.Navy,
    onSecondary = Color.White,
    tertiary = TarazaraColors.Gold,
    onTertiary = TarazaraColors.Navy,
    background = TarazaraColors.CanvasLight,
    onBackground = TarazaraColors.TextPrimaryLight,
    surface = TarazaraColors.SurfaceLight,
    onSurface = TarazaraColors.TextPrimaryLight,
    surfaceVariant = TarazaraColors.SurfaceSubtleLight,
    onSurfaceVariant = TarazaraColors.TextSecondaryLight,
    outline = TarazaraColors.BorderLight,
    error = TarazaraColors.Danger,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF55C8C0),
    onPrimary = Color(0xFF062C2A),
    primaryContainer = Color(0xFF164C4A),
    onPrimaryContainer = Color(0xFFD9F2F0),
    secondary = Color(0xFFB8C9E2),
    onSecondary = TarazaraColors.Navy,
    tertiary = Color(0xFFE6BD68),
    onTertiary = TarazaraColors.Navy,
    background = TarazaraColors.CanvasDark,
    onBackground = TarazaraColors.TextPrimaryDark,
    surface = TarazaraColors.SurfaceDark,
    onSurface = TarazaraColors.TextPrimaryDark,
    surfaceVariant = TarazaraColors.SurfaceSubtleDark,
    onSurfaceVariant = TarazaraColors.TextSecondaryDark,
    outline = TarazaraColors.BorderDark,
    error = Color(0xFFFF8A93),
    onError = Color(0xFF3B0710)
)

private val TarazaraTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 26.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 22.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 18.sp
    )
)

/**
 * Applies the shared Tarazara theme and follows the active Android resource
 * locale for RTL/LTR layout direction.
 */
@Composable
fun TarazaraTheme(
    darkTheme: Boolean = androidx.compose.foundation.isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val configuration = LocalConfiguration.current
    val direction = if (configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = TarazaraTypography
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            content()
        }
    }
}
