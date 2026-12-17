package io.github.oungy.wordnest.ui.learning

import io.github.oungy.wordnest.domain.reading.localReadings
import io.github.oungy.wordnest.domain.reading.recommendReading
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ReadingAndSpeechTest {
    @Test fun boundedSpeechDoesNotCutSurrogatePairsOrRunOffTheEnd() {
        val message = "The blue door.\nA friendly dog. " + "abcdefghi🐶".repeat(400)
        val pieces = speechChunks(message, 10)
        assertEquals(message, pieces.joinToString(""))
        assertTrue(pieces.all { it.length <= 10 && !it.first().isLowSurrogate() && !it.last().isHighSurrogate() })
        assertTrue(speechChunks("  ", 4).isEmpty())
        assertEquals(listOf("a\n", "b"), speechChunks("a\nb", 2))
    }

    @Test fun offlineSelectionUsesSenseIdsAndRotatesTies() {
        val date = LocalDate.of(2026, 12, 17)
        val set = List(localReadings.size) { recommendReading(date.plusDays(it.toLong()), emptySet()) }.toSet()
        assertEquals(localReadings.toSet(), set)
        assertEquals("local-sound", recommendReading(date, setOf("atlas-postpone")).article.id)
        assertEquals("local-receipt", recommendReading(date, setOf("book-verb")).article.id)
        assertEquals("local-train", recommendReading(date, setOf("book-noun")).article.id)
        assertEquals("local-sound", recommendReading(date,
            setOf("book-noun", "assignment-noun", "submit-verb")).article.id)
    }
}
