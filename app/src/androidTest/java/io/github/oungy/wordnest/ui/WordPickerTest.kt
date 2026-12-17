package io.github.oungy.wordnest.ui

import android.graphics.Rect
import android.view.WindowManager
import androidx.lifecycle.ViewModelProvider
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.MainActivity
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.CampusPackId
import io.github.oungy.wordnest.data.local.study.StudyMode
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.seedFixtures
import io.github.oungy.wordnest.data.local.study.StudyRepository
import io.github.oungy.wordnest.ui.components.WordPicker
import io.github.oungy.wordnest.ui.library.StudyBookPicker
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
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
            runBlocking { database.seedFixtures() }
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

    @Test fun firstInstallShowsHowToAddWordsInsteadOfAnImpossibleSearch() {
        val context = instrumentation.targetContext
        val name = "empty-word-picker.db"
        context.deleteDatabase(name)
        val db = StudyDatabase.open(context, name)
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent { WordNestTheme { WordPicker(db, emptyList(), {}) {} } }
                }
                find(context.getString(R.string.empty_word_library), timeoutMillis = 5_000)
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun rebuildingPickerKeepsReverseOrderAndFirstCardForNewBooks() {
        val context = instrumentation.targetContext
        val name = "restore-book-picker.db"
        context.deleteDatabase(name)
        val db = StudyDatabase.open(context, name)
        val day = LocalDate.now()
        val study = StudyRepository(db, context.assets) { day }
        val showing = mutableStateOf(true)
        val hidden = CountDownLatch(1)
        val selected = AtomicReference<Set<String>>()
        try {
            val dashboard = runBlocking { study.dashboard(day) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        WordNestTheme {
                            val state = rememberSaveableStateHolder()
                            if (showing.value) state.SaveableStateProvider("picker") {
                                StudyBookPicker(dashboard, true, {}, selected::set)
                            } else SideEffect { hidden.countDown() }
                        }
                    }
                }
                clickText("B2 ·")
                clickText("A1 ·")
                val done = context.getString(R.string.selection_count, 2)
                find(done)
                scenario.onActivity { showing.value = false }
                check(hidden.await(5, TimeUnit.SECONDS))
                scenario.onActivity { showing.value = true }
                clickText(done)
                val order = selected.get()
                runBlocking {
                    study.selectPacks(order)
                    val started = study.ensurePlan(day)
                    assertEquals(listOf("atlas-B2", "atlas-A1"), started.selectedPackIds)
                    assertEquals("motivate", started.nextNewWord?.spelling)
                }
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun todayReloadsAcrossMidnightWithoutDroppingAnExplicitSelection() {
        val context = instrumentation.targetContext
        val name = "word-picker-day-test.db"
        context.deleteDatabase(name)
        val database = StudyDatabase.open(context, name)
        val day = mutableStateOf(LocalDate.of(2026, 12, 17))
        val picked = AtomicReference<List<String>>()
        try {
            runBlocking {
                database.seedFixtures()
                val repo = StudyRepository(database, context.assets) { day.value }
                repo.selectPacks(setOf(CampusPackId))
                val card = repo.ensurePlan(day.value).nextNewWord!!
                repo.rate(day.value, StudyMode.New, card.id, Rating.Remembered)
            }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        WordNestTheme {
                            WordPicker(database, emptyList(), {}, day.value) { rows ->
                                picked.set(rows.map { it.spelling })
                            }
                        }
                    }
                }
                find("aisle")
                instrumentation.uiAutomation.waitForIdle(300, 6_000)
                fun titlePosition(): Int {
                    instrumentation.uiAutomation.waitForIdle(300, 6_000)
                    val title = context.getString(R.string.new_target)
                    val label = descendants(checkNotNull(instrumentation.uiAutomation.rootInActiveWindow))
                        .first { it.isVisibleToUser && it.text?.toString() == title }
                    return Rect().also { label.getBoundsInScreen(it) }.top
                }
                val initialTop = titlePosition()
                clickText(context.getString(R.string.source_today))
                clickText("schedule")
                find("1 / 12")
                scenario.onActivity { day.value = day.value.plusDays(1) }
                find(context.getString(R.string.empty_source), timeoutMillis = 5_000)
                assertEquals("Filtering must not move the picker header", initialTop, titlePosition())
                clickText("1 / 12")
                assertEquals(listOf("schedule"), picked.get())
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
