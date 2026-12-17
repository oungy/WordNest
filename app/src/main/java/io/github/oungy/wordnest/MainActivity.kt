package io.github.oungy.wordnest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import io.github.oungy.wordnest.data.local.settings.ThemeMode
import io.github.oungy.wordnest.ui.WordNestApp
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import io.github.oungy.wordnest.data.local.settings.scheduleReminder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

open class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = PreferencesStore(applicationContext)
        // A force-stop clears alarms. Re-arm only an explicitly enabled reminder.
        if (this !is PickupActivity) lifecycleScope.launch(Dispatchers.IO) {
            val minutes = preferences.appearance.first().reminderMinutes
            if (minutes >= 0) scheduleReminder(applicationContext, minutes)
        }
        val study = ViewModelProvider(this)[StudyViewModel::class.java]
        if (this is PickupActivity && savedInstanceState == null) study.receive(sharedContent())
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                study.refresh()
                while (isActive) {
                    delay(15_000)
                    study.refreshIfDateChanged()
                }
            }
        }
        setContent {
            val appearance by preferences.appearance.collectAsState(initial = AppearancePreferences())
            val darkTheme = when (appearance.theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            SideEffect {
                val bars = SystemBarStyle.auto(
                    lightScrim = android.graphics.Color.TRANSPARENT,
                    darkScrim = android.graphics.Color.TRANSPARENT,
                    detectDarkMode = { darkTheme },
                )
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            WordNestTheme(darkTheme = darkTheme, accent = appearance.accent) {
                WordNestApp(appearance = appearance, preferences = preferences, study = study)
            }
        }
    }
}
