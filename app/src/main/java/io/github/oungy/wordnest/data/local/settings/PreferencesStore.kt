package io.github.oungy.wordnest.data.local.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.appearanceStore by preferencesDataStore(name = "appearance")

enum class ThemeMode(val storedValue: String) {
    System("system"),
    Light("light"),
    Dark("dark"),
}

enum class Accent(val code: String) { Pine("pine"), Tide("tide"), Berry("berry") }

data class AppearancePreferences(
    val theme: ThemeMode = ThemeMode.System,
    val reduceTransparency: Boolean = false,
    val readingSize: Int = 19,
    val highlight: Boolean = true,
    val autoSpeak: Boolean = false,
    val voice: String = "",
    val language: String = "",
    val accent: Accent = Accent.Tide,
    val landscape: Boolean = false,
    val answerLanguage: String = "",
    val detailedAnswers: Boolean = false,
    val reminderMinutes: Int = -1,
)

class PreferencesStore(context: Context) {
    private val app = context.applicationContext
    private val store = app.appearanceStore

    val appearance: Flow<AppearancePreferences> = store.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { decode(it) }

    suspend fun setTheme(theme: ThemeMode) {
        store.edit { it[ThemeKey] = theme.storedValue }
    }

    suspend fun setReduceTransparency(reduce: Boolean) {
        store.edit { it[TransparencyKey] = reduce }
    }

    suspend fun update(options: AppearancePreferences) {
        var changedReminder = false
        store.edit {
            changedReminder = (it[ReminderKey] ?: -1) != options.reminderMinutes
            it[ThemeKey] = options.theme.storedValue
            it[TransparencyKey] = options.reduceTransparency
            it[ReadingSize] = options.readingSize
            it[Highlight] = options.highlight
            it[AutoSpeak] = options.autoSpeak
            it[Voice] = options.voice
            it[Language] = options.language
            it[AccentKey] = options.accent.code
            it[LandscapeKey] = options.landscape
            it[AnswerLanguage] = options.answerLanguage
            it[DetailedKey] = options.detailedAnswers
            it[ReminderKey] = options.reminderMinutes
        }
        if (changedReminder) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            scheduleReminder(app, options.reminderMinutes)
        }
    }

    internal companion object {
        fun decode(preferences: Preferences): AppearancePreferences =
            AppearancePreferences(
                theme = ThemeMode.entries.firstOrNull { it.storedValue == preferences[ThemeKey] }
                    ?: ThemeMode.System,
                reduceTransparency = preferences[TransparencyKey] ?: false,
                readingSize = preferences[ReadingSize]?.takeIf { it == 17 || it == 19 || it == 23 } ?: 19,
                highlight = preferences[Highlight] ?: true,
                autoSpeak = preferences[AutoSpeak] ?: false,
                voice = preferences[Voice]?.takeIf { it == "US" || it == "GB" }.orEmpty(),
                language = preferences[Language]?.takeIf { it == "zh-CN" || it == "en" }.orEmpty(),
                accent = Accent.entries.firstOrNull { it.code == preferences[AccentKey] } ?: Accent.Tide,
                landscape = preferences[LandscapeKey] ?: false,
                answerLanguage = preferences[AnswerLanguage]?.takeIf { it == "zh-CN" || it == "en" }.orEmpty(),
                detailedAnswers = preferences[DetailedKey] ?: false,
                reminderMinutes = preferences[ReminderKey]?.takeIf { it in 0..1439 } ?: -1,
            )

        private val ThemeKey = stringPreferencesKey("theme")
        private val TransparencyKey = booleanPreferencesKey("reduce_transparency")
        private val ReadingSize = intPreferencesKey("reading_size")
        private val Highlight = booleanPreferencesKey("highlight")
        private val AutoSpeak = booleanPreferencesKey("auto_speak")
        private val Voice = stringPreferencesKey("voice")
        private val Language = stringPreferencesKey("language")
        private val AccentKey = stringPreferencesKey("accent")
        private val LandscapeKey = booleanPreferencesKey("landscape")
        private val AnswerLanguage = stringPreferencesKey("answer_language")
        private val DetailedKey = booleanPreferencesKey("detailed_answers")
        private val ReminderKey = intPreferencesKey("reminder_minute_of_day")
    }
}
