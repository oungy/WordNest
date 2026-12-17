package io.github.oungy.wordnest.data.wordpacks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class WordPackImporterTest {
    private fun parse(s: String, name: String = "My list.tsv") = parseBook(s.byteInputStream(), name)

    @Test fun bomQuotesAndDuplicates() {
        val book = parse("\uFEFFword,meaning,example\r\nbook,预订,\"A \"\"room\"\", please.\"\r\nbook,预订,\"A \"\"room\"\", please.\"\r\n")
        assertEquals("My list", book.name)
        assertEquals(1, book.skipped)
        assertEquals("A \"room\", please.", book.words.single().example)
    }

    @Test fun aRevisionKeepsSenseIdsEvenAfterReorderingOrRenaming() {
        val first = parse("#wordnest\tsample\t1\tFirst\nbook\t预订\t\t\tv.\treserve\tb1\nbook\t书\t\t\tn.\tvolume\tb2")
        val next = parse("#wordnest\tsample\t2\tNext\nbook\t图书\t\t\tn.\tvolume\tb2\nbook\t订房\t\t\tv.\treserve\tb1", "v2.csv")
        assertEquals(first.id, next.id)
        assertEquals(first.words.map { it.id }.reversed(), next.words.map { it.id })
        assertNotEquals(first.words[0].id, first.words[1].id)
    }

    @Test fun conflictingRowsAreRejectedWithOriginalLine() {
        val failure = assertThrows(PackException::class.java) { parse("# note\nbook\t书\nBook\t预订") }
        assertEquals(3, failure.line)
        assertEquals(ImportProblem.Duplicate, failure.issue)
    }

    @Test fun rejectsBrokenRowsAndOversizeInput() {
        for (s in listOf("", "#wordnest\tbad\t0\t名\nhi\t好", "hi", "hi,", "a,\"open", "a,\"x\"y", "a,\u0000", "a\t好\t\t错")) {
            assertThrows(PackException::class.java) { parse(s) }
        }
        assertThrows(java.io.IOException::class.java) { parseBook(byteArrayOf(-1, -2, -1).inputStream(), "file") }
        assertEquals(ImportProblem.TooLarge, assertThrows(PackException::class.java) {
            parse("a".repeat(4_000_001))
        }.issue)
    }
}
