package io.github.oungy.wordnest.ui

import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import io.github.oungy.wordnest.data.local.study.seedFixtures
import io.github.oungy.wordnest.data.remote.deepseek.TutorService
import io.github.oungy.wordnest.data.security.ApiKeyStore
import io.github.oungy.wordnest.domain.chat.Prompt
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.WordNestTheme
import java.util.UUID
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TutorJourneyTest {
    private class LocalReplies : TutorService {
        var chats = 0
        var stories = 0
        var longReply = false
        val requests = mutableListOf<String>()
        override suspend fun models(key: String) = listOf("ui-fixture")
        override suspend fun complete(
            key: String, model: String, prompt: Prompt, reading: Boolean, onPart: (String) -> Unit,
        ): String {
            check(prompt.messages.any { it.text.contains("aisle") })
            requests.add(model)
            if (longReply) return (1..48).joinToString("\n\n") { "Example $it. Please keep the aisle clear." }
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

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val automation get() = instrumentation.uiAutomation

    private fun back() = instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

    private fun nodes() = automation.rootInActiveWindow?.let(::descendants)
        ?.filter { it.isVisibleToUser }.orEmpty()

    private fun button(text: String): AccessibilityNodeInfo? {
        val label = nodes().firstOrNull { it.text?.toString() == text || it.contentDescription?.toString() == text }
        return generateSequence(label) { it.parent }.firstOrNull { it.refresh() && it.isClickable }
    }

    private fun waitUntil(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 6_000
        while (!condition()) {
            check(SystemClock.uptimeMillis() < deadline) { description }
            SystemClock.sleep(60)
        }
    }

    private fun withTutor(
        models: List<String> = listOf("ui-fixture"), action: (ApiKeyStore, LocalReplies) -> Unit,
    ) {
        val context = instrumentation.targetContext
        val name = "tutor-ui-test.db"
        context.deleteDatabase(name)
        val db = StudyDatabase.open(context, name)
        val keys = ApiKeyStore(context, "wordnest.test.ui")
        val service = LocalReplies()
        try {
            if (models.isNotEmpty()) keys.replace(UUID.randomUUID().toString(), models) else keys.clear()
            runBlocking { db.seedFixtures() }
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
                action(keys, service)
            }
        } finally {
            keys.clear()
            if (db.isOpen) db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun selectContextStopRetryReopenHistoryGenerateAndReadSavedArticle() =
        withTutor(listOf("ui-fixture", "deepseek-v4-pro")) { _, service ->
            clickText("问答")
            clickText("带入单词")
            chooseFirstAisle()
            clickText("这个词怎么用")
            assertTrue(nodes().first { it.isEditable }.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            automation.waitForIdle(450, 4_000)
            clickText("发送")
            find("第一段测试回复")
            waitUntil("Sending uncovers the navigation") { button("词本")?.isEnabled == true }
            assertTrue("The current request must keep its model", button("查看模型")?.isEnabled == false)
            clickText("停止")
            find("未完成的回复")
            clickText("查看模型")
            clickText("deepseek-v4-pro")
            find("V4 Pro")
            find("ui-fixture")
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
            back()
            find("我的阅读")
            clickText("Window or aisle")
            clickText("展开译文")
            find("我坐在过道边")
            clickText("带着原文提问")
            find("选出文章里较难的一句")
            assertTrue("A contextual question has no bottom navigation", button("词本") == null)
            back()
            find("我坐在过道边")
            waitUntil("Return to the original article action") { button("带着原文提问")?.isFocused == true }
            assertEquals(2, service.chats)
            assertEquals(1, service.stories)
            assertEquals(listOf("ui-fixture", "deepseek-v4-pro", "deepseek-v4-pro"), service.requests)
        }

    @Test fun returningFromSettingsOrHistoryKeepsThePlaceInALongReply() = withTutor { _, service ->
        service.longReply = true
        clickText("问答")
        clickText("带入单词")
        chooseFirstAisle()
        clickText("这个词怎么用")
        clickText("发送")
        find("Example 1.")
        automation.waitForIdle(500, 4_000)
        fun awayFromStart() = nodes().any { it.text?.contains("Example 1.") == true } &&
            nodes().none { it.text?.toString() == "ui-fixture" }
        repeat(2) {
            assertTrue(nodes().first { it.isScrollable }.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD))
            automation.waitForIdle(400, 4_000)
        }
        waitUntil("Scroll the answer away from its heading") { awayFromStart() }
        for (page in listOf("DeepSeek 设置", "会话历史")) {
            clickText(page)
            find(if (page == "会话历史") "这个词怎么用" else "验证并获取模型")
            back()
            find("AI 讲解可能有误")
            automation.waitForIdle(400, 4_000)
            assertTrue("Scrolled to the beginning after $page", awayFromStart())
        }
    }

    @Test fun currentModelIsSeparateFromTheWarningAndChangesOnlyOnSelection() {
        val longId = "a-model-with-a-very-long-id-" + "x".repeat(48)
        withTutor(listOf("deepseek-v4-flash", "deepseek-v4-pro", longId)) { keys, service ->
            clickText("问答")
            find("AI 讲解可能有误")
            assertTrue("Model ID must not be glued to the warning",
                nodes().any { it.text?.toString() == "AI 讲解可能有误，请核对关键用法。" })
            clickText("quiet 和 quite")
            clickText("Flash")
            find("模型")
            find(longId)
            instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ESCAPE)
            waitUntil("Restore focus to the model selector on Escape") {
                button("Flash")?.isFocused == true
            }
            assertEquals("deepseek-v4-flash", keys.config().model)
            clickText("Flash")
            clickText("deepseek-v4-pro")
            find("V4 Pro")
            assertEquals("deepseek-v4-pro", keys.config().model)
            clickText("V4 Pro")
            clickText(longId)
            find("查看模型")
            assertEquals(longId, keys.config().model)
            waitUntil("Keep the draft when switching models") {
                nodes().any { it.isEditable && it.text?.contains("quiet") == true }
            }
            assertEquals(0, service.chats)
        }
    }

    @Test fun inputDoesNotDropBelowItsRestingPositionWhenTheKeyboardCloses() = withTutor { _, _ ->
        clickText("问答")
        find("AI 讲解可能有误")
        val editor = nodes().first { it.isEditable }
        fun top(): Int {
            check(editor.refresh()) { "Editor was replaced during keyboard animation" }
            return Rect().also(editor::getBoundsInScreen).top
        }
        val initial = top()
        assertTrue(editor.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        waitUntil("Input focus") { editor.refresh() && editor.isFocused }
        val tolerance = (2 * instrumentation.targetContext.resources.displayMetrics.density).toInt()
        // Accessibility can go idle before the IME has even started showing. Allow
        // a hardware keyboard with no bottom inset, but check actual geometry first.
        val opening = SystemClock.uptimeMillis() + 4_000
        while (top() >= initial - tolerance && SystemClock.uptimeMillis() < opening) {
            SystemClock.sleep(30)
        }
        if (top() < initial - tolerance) {
            automation.waitForIdle(500, 4_000)
            waitUntil("The covered footer must be inaccessible") {
                button("词本")?.isEnabled != true && nodes().none { it.text?.contains("AI 讲解") == true }
            }
            // Observe the transition itself. Waiting for idle first misses the 1B overshoot.
            back()
            // Animations on a busy emulator can outlast a fixed sampling window.
            // Check every sample, including the period after the field reaches rest.
            val until = SystemClock.uptimeMillis() + 5_000
            var stableSince = 0L
            while (SystemClock.uptimeMillis() < until) {
                val position = top()
                assertTrue("Input dropped from $initial to $position", position <= initial + tolerance)
                val now = SystemClock.uptimeMillis()
                if (position < initial - tolerance) stableSince = 0L
                else if (stableSince == 0L) stableSince = now
                else if (now - stableSince >= 400) break
                SystemClock.sleep(10)
            }
            assertTrue("Input did not settle", stableSince > 0 && SystemClock.uptimeMillis() - stableSince >= 400)
        }
        // With a hardware keyboard the navigation and the composer should stay in place.
        assertEquals(initial.toDouble(), top().toDouble(), tolerance.toDouble())
        find("AI 讲解可能有误")
        clickText("词本")
        find("选择词书")
    }

    @Test fun escapeClosesTheKeyboardWithoutLosingAMultilineDraft() = withTutor { _, service ->
        clickText("问答")
        find("AI 讲解可能有误")
        val editor = nodes().first { it.isEditable }
        val draft = (1..6).joinToString("\n") { "Example $it" }
        assertTrue(editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, draft)
        }))
        assertTrue(editor.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        automation.waitForIdle(500, 4_000)
        val cursor = draft.indexOf("Example 4")
        assertTrue(editor.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, cursor)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, cursor + 7)
        }))
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_ESCAPE)
        waitUntil("Esc reveals the tabs") { button("词本")?.isEnabled == true }
        assertTrue(editor.refresh())
        assertEquals(draft, editor.text.toString())
        assertEquals(cursor, editor.textSelectionStart)
        assertEquals(cursor + 7, editor.textSelectionEnd)
        assertEquals(0, service.chats)
    }

    @Test fun unconfiguredHeaderOpensSettingsWithoutSendingTheQuestion() = withTutor(emptyList()) { _, service ->
        clickText("问答")
        clickText("quiet 和 quite")
        val label = if (button("配置") != null) "配置" else "配置 DeepSeek"
        clickText(label)
        find("验证并获取模型", timeoutMillis = 3_000)
        back()
        find("AI 讲解可能有误")
        waitUntil("Return to the setup control") { button(label)?.isFocused == true }
        waitUntil("Retain the unsent question") {
            nodes().any { it.isEditable && it.text?.contains("quiet") == true }
        }
        assertEquals(0, service.chats)
    }
}
