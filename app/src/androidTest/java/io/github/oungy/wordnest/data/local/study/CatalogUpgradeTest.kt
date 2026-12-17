package io.github.oungy.wordnest.data.local.study

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.data.backup.BackupRepository
import io.github.oungy.wordnest.data.wordpacks.WordPackImporter
import io.github.oungy.wordnest.data.wordpacks.parseBook
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.reading.personalReading
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogUpgradeTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val name = "catalog-upgrade.db"
    private val db = StudyDatabase.open(context, name)
    private val day = LocalDate.ofEpochDay(100)
    private val study = StudyRepository(db, context.assets) { day }
    private val library = LibraryRepository(db)
    private val importer = WordPackImporter(db)
    private val backups = BackupRepository(db)
    private val file = File(context.cacheDir, "catalog-upgrade.tmp")
    private val retired = setOf("foundations", "everyday", "campus-and-projects")

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
        file.delete()
    }

    private suspend fun roundTrip(): String {
        val bytes = ByteArrayOutputStream()
        backups.export(file) { bytes }
        val raw = bytes.toString("UTF-8")
        assertTrue(raw.contains("\"version\":3"))
        val preview = backups.preview(raw.byteInputStream(), file)
        assertEquals(0, preview.books)
        backups.restore(file, preview)
        return raw
    }

    @Test fun noBookIsInstalledByReadingTheDashboardOrLibrary() = runBlocking {
        assertTrue(study.dashboard(day).packs.isEmpty())
        assertTrue(library.snapshot().words.isEmpty())
        assertNull(study.ensurePlan(day).nextNewWord)
        assertTrue(study.dashboard(day).packs.isEmpty())
        assertFalse(context.assets.list("wordpacks").orEmpty().contains("campus-and-projects.json"))
    }

    @Test fun personalListNamedLikeAnOldBookSurvivesImportAndRestore() = runBlocking {
        val text = "cat\t猫\ndog\t狗\nfish\t鱼\nhorse\t马\nbird\t鸟\nfox\t狐狸"
        val book = parseBook(text.byteInputStream(), "基础高频词.tsv")
        importer.install(book)
        study.selectPacks(setOf(book.id))
        val output = ByteArrayOutputStream()
        backups.export(file) { output }
        val preview = backups.preview(output.toByteArray().inputStream(), file)
        assertEquals(1, preview.books)
        assertEquals(6, preview.words)
        backups.restore(file, preview)
        val dashboard = study.ensurePlan(day)
        assertEquals(listOf(book.id), dashboard.selectedPackIds)
        assertEquals("基础高频词", dashboard.packs.single().title)
        assertEquals(6, dashboard.packs.single().total)
        assertEquals("cat", dashboard.nextNewWord?.spelling)
        for (id in retired) assertTrue(runCatching { importer.install(book.copy(id = id)) }.isFailure)
    }

    @Test fun onlyAnArticleCanRoundTripWithoutWordsOrBooks() = runBlocking {
        val article = personalReading("Travel", "We are here.", "").article
        db.journal().addArticle(article)
        val raw = roundTrip()
        val preview = backups.preview(raw.byteInputStream(), file)
        assertEquals(0, preview.words)
        assertEquals(1, preview.articles)
        assertEquals(article, db.journal().article(article.id))
        assertTrue(runCatching { backups.preview(raw.replace("\"version\":3", "\"version\":2").byteInputStream(), file) }.isFailure)
        assertTrue(runCatching { backups.preview(raw.replace("\"notebooks\":[],", "").byteInputStream(), file) }.isFailure)
    }

    @Test fun savedDictionaryWordCanRoundTripWithoutInstallingItsLevel() = runBlocking {
        val word = readLevel(context.assets, "atlas-A1", 1).single()
        library.setSaved(word, true)
        roundTrip()
        assertTrue(db.libraryDao().isSaved(word.id).first())
        assertTrue(study.dashboard(day).packs.isEmpty())
        assertEquals(1, library.snapshot().words.size)
    }

    @Test fun emptyOrPreferenceOnlyLibraryNeverOpensTheOutput() = runBlocking {
        study.dashboard(day)
        study.setDailyLimit(10)
        var opened = false
        val result = runCatching { backups.export(file) { opened = true; ByteArrayOutputStream() } }
        assertFalse(opened)
        assertTrue(result.isFailure)
    }

    private fun alteredBackup(version: Int, change: (JSONObject) -> Unit): String {
        val json = instrumentation.context.assets.open("backup-2-mixed.json").bufferedReader().use {
            JSONObject(it.readText())
        }.put("version", version)
        val tables = json.getJSONObject("tables")
        change(tables)
        val sum = MessageDigest.getInstance("SHA-256")
        fun add(value: Any) {
            val bytes = value.toString().toByteArray()
            for (shift in 24 downTo 0 step 8) sum.update((bytes.size ushr shift).toByte())
            sum.update(bytes)
        }
        if (version == 3) add(version)
        add(json.getLong("created"))
        for (table in tables.keys()) {
            add(table)
            val rows = tables.getJSONArray(table)
            for (i in 0 until rows.length()) {
                val row = rows.getJSONArray(i)
                for (j in 0 until row.length()) add(row.get(j))
            }
        }
        return json.put("sha256", sum.digest().joinToString("") { "%02x".format(it) }).toString()
    }

    @Test fun validDigestCannotAuthorizeAnEmptyReplacementOrBrokenReference() = runBlocking {
        library.saveNotebook(null, "Keep me")
        val before = library.snapshot()
        val empty = alteredBackup(3) { tables ->
            for (name in tables.keys()) tables.put(name, JSONArray())
        }
        assertTrue(runCatching { backups.preview(empty.byteInputStream(), file) }.exceptionOrNull()
            is io.github.oungy.wordnest.data.backup.EmptyBackup)
        val bad = alteredBackup(2) { tables ->
            tables.getJSONArray("saved_words").getJSONArray(0).put(0, "missing")
        }
        val preview = backups.preview(bad.byteInputStream(), file)
        assertTrue(runCatching { backups.restore(file, preview) }.isFailure)
        assertEquals(before, library.snapshot())
        assertTrue(study.dashboard(day).packs.isEmpty())
    }

    @Test fun catalogVisibilityTracksActiveDataAndRejectsARevivedOldSource() = runBlocking {
        assertFalse(db.studyDao().hasBackupContent().first())
        library.saveNotebook(null, "Keep me")
        assertTrue(db.studyDao().hasBackupContent().first())
        val bad = alteredBackup(2) { tables ->
            // A forged, otherwise valid source points at a different retired book.
            tables.getJSONArray("daily_plan_sources").getJSONArray(1).put(2, "everyday")
        }
        val preview = backups.preview(bad.byteInputStream(), file)
        assertTrue(runCatching { backups.restore(file, preview) }.isFailure)
        assertEquals("Keep me", library.snapshot().notebooks.single().name)
    }

    @Test fun wrongActiveSourceCannotReviveExclusiveRetiredWords() = runBlocking {
        library.saveNotebook(null, "Keep me")
        val before = library.snapshot()
        for (version in 2..3) {
            val bad = alteredBackup(version) { tables ->
                tables.getJSONArray("daily_plan_sources").getJSONArray(1).put(2, "personal-abc")
            }
            val result = runCatching {
                val preview = backups.preview(bad.byteInputStream(), file)
                backups.restore(file, preview)
            }
            assertTrue("Wrong source accepted in format $version", result.isFailure)
            assertEquals(before, library.snapshot())
        }
    }

    @Test fun validPersonalRevisionMayDropAQueuedWordAndStillRestore() = runBlocking {
        fun book(version: Int, words: String) = parseBook(
            ("#wordnest\tcustom\t$version\t基础高频词\n" + words).byteInputStream(), "custom.tsv",
        )
        val original = book(1, "ship\t船\nsea\t海")
        importer.install(original)
        study.selectPacks(setOf(original.id))
        val pending = study.ensurePlan(day).nextNewWord!!
        importer.install(book(2, "sea\t海"))
        val bytes = ByteArrayOutputStream()
        backups.export(file) { bytes }
        val preview = backups.preview(bytes.toByteArray().inputStream(), file)
        backups.restore(file, preview)
        assertEquals("ship", pending.spelling)
        assertEquals(pending.id, study.dashboard(day).nextNewWord?.id)
        assertEquals(listOf("sea"), db.studyDao().packWords(original.id).map { it.spelling })
    }

    @Test fun restoringV2KeepsAnswersAndPersonalReferencesButOnlyActivePendingSources() = runBlocking {
        val preview = backups.preview(instrumentation.context.assets.open("backup-2-mixed.json"), file)
        assertEquals(1, preview.books)
        assertEquals(5, preview.words)
        backups.restore(file, preview)
        val data = study.dashboard(day)
        assertEquals(listOf("personal-abc"), data.packs.map { it.id })
        assertEquals(listOf("personal-abc"), data.selectedPackIds)
        assertEquals(listOf("personal-abc"), data.pendingPackIds)
        assertEquals(listOf("personal-abc"), data.planPackIds)
        assertEquals(2, data.pendingCount)
        assertEquals(1, data.newCompleted)
        assertEquals("shared", data.nextNewWord?.id)
        assertEquals("new", study.rate(day, StudyMode.New, "shared", Rating.Remembered).dashboard.nextNewWord?.id)
        assertEquals("postpone-verb", study.dashboard(day.plusDays(1)).nextDueWord?.id)
        assertNull(db.studyDao().reviewState("atlas-postpone"))
        assertTrue(db.libraryDao().isSaved("saved").first())
        assertEquals("history", db.journal().note("noted").first())
        assertEquals(setOf("postpone-verb", "shared", "new", "noted", "saved"),
            library.snapshot().words.map { it.word.id }.toSet())
        assertTrue(db.libraryDao().pick("*", "pending", 100, 30).isEmpty())
        assertTrue(db.libraryDao().matches(listOf("pending")).isEmpty())
        assertNull(db.studyDao().lastBook(100))
        for (id in retired) {
            assertTrue(db.studyDao().packWords(id).isEmpty())
            assertTrue(db.studyDao().packWordIds(id).isEmpty())
            assertTrue(runCatching { study.selectPacks(setOf(id)) }.isFailure)
            assertTrue(runCatching { study.addToDictionary(id) }.isFailure)
        }
        val bytes = ByteArrayOutputStream()
        backups.export(file) { bytes }
        val again = backups.preview(bytes.toByteArray().inputStream(), file)
        assertEquals(1, again.books)
        assertEquals(5, again.words)
        backups.restore(file, again)
        assertEquals("new", study.dashboard(day).nextNewWord?.id)
    }
}
