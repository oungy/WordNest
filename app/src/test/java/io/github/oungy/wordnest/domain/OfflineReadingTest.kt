package io.github.oungy.wordnest.domain

import io.github.oungy.wordnest.domain.reading.*
import org.junit.Assert.*
import org.junit.Test

class OfflineReadingTest {
    @Test fun receivingSharedTextDoesNotAcceptSecretsOrLinksAsPassages() {
        assertEquals(ReceivedText.Word("carriage"), classifyReceived(" carriage "))
        assertEquals(ReceivedText.Passage("A train leaves."), classifyReceived("A train leaves."))
        assertEquals(ReceivedText.TooLong, classifyReceived("x".repeat(6001)))
        assertEquals(ReceivedText.Sensitive, classifyReceived("sk-" + "a".repeat(32)))
        for (value in listOf("https://example.org", null, "  ", "123", "text\u0000")) {
            assertEquals(ReceivedText.Unsupported, classifyReceived(value))
        }
    }

    @Test fun tokenBoundariesRespectApostrophesAndPunctuation() {
        val line = "“Don’t skip re-reading,” she said.\nYes."
        assertNull(wordAt(line, -1))
        assertNull(wordAt(line, 0))
        assertEquals("Don’t", wordAt(line, 4))
        assertEquals("re-reading", wordAt(line, line.indexOf('-')))
        assertNull(wordAt(line, line.indexOf(',')))
        assertNull(wordAt(line, line.indexOf('\n')))
        assertEquals("Yes", wordAt(line, line.lastIndexOf('s')))
        assertNull(wordAt(line, line.length))
    }

    @Test fun inflectionsAreSuggestionsAndNeverOverwriteCoverage() {
        val forms = mapOf("libraries" to "library", "Happier" to "happy", "studied" to "study",
            "glowing" to "glow", "Running" to "run", "took" to "take", "smiled" to "smile",
            "reader’s" to "reader", "boxes" to "box")
        for ((input, expected) in forms) {
            assertEquals(input.lowercase().replace('’', '\''), lookupForms(input).first())
            assertTrue(input, expected in lookupForms(input))
            assertFalse(targetPattern(expected).containsMatchIn(input.takeUnless { it.contains('’') }.orEmpty()))
        }
        assertTrue(lookupForms(" ").isEmpty())
    }

    @Test fun pasteAcceptsOptionalTranslationAndRejectsBlankHugeOrSensitiveContent() {
        val text = personalReading("  A walk  ", "  A fox.\nA lake. ", "")
        assertEquals("A walk", text.article.title)
        assertEquals("A fox.\nA lake.", text.article.body)
        assertTrue(text.article.id.startsWith("clip-"))
        assertTrue(text.words.isEmpty())
        for (bad in listOf(" ", "没有英语", "a".repeat(6001), "a\u0000b", "sk-" + "x".repeat(20))) {
            assertTrue(runCatching { personalReading("title", bad, "") }.isFailure)
        }
    }
}
