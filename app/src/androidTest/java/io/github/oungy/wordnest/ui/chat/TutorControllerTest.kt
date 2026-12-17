package io.github.oungy.wordnest.ui.chat

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.seedFixtures
import io.github.oungy.wordnest.data.wordpacks.OfflineDictionary
import io.github.oungy.wordnest.data.remote.deepseek.*
import io.github.oungy.wordnest.data.security.ApiKeyStore
import io.github.oungy.wordnest.domain.chat.Prompt
import io.github.oungy.wordnest.domain.chat.wordContext
import io.github.oungy.wordnest.domain.reading.localReadings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TutorControllerTest {
    private class Service : TutorService {
        val prompts = mutableListOf<Prompt>()
        var pause = false
        var readingText = """{"title":"A sign","body":"I notice a sign on the wall whenever I walk to school.","translation":"每次走路上学时，我都会注意到墙上的标志。"}"""
        override suspend fun models(key: String): List<String> {
            if (key == "invalid-test") throw AiFailure(AiIssue.Auth)
            return listOf("fixture-pro", "fixture-flash")
        }

        override suspend fun complete(
            key: String, model: String, prompt: Prompt, reading: Boolean, onPart: (String) -> Unit,
        ): String {
            prompts.add(prompt)
            onPart("Partial")
            if (pause) awaitCancellation()
            return if (reading) readingText else "Answer " + prompts.size
        }
    }

    private suspend fun TutorController.idle(): TutorState = withTimeout(10_000) { state.first { !it.busy && !it.loadingReading } }

    @Test fun isolatedKeyChatCancelRetryReadingAndOfflineReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "tutor-fixture.db"
        context.deleteDatabase(name)
        val db = StudyDatabase.open(context, name)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val store = ApiKeyStore(context, "wordnest.test.tutor")
        val service = Service()
        val key = "fixture-secret-example"
        try {
            store.clear()
            val tutor = TutorController(scope, db, store, OfflineDictionary(context.assets, db.libraryDao()), service)
            for (local in localReadings) {
                tutor.read(local.article.id)
                val reading = tutor.idle().reading!!
                assertEquals(local.article.title, local.ids.size, reading.words.size)
                assertTrue(reading.words.all { it.id.startsWith("atlas-") })
                assertTrue(reading.missing.isEmpty())
            }
            tutor.closeReading()
            assertTrue(db.studyDao().packProgress().isEmpty())
            assertTrue(db.libraryDao().pick("*", "", 0L, 1).isEmpty())
            db.seedFixtures()
            assertFalse(tutor.idle().service.ready)
            tutor.configure(key)
            assertEquals("fixture-flash", tutor.idle().service.model)
            assertEquals(key, store.secret())
            val prefs = context.getSharedPreferences("wordnest.test.tutor", 0)
            assertFalse(prefs.all.values.any { it.toString().contains(key) })
            tutor.configure("invalid-test")
            assertEquals(AiIssue.Auth, tutor.idle().error)
            assertEquals(key, store.secret())
            tutor.choose("fixture-pro")
            assertEquals("fixture-pro", tutor.idle().service.model)
            tutor.send(key, true)
            assertEquals(AiIssue.Sensitive, tutor.idle().error)
            assertTrue(db.journal().history().first().isEmpty())
            val words = db.studyDao().wordsById(listOf("notice-verb", "book-noun"))
            tutor.newConversation(wordContext(words))
            tutor.setQuestion("First")
            tutor.send("First", true)
            val thread = tutor.idle().conversation!!
            assertEquals("", tutor.question.value)
            tutor.send("Next", false, detailed = true)
            assertEquals(2, tutor.idle().messages.size)
            assertTrue(service.prompts.last().messages.first().text.contains("practice question"))
            assertTrue(service.prompts.last().messages.first().text.contains("Explain in English"))
            assertTrue(service.prompts.last().messages.any { it.text == "Answer 1" })
            service.pause = true
            tutor.send("Again", true)
            withTimeout(5000) { tutor.draft.first { it.isNotBlank() } }
            tutor.read(localReadings.first().article.id)
            withTimeout(5000) { tutor.state.first { it.reading != null } }
            assertTrue(tutor.state.value.busy)
            tutor.closeReading()
            tutor.cancel()
            assertEquals(AiIssue.Interrupted, tutor.idle().error)
            assertFalse(db.journal().messages(thread.id).last().complete)
            service.pause = false
            tutor.send("Again", true)
            assertTrue(tutor.idle().messages.last().complete)
            assertFalse(service.prompts.last().messages.any { it.text == "Partial" })
            tutor.newConversation()
            tutor.openThread(thread.id)
            assertEquals(4, tutor.idle().messages.size)
            assertEquals(wordContext(words), tutor.idle().context)
            service.pause = true
            tutor.generate(words, "School", "B1")
            tutor.cancel()
            tutor.idle()
            assertTrue(db.journal().articles().first().isEmpty())
            service.pause = false
            tutor.generate(words, "School", "B1")
            val generated = tutor.idle().reading!!
            assertEquals(listOf("book"), generated.missing.map { it.spelling })
            tutor.closeReading()
            service.readingText = """{"bad":true}"""
            tutor.generate(words, "School", "B1")
            assertEquals(AiIssue.Invalid, tutor.idle().error)
            assertEquals(1, db.journal().articles().first().size)
            tutor.forget()
            assertFalse(tutor.idle().service.ready)
            assertTrue(prefs.all.isEmpty())
            tutor.read(generated.article.id)
            assertEquals(generated, tutor.idle().reading)
            assertEquals(40, localReadings.flatMap { it.ids }.toSet().size)
            for (local in localReadings) {
                tutor.read(local.article.id)
                val reading = tutor.idle().reading!!
                assertTrue(reading.missing.isEmpty())
                assertEquals(local.ids.size, reading.words.size)
            }
            tutor.deleteThread(thread.id)
            tutor.idle()
            assertTrue(db.journal().messages(thread.id).isEmpty())
            tutor.deleteArticle(generated.article.id)
            tutor.idle()
            assertTrue(db.journal().articleWords(generated.article.id).isEmpty())
        } finally {
            scope.cancel()
            store.clear()
            db.close()
            context.deleteDatabase(name)
        }
    }
}
