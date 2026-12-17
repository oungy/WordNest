package io.github.oungy.wordnest.ui.learning

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleSentenceTest {
    @Test
    fun highlightsWholeTargetWordsWithoutChangingTheSentence() {
        val sentence = "Review the reviewer’s notes, then review your slides."
        val result = highlightExampleWord(sentence, "review")

        assertEquals(sentence, result.text)
        assertEquals(listOf("Review", "review"), result.spanStyles.map { sentence.substring(it.start, it.end) })
        assertTrue(result.spanStyles.all { it.item.fontWeight == FontWeight.Bold })
    }
}
