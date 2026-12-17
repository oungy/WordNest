package io.github.oungy.wordnest.ui.library

import io.github.oungy.wordnest.data.local.study.PackProgress
import io.github.oungy.wordnest.data.wordpacks.atlasSizes
import org.junit.Assert.*
import org.junit.Test

class BookCatalogTest {
    private val titles = atlasSizes.keys.associateWith { if (it == "atlas-B1") "学习与交流" else "Level" }
    private val b1 = PackProgress("atlas-B1", 22, 1465)
    private val personal = PackProgress("personal-abcd", 1, 6, "基础高频词")
    private val catalog = bookCatalog(listOf(personal, b1), setOf(personal.id, b1.id), titles)

    @Test fun twoFiltersShareTheSameEntriesProgressAndSelection() {
        val all = catalog.filtered(BookGroup.All, "")
        val college = catalog.filtered(BookGroup.College, "")
        assertEquals(7, all.size)
        assertEquals(7, all.map { it.id }.distinct().size)
        assertEquals(listOf("B1", "B2", "C1"), college.map { it.level })
        assertSame(all.single { it.id == b1.id }, college.first())
        assertEquals(22, college.first().learned)
        assertTrue(college.first().selected)
        assertFalse(college.last().installed)
        assertEquals(1608, college.last().total)
        assertEquals(6, all.single { it.id == personal.id }.total)
        assertEquals(6, bookCatalog(emptyList(), emptySet(), titles).size)
    }

    @Test fun filteringNeverDropsAnotherSelectionOrPromotesAPersonalLookalike() {
        assertEquals("atlas-B1", catalog.filtered(BookGroup.College, " b1 ").single().id)
        assertEquals("atlas-B1", catalog.filtered(BookGroup.All, "交流").single().id)
        assertEquals(personal.id, catalog.filtered(BookGroup.All, "高频").single().id)
        assertTrue(catalog.filtered(BookGroup.College, "高频").isEmpty())
        val copy = personal.copy(title = "B1 学习与交流")
        assertEquals(3, bookCatalog(listOf(copy), emptySet(), titles).filtered(BookGroup.College, "").size)
        assertEquals(2, catalog.count { it.selected })
    }
}
