package io.github.oungy.wordnest.ui

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import io.github.oungy.wordnest.R
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.navigation.WordNestNavHost
import io.github.oungy.wordnest.ui.theme.LocalOptions
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
internal fun WordNestApp(
    appearance: AppearancePreferences,
    preferences: PreferencesStore,
    study: StudyViewModel,
) {
    val scope = rememberCoroutineScope()
    var saveFailed by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val system = LocalConfiguration.current
    val configuration = remember(system, appearance.language) {
        Configuration(system).apply {
            if (appearance.language.isNotEmpty()) setLocale(Locale.forLanguageTag(appearance.language))
        }
    }
    // Keep the Activity in the ContextWrapper chain. File launchers and the secure
    // key-entry window both resolve their owners through LocalContext.
    val localized = remember(context, configuration, appearance.language) {
        if (appearance.language.isEmpty()) context
        else ContextThemeWrapper(context, R.style.Theme_WordNest).apply {
            applyOverrideConfiguration(configuration)
        }
    }
    CompositionLocalProvider(
        LocalOptions provides appearance, LocalContext provides localized, LocalConfiguration provides configuration,
    ) {
        WordNestNavHost(study, saveFailed) { options ->
            scope.launch {
                saveFailed = try {
                    preferences.update(options)
                    false
                } catch (_: IOException) {
                    true
                }
            }
        }
    }
}
