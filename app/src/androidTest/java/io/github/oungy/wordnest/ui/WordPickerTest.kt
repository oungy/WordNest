package io.github.oungy.wordnest.ui

import android.view.WindowManager
import androidx.lifecycle.ViewModelProvider
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.MainActivity
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.StudyRepository
import io.github.oungy.wordnest.ui.components.WordPicker
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WordPickerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    // Exercises the actual first frame of the sheet. A DAO test alone will miss a
    // blocking scroll call made before the LazyColumn is attached.
    @Test fun firstPageLoadsAndAcceptsASelectedWord() {
        val context = instrumentation.targetContext
        val name = "word-picker-test.db"
        context.deleteDatabase(name)
        val database = StudyDatabase.open(context, name)
        val picked = AtomicReference<List<String>>()
        try {
            runBlocking { StudyRepository(database, context.assets).dashboard(LocalDate.now()) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        WordNestTheme {
                            Surface {
                                WordPicker(database, emptyList(), {}) { rows ->
                                    picked.set(rows.map { it.spelling })
                                }
                            }
                        }
                    }
                }
                // The first accessibility event can precede the bottom sheet's opening
                // animation. Wait for the row and a settled window before acting on it.
                chooseFirstAisle()
                instrumentation.waitForIdleSync()
                assertEquals(listOf("aisle"), picked.get())
            }
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun languageOverridePreservesDocumentLaunchersAndSecuresOnlyKeyScreen() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val preferences = PreferencesStore(activity)
                val study = ViewModelProvider(activity)[StudyViewModel::class.java]
                activity.setContent {
                    WordNestTheme {
                        WordNestApp(AppearancePreferences(language = "zh-CN"), preferences, study)
                    }
                }
            }
            clickText("设置")
            clickText("备份与恢复")
            find("导出学习备份")
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            clickText("DeepSeek")
            find("API Key")
            scenario.onActivity { assertEquals(WindowManager.LayoutParams.FLAG_SECURE,
                it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) }
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            find("备份与恢复")
            scenario.onActivity { assertEquals(0, it.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) }
        }
    }
}
