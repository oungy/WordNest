package io.github.oungy.wordnest.ui.theme

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.oungy.wordnest.data.local.settings.Accent
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastTest {
    @Test fun newInstallsUseBlueOnNeutralSurfacesAndNoIllustration() {
        val defaults = AppearancePreferences()
        assertEquals(Accent.Tide, defaults.accent)
        assertFalse(defaults.landscape)
        val day = palette(false, defaults.accent)
        val night = palette(true, defaults.accent)
        assertEquals(Color(0xFF2458D3), day.primary)
        assertEquals(Color(0xFF8BB4FF), night.primary)
        for (accent in Accent.entries) {
            val light = palette(false, accent)
            val dark = palette(true, accent)
            assertEquals(Color.White, light.background)
            assertEquals(Color.White, light.surface)
            assertEquals(Color.Black, dark.background)
            assertEquals(Color.Black, dark.surface)
            assertEquals(Color(0xFF18181B), light.onSurface)
            assertEquals(Color(0xFFF5F5F7), dark.onSurface)
            assertEquals(Color(0xFFF5F5F7), light.surfaceContainer)
            assertEquals(Color(0xFF19191C), dark.surfaceContainer)
        }
    }

    @Test fun storedPreferencesOverrideNewDefaultsIndividually() {
        assertEquals(AppearancePreferences(), PreferencesStore.decode(emptyPreferences()))
        val old = PreferencesStore.decode(preferencesOf(
            stringPreferencesKey("accent") to "pine", booleanPreferencesKey("landscape") to true,
            stringPreferencesKey("language") to "zh-CN",
        ))
        assertEquals(AppearancePreferences(language = "zh-CN", accent = Accent.Pine, landscape = true), old)
        assertEquals(Accent.Berry, PreferencesStore.decode(preferencesOf(
            stringPreferencesKey("accent") to "berry")).accent)
        assertEquals(Accent.Tide, PreferencesStore.decode(preferencesOf(
            stringPreferencesKey("accent") to "unknown")).accent)
    }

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
                    check(onSurfaceVariant, surfaceVariant)
                    check(onSurfaceVariant, primaryContainer)
                    check(onSurface, primaryContainer)
                    check(primary, primaryContainer)
                    check(onPrimary, primary)
                    check(onPrimaryContainer, primaryContainer)
                    check(onErrorContainer, errorContainer)
                    check(error, surface)
                    check(error, surfaceContainerHigh)
                    check(onSurface, surfaceVariant)
                    check(onSecondaryContainer, secondaryContainer)
                    check(onTertiaryContainer, tertiaryContainer)
                    for (paper in listOf(background, surface, surfaceContainer, surfaceContainerHigh, surfaceContainerLow)) {
                        check(onSurfaceVariant, paper)
                        check(onSurface, paper)
                        check(primary, paper)
                    }
                }
            }
        }
    }
}
