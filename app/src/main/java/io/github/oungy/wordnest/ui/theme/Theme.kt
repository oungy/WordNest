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

internal val ControlShape = RoundedCornerShape(17.dp)
internal val PanelShape = RoundedCornerShape(25.dp)
internal val SheetShape = RoundedCornerShape(topStart = 29.dp, topEnd = 29.dp)
internal val LocalOptions = staticCompositionLocalOf { AppearancePreferences() }
internal val LocalGlass = staticCompositionLocalOf { false }
internal val LocalNight = staticCompositionLocalOf { false }

private val LightColors = lightColorScheme(
    primary = Color(0xFF176351), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEFE7), onPrimaryContainer = Color(0xFF124C40),
    background = Color(0xFFF4F6F3), onBackground = Color(0xFF172E2A),
    surface = Color(0xFFF4F6F3), onSurface = Color(0xFF172E2A),
    onSurfaceVariant = Color(0xFF526864), surfaceVariant = Color(0xFFE6EBE7),
    surfaceContainer = Color(0xFFE9EFEB), surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color(0xFFDFE9E4),
    outline = Color(0xFF738581), outlineVariant = Color(0xFFDDE6E1),
    secondary = Color(0xFF8B5326), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFAEAD5), onSecondaryContainer = Color(0xFF77441F),
    tertiary = Color(0xFF545F90), tertiaryContainer = Color(0xFFE9EAF9),
    onTertiaryContainer = Color(0xFF404B78),
    error = Color(0xFFA63733), errorContainer = Color(0xFFFDE5E1), onErrorContainer = Color(0xFF8F2C29),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9BDAC4), onPrimary = Color(0xFF10392F),
    primaryContainer = Color(0xFF214A40), onPrimaryContainer = Color(0xFFC1F2DE),
    background = Color(0xFF101B1A), onBackground = Color(0xFFE8F1EB),
    surface = Color(0xFF101B1A), onSurface = Color(0xFFE8F1EB),
    onSurfaceVariant = Color(0xFFB0C4BE), surfaceVariant = Color(0xFF324642),
    surfaceContainer = Color(0xFF263A36), surfaceContainerHigh = Color(0xFF1B2C29),
    surfaceContainerHighest = Color(0xFF2B413B),
    outline = Color(0xFF8BA39C), outlineVariant = Color(0xFF354B46),
    secondary = Color(0xFFF1BE82), onSecondary = Color(0xFF493111),
    secondaryContainer = Color(0xFF493727), onSecondaryContainer = Color(0xFFFFDDB2),
    tertiary = Color(0xFFC0C6F6), tertiaryContainer = Color(0xFF303B60),
    onTertiaryContainer = Color(0xFFDFE1FF),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF542D2B), onErrorContainer = Color(0xFFFFD9D6),
)

private val type = Typography().let { base ->
    base.copy(
        displaySmall = base.displaySmall.copy(fontSize = 34.sp, lineHeight = 42.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.7).sp),
        headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
        headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = base.titleLarge.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleSmall = base.titleSmall.copy(fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
        labelLarge = base.labelLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.SansSerif, lineHeight = 26.sp, letterSpacing = 0.sp),
        bodyMedium = base.bodyMedium.copy(lineHeight = 21.sp, letterSpacing = 0.sp),
        bodySmall = base.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp, letterSpacing = 0.sp),
    )
}

internal fun palette(dark: Boolean, accent: Accent): ColorScheme {
    val base = if (dark) DarkColors else LightColors
    return when (accent) {
        Accent.Pine -> base
        Accent.Tide -> if (dark) base.copy(
            primary = Color(0xFFA7CCFF), onPrimary = Color(0xFF113259),
            primaryContainer = Color(0xFF244669), onPrimaryContainer = Color(0xFFD6E9FF),
            surface = Color(0xFF121A23), background = Color(0xFF121A23), surfaceContainerHigh = Color(0xFF1D2936),
            onSurface = Color(0xFFE7EFF9), onBackground = Color(0xFFE7EFF9), onSurfaceVariant = Color(0xFFB6C6DB),
        ) else base.copy(
            primary = Color(0xFF2F5F92), primaryContainer = Color(0xFFDFECFF), onPrimaryContainer = Color(0xFF1C436C),
            background = Color(0xFFF3F6FA), surface = Color(0xFFF3F6FA),
            onSurface = Color(0xFF1C2F43), onBackground = Color(0xFF1C2F43), onSurfaceVariant = Color(0xFF50647C),
        )
        Accent.Berry -> if (dark) base.copy(
            primary = Color(0xFFF4B6CD), onPrimary = Color(0xFF512137),
            primaryContainer = Color(0xFF583548), onPrimaryContainer = Color(0xFFFFDCE8),
            background = Color(0xFF21181E), surface = Color(0xFF21181E), surfaceContainerHigh = Color(0xFF32242D),
            onSurface = Color(0xFFF8E8F0), onBackground = Color(0xFFF8E8F0), onSurfaceVariant = Color(0xFFD5BBC9),
        ) else base.copy(
            primary = Color(0xFF8C4162), primaryContainer = Color(0xFFF8E4ED), onPrimaryContainer = Color(0xFF622A46),
            background = Color(0xFFFAF5F7), surface = Color(0xFFFAF5F7),
            onSurface = Color(0xFF382431), onBackground = Color(0xFF382431), onSurfaceVariant = Color(0xFF715966),
        )
    }
}

@Composable
fun WordNestTheme(
    darkTheme: Boolean = isSystemInDarkTheme(), accent: Accent = Accent.Pine, content: @Composable () -> Unit,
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
