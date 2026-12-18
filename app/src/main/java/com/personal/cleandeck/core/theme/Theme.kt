package com.personal.cleandeck.core.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.cleandeck.data.local.ThemeMode

@Immutable
data class CleanDeckSemanticColors(
    val keep: Color,
    val onKeep: Color,
    val keepContainer: Color,
    val onKeepContainer: Color,
    val delete: Color,
    val onDelete: Color,
    val deleteContainer: Color,
    val onDeleteContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val hairline: Color
)

private val LightSemanticColors = CleanDeckSemanticColors(
    keep = Color(0xFF0B875B),
    onKeep = Color(0xFFFFFFFF),
    keepContainer = Color(0xFFD6F7E9),
    onKeepContainer = Color(0xFF033824),
    delete = Color(0xFFD92D48),
    onDelete = Color(0xFFFFFFFF),
    deleteContainer = Color(0xFFFFE0E5),
    onDeleteContainer = Color(0xFF5A0817),
    warning = Color(0xFFC26D00),
    warningContainer = Color(0xFFFFEDD5),
    onWarningContainer = Color(0xFF472500),
    hairline = Color(0xFFDCE3EA)
)

private val DarkSemanticColors = CleanDeckSemanticColors(
    keep = Color(0xFF34E8A5),
    onKeep = Color(0xFF00291B),
    keepContainer = Color(0xFF0C3B2A),
    onKeepContainer = Color(0xFFA7F7D6),
    delete = Color(0xFFFF5C75),
    onDelete = Color(0xFF3D000D),
    deleteContainer = Color(0xFF47121E),
    onDeleteContainer = Color(0xFFFFCFD6),
    warning = Color(0xFFFFB84D),
    warningContainer = Color(0xFF3B280D),
    onWarningContainer = Color(0xFFFFE1B3),
    hairline = Color(0xFF232C37)
)

private val AmoledSemanticColors = DarkSemanticColors.copy(
    hairline = Color(0xFF202730)
)

val LocalCleanDeckSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val LightColors = lightColorScheme(
    primary = Color(0xFF006B5E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3F7EE),
    onPrimaryContainer = Color(0xFF002620),
    secondary = Color(0xFF385469),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE0ECF4),
    onSecondaryContainer = Color(0xFF102433),
    tertiary = Color(0xFFC26D00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFEDD5),
    onTertiaryContainer = Color(0xFF472500),
    error = Color(0xFFD92D48),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFE0E5),
    onErrorContainer = Color(0xFF5A0817),
    background = Color(0xFFF3F6F9),
    onBackground = Color(0xFF0F1720),
    surface = Color(0xFFF3F6F9),
    onSurface = Color(0xFF0F1720),
    surfaceVariant = Color(0xFFE3EAF0),
    onSurfaceVariant = Color(0xFF536171),
    outline = Color(0xFF8C9AA8),
    outlineVariant = Color(0xFFDCE3EA),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEDF2F6),
    surfaceContainerHigh = Color(0xFFE5ECF2),
    surfaceContainerHighest = Color(0xFFD9E2EB)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF3EE6C4),
    onPrimary = Color(0xFF002B23),
    primaryContainer = Color(0xFF0C3B34),
    onPrimaryContainer = Color(0xFFA7F7E5),
    secondary = Color(0xFF93B8D8),
    onSecondary = Color(0xFF0F2436),
    secondaryContainer = Color(0xFF1E2D3D),
    onSecondaryContainer = Color(0xFFD2E4F5),
    tertiary = Color(0xFFFFB84D),
    onTertiary = Color(0xFF3B2100),
    tertiaryContainer = Color(0xFF3B280D),
    onTertiaryContainer = Color(0xFFFFE1B3),
    error = Color(0xFFFF5C75),
    onError = Color(0xFF3D000D),
    errorContainer = Color(0xFF47121E),
    onErrorContainer = Color(0xFFFFCFD6),
    background = Color(0xFF0B0E12),
    onBackground = Color(0xFFEDF2F7),
    surface = Color(0xFF0B0E12),
    onSurface = Color(0xFFEDF2F7),
    surfaceVariant = Color(0xFF1D242E),
    onSurfaceVariant = Color(0xFF96A4B5),
    outline = Color(0xFF5D6B7D),
    outlineVariant = Color(0xFF232C37),
    surfaceContainerLowest = Color(0xFF07090C),
    surfaceContainerLow = Color(0xFF12171E),
    surfaceContainer = Color(0xFF171D26),
    surfaceContainerHigh = Color(0xFF1E2631),
    surfaceContainerHighest = Color(0xFF26303E)
)

private fun ColorScheme.toAmoledBlack(): ColorScheme = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF090C10),
    surfaceContainer = Color(0xFF10151B),
    surfaceContainerHigh = Color(0xFF171E26),
    surfaceContainerHighest = Color(0xFF1E2732),
    outlineVariant = Color(0xFF202730)
)

val CleanDeckShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

val CleanDeckTypography = Typography(
    displayLarge = TextStyle(
        fontSize = 46.sp,
        lineHeight = 50.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontSize = 36.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum"
    )
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CleanDeckTheme(
    themeMode: ThemeMode,
    amoledBlack: Boolean,
    dynamicColor: Boolean,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val baseScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    val colorScheme = if (darkTheme && amoledBlack) baseScheme.toAmoledBlack() else baseScheme
    val semantic = when {
        darkTheme && amoledBlack -> AmoledSemanticColors
        darkTheme -> DarkSemanticColors
        else -> LightSemanticColors
    }

    CompositionLocalProvider(LocalCleanDeckSemanticColors provides semantic) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = MotionScheme.expressive(),
            shapes = CleanDeckShapes,
            typography = CleanDeckTypography,
            content = content
        )
    }
}
