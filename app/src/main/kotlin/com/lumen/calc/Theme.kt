package com.lumen.calc

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class UiStyle { ROUNDED, SHARP }

enum class AppPalette { EMERALD, OCEAN, ROSE, AMBER, DYNAMIC }

private data class AccentSet(
    val lightPrimary: Color, val lightOnPrimary: Color, val lightContainer: Color, val lightOnContainer: Color,
    val darkPrimary: Color, val darkOnPrimary: Color, val darkContainer: Color, val darkOnContainer: Color,
)

private fun accentOf(palette: AppPalette): AccentSet = when (palette) {
    AppPalette.EMERALD -> AccentSet(Color(0xFF1E5B46), Color(0xFFFFFFFF), Color(0xFFD2E8DB), Color(0xFF0A2E22), Color(0xFF8FD6BC), Color(0xFF003828), Color(0xFF143C2E), Color(0xFFBDEBD9))
    AppPalette.OCEAN -> AccentSet(Color(0xFF1F5C8B), Color(0xFFFFFFFF), Color(0xFFD4E6F6), Color(0xFF0A2B45), Color(0xFF9CC9F0), Color(0xFF00344F), Color(0xFF10384E), Color(0xFFCDE7FA))
    AppPalette.ROSE -> AccentSet(Color(0xFF8B3A62), Color(0xFFFFFFFF), Color(0xFFF6D9E8), Color(0xFF3A0F24), Color(0xFFF0B6D2), Color(0xFF4E1131), Color(0xFF4A1F36), Color(0xFFFAD9E9))
    AppPalette.AMBER -> AccentSet(Color(0xFF8A5A1B), Color(0xFFFFFFFF), Color(0xFFF6E3C8), Color(0xFF3B2A11), Color(0xFFE7C08B), Color(0xFF422D10), Color(0xFF3B2D16), Color(0xFFFAE4C4))
    AppPalette.DYNAMIC -> AccentSet(Color(0xFF1E5B46), Color(0xFFFFFFFF), Color(0xFFD2E8DB), Color(0xFF0A2E22), Color(0xFF8FD6BC), Color(0xFF003828), Color(0xFF143C2E), Color(0xFFBDEBD9))
}

data class StyleTokens(
    val small: Dp,
    val medium: Dp,
    val large: Dp,
    val button: Dp,
    val sheet: Dp,
    val dock: Dp,
    val dockButton: Dp,
    val card: Dp,
    val field: Dp,
)

val RoundedTokens = StyleTokens(
    small = 10.dp, medium = 16.dp, large = 24.dp, button = 18.dp,
    sheet = 28.dp, dock = 32.dp, dockButton = 32.dp, card = 16.dp, field = 16.dp,
)

val SharpTokens = StyleTokens(
    small = 2.dp, medium = 4.dp, large = 6.dp, button = 4.dp,
    sheet = 6.dp, dock = 6.dp, dockButton = 4.dp, card = 4.dp, field = 4.dp,
)

val LocalStyleTokens = staticCompositionLocalOf { RoundedTokens }
val LocalUiStyle = staticCompositionLocalOf { UiStyle.ROUNDED }
val LocalKeyOutlines = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E5B46),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2E8DB),
    onPrimaryContainer = Color(0xFF0A2E22),
    secondary = Color(0xFF8A6A3B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF1E3CD),
    onSecondaryContainer = Color(0xFF3B2A11),
    tertiary = Color(0xFF3D5A80),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD7E3F6),
    onTertiaryContainer = Color(0xFF152B45),
    background = Color(0xFFF4F2EC),
    onBackground = Color(0xFF1B1C1A),
    surface = Color(0xFFFBFAF7),
    onSurface = Color(0xFF1B1C1A),
    surfaceVariant = Color(0xFFE9E6DE),
    onSurfaceVariant = Color(0xFF55534D),
    outline = Color(0xFF8F8B82),
    outlineVariant = Color(0xFFD3CFC6),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF6DAD7),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD6BC),
    onPrimary = Color(0xFF003828),
    primaryContainer = Color(0xFF143C2E),
    onPrimaryContainer = Color(0xFFBDEBD9),
    secondary = Color(0xFFD9B98A),
    onSecondary = Color(0xFF3F2E14),
    secondaryContainer = Color(0xFF382B17),
    onSecondaryContainer = Color(0xFFF3DFC4),
    tertiary = Color(0xFFA9C3E8),
    onTertiary = Color(0xFF10243C),
    tertiaryContainer = Color(0xFF243A55),
    onTertiaryContainer = Color(0xFFD3E4FA),
    background = Color(0xFF101211),
    onBackground = Color(0xFFE4E6E2),
    surface = Color(0xFF171A18),
    onSurface = Color(0xFFE4E6E2),
    surfaceVariant = Color(0xFF232825),
    onSurfaceVariant = Color(0xFFB3B8B3),
    outline = Color(0xFF8A918C),
    outlineVariant = Color(0xFF3B423E),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF5C1B18),
    onErrorContainer = Color(0xFFF9DEDC),
)

@Composable
fun LumenTheme(
    darkTheme: Boolean,
    fontFamily: FontFamily,
    palette: AppPalette = AppPalette.EMERALD,
    fontWeight: Int = 400,
    weighted: Boolean = false,
    weightMin: Int = 400,
    weightMax: Int = 400,
    content: @Composable () -> Unit,
) {
    val accent = accentOf(palette)
    val context = LocalContext.current
    val dynamicScheme = if (palette == AppPalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else null
    val scheme = dynamicScheme ?: if (darkTheme) DarkColors.copy(
        primary = accent.darkPrimary,
        onPrimary = accent.darkOnPrimary,
        primaryContainer = accent.darkContainer,
        onPrimaryContainer = accent.darkOnContainer,
    ) else LightColors.copy(
        primary = accent.lightPrimary,
        onPrimary = accent.lightOnPrimary,
        primaryContainer = accent.lightContainer,
        onPrimaryContainer = accent.lightOnContainer,
    )
    val base = Typography()
    // When the chosen typeface has real weights, the user's slider sets the body weight and
    // the Material hierarchy keeps a relative +100 (medium) / -100 (light) offset within the
    // font's supported range. Single-weight fonts keep the original Material weights.
    val fwNormal = if (weighted) FontWeight(fontWeight.coerceIn(weightMin, weightMax)) else FontWeight.Normal
    val fwLight = if (weighted) FontWeight((fontWeight - 100).coerceIn(weightMin, weightMax)) else FontWeight.Light
    val fwMedium = if (weighted) FontWeight((fontWeight + 100).coerceIn(weightMin, weightMax)) else FontWeight.Medium
    val typography = Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1.2).sp),
        displayMedium = base.displayMedium.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 42.sp, lineHeight = 46.sp),
        displaySmall = base.displaySmall.copy(fontFamily = fontFamily, fontWeight = fwLight, fontSize = 34.sp, lineHeight = 38.sp),
        headlineLarge = base.headlineLarge.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 30.sp, lineHeight = 34.sp),
        headlineMedium = base.headlineMedium.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 25.sp, lineHeight = 30.sp),
        headlineSmall = base.headlineSmall.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 22.sp, lineHeight = 27.sp),
        titleLarge = base.titleLarge.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 20.sp, lineHeight = 26.sp),
        titleMedium = base.titleMedium.copy(fontFamily = fontFamily, fontWeight = fwMedium, fontSize = 16.sp, lineHeight = 22.sp),
        titleSmall = base.titleSmall.copy(fontFamily = fontFamily, fontWeight = fwMedium, fontSize = 14.sp, lineHeight = 20.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = base.bodyMedium.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = base.bodySmall.copy(fontFamily = fontFamily, fontWeight = fwNormal, fontSize = 12.sp, lineHeight = 17.sp),
        labelLarge = base.labelLarge.copy(fontFamily = fontFamily, fontWeight = fwMedium, fontSize = 14.sp, lineHeight = 20.sp),
        labelMedium = base.labelMedium.copy(fontFamily = fontFamily, fontWeight = fwMedium, fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = base.labelSmall.copy(fontFamily = fontFamily, fontWeight = fwMedium, fontSize = 11.sp, lineHeight = 14.sp),
    )
    val tokens = LocalStyleTokens.current
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = Shapes(
            small = RoundedCornerShape(tokens.small),
            medium = RoundedCornerShape(tokens.medium),
            large = RoundedCornerShape(tokens.large),
        ),
        content = content,
    )
}
