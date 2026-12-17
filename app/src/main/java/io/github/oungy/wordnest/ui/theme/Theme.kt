package io.github.oungy.wordnest.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.Accent

internal val ControlShape = RoundedCornerShape(16.dp)
internal val PanelShape = RoundedCornerShape(23.dp)
internal val SheetShape = RoundedCornerShape(topStart = 29.dp, topEnd = 29.dp)
internal val LocalOptions = staticCompositionLocalOf { AppearancePreferences() }
internal val LocalGlass = staticCompositionLocalOf { false }
internal val LocalNight = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFF2458D3), onPrimary = Color.White,
    primaryContainer = Color(0xFFEAF0FF), onPrimaryContainer = Color(0xFF173F9F),
    background = Color.White, onBackground = Color(0xFF18181B),
    surface = Color.White, onSurface = Color(0xFF18181B),
    surfaceDim = Color(0xFFE9E9ED), surfaceBright = Color.White,
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAFAFB),
    surfaceContainer = Color(0xFFF5F5F7), surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFECECF0),
    surfaceVariant = Color(0xFFECECF0), onSurfaceVariant = Color(0xFF5D606A),
    outline = Color(0xFF858791), outlineVariant = Color(0xFFE2E3E8),
    secondary = Color(0xFF40434D), onSecondary = Color.White,
    secondaryContainer = Color(0xFFF5F5F7), onSecondaryContainer = Color(0xFF292C35),
    tertiary = Color(0xFF53565F), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF5F5F7), onTertiaryContainer = Color(0xFF323540),
    error = Color(0xFFB22434), onError = Color.White,
    errorContainer = Color(0xFFFFEAEC), onErrorContainer = Color(0xFF94202B),
    surfaceTint = Color.Transparent, inverseSurface = Color(0xFF242428), inverseOnSurface = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8BB4FF), onPrimary = Color(0xFF0D2247),
    primaryContainer = Color(0xFF142441), onPrimaryContainer = Color(0xFFD7E5FF),
    background = Color.Black, onBackground = Color(0xFFF5F5F7),
    surface = Color.Black, onSurface = Color(0xFFF5F5F7),
    surfaceDim = Color.Black, surfaceBright = Color(0xFF252529),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF101012),
    surfaceContainer = Color(0xFF19191C), surfaceContainerHigh = Color(0xFF111113),
    surfaceContainerHighest = Color(0xFF252528),
    surfaceVariant = Color(0xFF28282D), onSurfaceVariant = Color(0xFFABADB6),
    outline = Color(0xFF7C7E88), outlineVariant = Color(0xFF303036),
    secondary = Color(0xFFE1E1E7), onSecondary = Color(0xFF18181B),
    secondaryContainer = Color(0xFF19191C), onSecondaryContainer = Color(0xFFEBEBEE),
    tertiary = Color(0xFFCDD0D7), onTertiary = Color(0xFF18181B),
    tertiaryContainer = Color(0xFF19191C), onTertiaryContainer = Color(0xFFDADCE2),
    error = Color(0xFFFFA5AF), onError = Color(0xFF430B16),
    errorContainer = Color(0xFF3B171C), onErrorContainer = Color(0xFFFFD7DB),
    surfaceTint = Color.Transparent, inverseSurface = Color(0xFFF5F5F7), inverseOnSurface = Color(0xFF18181B),
)

private val type = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(fontSize = 32.sp, lineHeight = 40.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = base.headlineSmall.copy(fontSize = 22.sp, lineHeight = 29.sp,
            letterSpacing = (-0.3).sp, fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleSmall = base.titleSmall.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.SansSerif, lineHeight = 26.sp, letterSpacing = 0.sp),
        bodyMedium = base.bodyMedium.copy(lineHeight = 20.sp, letterSpacing = 0.sp),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
    )
}

internal fun palette(dark: Boolean, accent: Accent): ColorScheme {
    val base = if (dark) DarkColors else LightColors
    return when (accent) {
        Accent.Tide -> base
        Accent.Pine -> if (dark) base.copy(
            primary = Color(0xFF91D8BF), onPrimary = Color(0xFF0C3328),
            primaryContainer = Color(0xFF123127), onPrimaryContainer = Color(0xFFC9F8E9),
        ) else base.copy(
            primary = Color(0xFF14614F), primaryContainer = Color(0xFFE4F4EE),
            onPrimaryContainer = Color(0xFF164737),
        )
        Accent.Berry -> if (dark) base.copy(
            primary = Color(0xFFF3AFCA), onPrimary = Color(0xFF48182D),
            primaryContainer = Color(0xFF3C1A2C), onPrimaryContainer = Color(0xFFFFDCE8),
        ) else base.copy(
            primary = Color(0xFF923C64), primaryContainer = Color(0xFFFFEBF1),
            onPrimaryContainer = Color(0xFF682442),
        )
    }
}

@Composable
fun WordNestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), accent: Accent = Accent.Tide, content: @Composable () -> Unit,
) {
    androidx.compose.runtime.CompositionLocalProvider(LocalNight provides darkTheme) {
        MaterialTheme(
            colorScheme = androidx.compose.runtime.remember(darkTheme, accent) { palette(darkTheme, accent) },
            typography = type,
            shapes = Shapes(small = ControlShape, medium = ControlShape, large = PanelShape),
            content = content,
        )
    }
}
