package io.github.oungy.wordnest.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.MainActivity
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.settings.Accent
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.ThemeMode
import io.github.oungy.wordnest.ui.settings.AppearanceScreen
import io.github.oungy.wordnest.ui.theme.LocalOptions
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppearanceJourneyTest {
    @Test fun applyingTheNewLookOnlyChangesTheAccentAndIllustration() {
        val initial = AppearancePreferences(
            theme = ThemeMode.Dark, accent = Accent.Berry, landscape = true, reduceTransparency = true,
            readingSize = 23, highlight = false, autoSpeak = true, voice = "US", reminderMinutes = 420,
        )
        val current = mutableStateOf(initial)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    val options = current.value
                    WordNestTheme(true, options.accent) {
                        CompositionLocalProvider(LocalOptions provides options) {
                            Surface(Modifier.fillMaxSize()) {
                                AppearanceScreen(Modifier.verticalScroll(rememberScrollState()), {}, false) {
                                    current.value = it
                                }
                            }
                        }
                    }
                }
            }
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            clickText(context.getString(R.string.new_look))
            assertEquals(initial.copy(accent = Accent.Tide, landscape = false), current.value)
            clickText(context.getString(R.string.accent))
            clickText(context.getString(R.string.pine))
            assertEquals(Accent.Pine, current.value.accent)
        }
    }
}
