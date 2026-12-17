package io.github.oungy.wordnest.domain

import io.github.oungy.wordnest.data.local.study.Exchange
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.data.remote.deepseek.*
import io.github.oungy.wordnest.domain.chat.*
import io.github.oungy.wordnest.domain.reading.*
import org.junit.Assert.*
import org.junit.Test

class TutorTest {
    private val target = StudyWord("one", "art", "n.", "art", "艺术", "", "")
    private val words = listOf(target, target.copy(id = "two", spelling = "artisan"))
    private val prompt = readingPrompt(words, "Museum", "B1")
    private val end = "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"
    private val chunk = "data: {\"choices\":[{\"delta\":{\"content\":\"艺术\",\"reasoning_content\":\"hidden\"}}]}\n\n"

    @Test fun readsOnlyVisibleSseContent() {
        val parts = mutableListOf<String>()
        val stream = ": keepalive\n\n" + chunk + "data: {\"choices\":[]}\n\n" + chunk + end
        assertEquals("艺术艺术", consumeStream(stream.reader().buffered()) { parts.add(it) })
        assertEquals(listOf("艺术", "艺术"), parts)
    }

    @Test fun failureAndCancellationAreNeverCompleted() {
        for (stream in listOf(chunk, chunk + "data: [DONE]\n\n", chunk + end.replace("stop", "length"),
            chunk + "data: {bad}\n\n", end, "data: {\"error\":{}}\n\n")) {
            assertThrows(AiFailure::class.java) { consumeStream(stream.reader().buffered()) {} }
        }
        assertThrows(kotlinx.coroutines.CancellationException::class.java) {
            consumeStream((chunk + end).reader().buffered()) { throw kotlinx.coroutines.CancellationException() }
        }
    }

    @Test fun modelDiscoveryAndPayload() {
        val choices = parseModels("""{"data":[{"id":"new-model"},{"id":"bad header"},{"id":"new-model"}]}""")
        assertEquals(listOf("new-model"), choices)
        val obj = strictObject(requestBody(choices.single(), prompt, true))
        assertTrue(obj["stream"].asBoolean)
        assertEquals("disabled", obj["thinking"].asJsonObject.text("type"))
        assertEquals("json_object", obj["response_format"].asJsonObject.text("type"))
        assertFalse(obj.has("key"))
        assertThrows(AiFailure::class.java) { parseModels("""{"data":[]}""") }
    }

    @Test fun handlesServiceErrors() {
        assertEquals(listOf(AiIssue.Auth, AiIssue.Balance, AiIssue.RateLimit, AiIssue.Timeout, AiIssue.Busy, AiIssue.Request),
            listOf(401, 402, 429, 504, 503, 422).map(::httpIssue))
        assertTrue(looksLikeKey("sk-" + "x".repeat(24)))
    }

    @Test fun historyUsesCompletePairsAndExplicitContextOnly() {
        val history = (1..14).map { Exchange("$it", "chat", "q$it", "a$it", "m", it != 13) }
        val chat = chatPrompt(wordContext(listOf(target)), history, "explain", true)
        assertTrue(chat.truncated)
        assertEquals(19, chat.messages.size)
        assertFalse(chat.messages.any { it.text in listOf("q1", "a13", "q13") })
        assertEquals("a14", chat.messages[chat.messages.lastIndex - 1].text)
        assertFalse(chatPrompt(ContextSelection(), emptyList(), "test", false).messages.any { it.text.contains("艺术") })
    }

    @Test fun coverageUsesWholeWordsAndPlainTextOnly() {
        val raw = """{"title":"A gallery","body":"A young painter saw ART in a room filled with charts.","translation":"年轻画家在满是图表的房间里看到了艺术。"}"""
        val reading = decodeReading(raw, words, "Museum", "B1", "test")
        assertEquals(listOf(words[1]), reading.missing)
        assertFalse(targetPattern("art").containsMatchIn("charts; artiSt; art2; 1art"))
        assertTrue(targetPattern("C++").containsMatchIn("I study C++."))
        for (broken in listOf("  ", "{}", raw + "{}", raw.replace("ART", "craft"), raw.replace("title", "heading"))) {
            assertThrows(AiFailure::class.java) { decodeReading(broken, words, "Museum", "B1", "test") }
        }
    }
}
