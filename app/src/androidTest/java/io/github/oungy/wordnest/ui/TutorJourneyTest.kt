package io.github.oungy.wordnest.ui

import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.MainActivity
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.PreferencesStore
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.StudyRepository
import io.github.oungy.wordnest.data.remote.deepseek.TutorService
import io.github.oungy.wordnest.data.security.ApiKeyStore
import io.github.oungy.wordnest.domain.chat.Prompt
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TutorJourneyTest {
    private class LocalReplies : TutorService {
        var chats = 0
        var stories = 0
        override suspend fun models(key: String) = listOf("ui-fixture")
        override suspend fun complete(
            key: String, model: String, prompt: Prompt, reading: Boolean, onPart: (String) -> Unit,
        ): String {
            check(model == "ui-fixture" && prompt.messages.any { it.text.contains("aisle") })
            if (reading) {
                stories++
                return """{"title":"Window or aisle","body":"I sat by the aisle and watched the passengers board the train.","translation":"我坐在过道边，看着乘客们上车。"}"""
            }
            if (++chats == 1) {
                onPart("第一段测试回复")
                awaitCancellation()
            }
            check(prompt.messages.none { it.text.contains("第一段测试回复") })
            return "Please keep the aisle clear."
        }
    }

    @Test fun selectContextStopRetryReopenHistoryGenerateAndReadSavedArticle() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "tutor-ui-test.db"
        context.deleteDatabase(name)
        val db = StudyDatabase.open(context, name)
        val keys = ApiKeyStore(context, "wordnest.test.ui")
        val service = LocalReplies()
        try {
            keys.replace(UUID.randomUUID().toString(), listOf("ui-fixture"))
            runBlocking { StudyRepository(db, context.assets).dashboard(LocalDate.now()) }
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val factory = object : ViewModelProvider.Factory {
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            checkNotNull(modelClass.cast(StudyViewModel(activity.application, db, keys, service)))
                    }
                    val study = ViewModelProvider(activity, factory)["fixture", StudyViewModel::class.java]
                    study.refresh()
                    val prefs = PreferencesStore(activity)
                    activity.setContent {
                        WordNestTheme { WordNestApp(AppearancePreferences(language = "zh-CN"), prefs, study) }
                    }
                }
                clickText("问答")
                clickText("带入单词")
                chooseFirstAisle()
                clickText("这个词怎么用")
                clickText("发送")
                find("第一段测试回复")
                clickText("停止")
                find("未完成的回复")
                clickText("重试")
                find("Please keep the aisle clear.")
                clickText("会话历史")
                clickText("这个词怎么用")
                find("Please keep the aisle clear.")
                clickText("阅读")
                clickText("选词与难度")
                clickText("选择目标词")
                chooseFirstAisle()
                clickText("生成并保存")
                find("Window or aisle")
                find("覆盖 1 / 1")
                instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                find("我的阅读")
                clickText("Window or aisle")
                clickText("展开译文")
                find("我坐在过道边")
                assertEquals(2, service.chats)
                assertEquals(1, service.stories)
            }
        } finally {
            keys.clear()
            if (db.isOpen) db.close()
            context.deleteDatabase(name)
        }
    }
}
