package io.github.oungy.wordnest.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.oungy.wordnest.data.local.settings.Accent
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun foregroundPairsMeetNormalTextContrastAcrossPalettes() {
        for (dark in listOf(false, true)) {
            for (accent in Accent.entries) {
                val colors = palette(dark, accent)
                fun check(ink: Color, paper: Color) {
                    val light = maxOf(ink.luminance(), paper.luminance())
                    val shade = minOf(ink.luminance(), paper.luminance())
                    val ratio = (light + 0.05f) / (shade + 0.05f)
                    assertTrue("Contrast $ratio with $accent, dark=$dark, $ink on $paper", ratio >= 4.5f)
                }
                with(colors) {
                    check(onBackground, background)
                    check(onPrimary, primary)
                    check(onPrimaryContainer, primaryContainer)
                    check(onErrorContainer, errorContainer)
                    check(onSecondaryContainer, secondaryContainer)
                    check(onTertiaryContainer, tertiaryContainer)
                    for (paper in listOf(background, surface, surfaceContainerHigh)) {
                        check(onSurfaceVariant, paper)
                        check(onSurface, paper)
                        check(primary, paper)
                    }
                }
            }
        }
    }
}
