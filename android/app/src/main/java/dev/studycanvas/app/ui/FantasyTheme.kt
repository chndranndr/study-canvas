package dev.studycanvas.app.ui

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class FantasyColors(
    val parchment: Color = Color(0xFFFFFFFF),
    val parchmentDeep: Color = Color(0xFFF2F4F7),
    val parchmentLight: Color = Color(0xFFFFFFFF),
    val ink: Color = Color(0xFF212326),
    val inkSoft: Color = Color(0xFF686D74),
    val wine: Color = Color(0xFF202226),
    val wineDark: Color = Color(0xFF15181B),
    val wineWash: Color = Color(0xFFE6EFFF),
    val gold: Color = Color(0xFF626974),
    val goldLight: Color = Color(0xFFDDE3EC),
    val outline: Color = Color(0x30202A38),
    val success: Color = Color(0xFF2F6845),
    val warning: Color = Color(0xFF9A5A25),
)

@Immutable
data class FantasyDimensions(
    val target: androidx.compose.ui.unit.Dp = 48.dp,
    val compactPadding: androidx.compose.ui.unit.Dp = 12.dp,
    val contentPadding: androidx.compose.ui.unit.Dp = 20.dp,
    val panelPadding: androidx.compose.ui.unit.Dp = 16.dp,
    val sectionGap: androidx.compose.ui.unit.Dp = 16.dp,
    val controlGap: androidx.compose.ui.unit.Dp = 8.dp,
    val borderWidth: androidx.compose.ui.unit.Dp = 1.dp,
)

@Immutable
class FantasyShapes(
    val surface: CornerBasedShape = RoundedCornerShape(12.dp),
    val control: CornerBasedShape = RoundedCornerShape(12.dp),
    val panel: CornerBasedShape = RoundedCornerShape(12.dp),
)

@Immutable
data class FantasyElevation(
    val surface: androidx.compose.ui.unit.Dp = 1.dp,
    val raised: androidx.compose.ui.unit.Dp = 8.dp,
)

private val LocalFantasyColors = staticCompositionLocalOf { FantasyColors() }
private val LocalFantasyDimensions = staticCompositionLocalOf { FantasyDimensions() }
private val LocalFantasyTypography = staticCompositionLocalOf { fantasyTypography() }
private val LocalFantasyShapes = staticCompositionLocalOf { FantasyShapes() }
private val LocalFantasyElevation = staticCompositionLocalOf { FantasyElevation() }

object FantasyTheme {
    val colors: FantasyColors
        @Composable get() = LocalFantasyColors.current
    val dimensions: FantasyDimensions
        @Composable get() = LocalFantasyDimensions.current
    val typography: Typography
        @Composable get() = LocalFantasyTypography.current
    val shapes: FantasyShapes
        @Composable get() = LocalFantasyShapes.current
    val elevation: FantasyElevation
        @Composable get() = LocalFantasyElevation.current
}

private fun fantasyTypography(): Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 42.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 38.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 25.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.6.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
)

private fun FantasyColors.materialRoles(): ColorScheme = lightColorScheme(
    primary = wine,
    onPrimary = parchmentLight,
    primaryContainer = wineWash,
    onPrimaryContainer = wineDark,
    secondary = gold,
    onSecondary = parchmentLight,
    secondaryContainer = parchmentDeep,
    onSecondaryContainer = ink,
    tertiary = wineDark,
    onTertiary = parchmentLight,
    background = parchment,
    onBackground = ink,
    surface = parchmentLight,
    onSurface = ink,
    surfaceVariant = parchmentDeep,
    onSurfaceVariant = inkSoft,
    outline = gold,
    outlineVariant = outline,
    error = wineDark,
    onError = parchmentLight,
)

@Composable
fun FantasyTheme(content: @Composable () -> Unit) {
    val colors = FantasyColors()
    MaterialTheme(
        colorScheme = colors.materialRoles(),
        typography = fantasyTypography(),
        shapes = androidx.compose.material3.Shapes(
            extraSmall = FantasyShapes().control,
            small = FantasyShapes().surface,
            medium = FantasyShapes().panel,
            large = FantasyShapes().panel,
            extraLarge = FantasyShapes().panel,
        ),
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalFantasyColors provides colors,
            LocalFantasyDimensions provides FantasyDimensions(),
            LocalFantasyTypography provides fantasyTypography(),
            LocalFantasyShapes provides FantasyShapes(),
            LocalFantasyElevation provides FantasyElevation(),
            content = content,
        )
    }
}
