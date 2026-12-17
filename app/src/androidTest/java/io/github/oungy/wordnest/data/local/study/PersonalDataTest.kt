package io.github.oungy.wordnest.data.local.study

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.data.backup.BackupRepository
import io.github.oungy.wordnest.data.backup.IncompatibleBackup
import io.github.oungy.wordnest.data.wordpacks.*
import io.github.oungy.wordnest.domain.Rating
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PersonalDataTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "self-use-test.db"
    private val db = StudyDatabase.open(context, name)
    private val day = LocalDate.of(2026, 12, 17)
    private var clockDay = day
    private val study = StudyRepository(db, context.assets) { clockDay }
    private val books = WordPackImporter(db)
    private val library = LibraryRepository(db)
    private val dao = db.journal()
    private val file = File(context.cacheDir, "restore-test.tmp")

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
        file.delete()
    }

    @Test fun allLevelsInstallOfflineAndSelectionIsIdempotent() = runBlocking {
        val start = android.os.SystemClock.elapsedRealtime()
        study.selectPacks(atlasSizes.keys)
        val installed = android.os.SystemClock.elapsedRealtime()
        study.selectPacks(atlasSizes.keys)
        val dash = study.ensurePlan(day)
        assertEquals(7298, dash.packs.sumOf { it.total })
        assertEquals("library", dash.nextNewWord?.spelling)
        assertTrue(dash.nextNewWord!!.uk.isNotEmpty())
        val beforeRate = android.os.SystemClock.elapsedRealtime()
        assertTrue(study.rate(day, StudyMode.New, dash.nextNewWord!!.id, Rating.Unsure).accepted)
        android.util.Log.i("WordNestBench", "sixLevelsMs=" + (installed - start) +
            " rateMs=" + (android.os.SystemClock.elapsedRealtime() - beforeRate))
        assertEquals(1, study.dashboard(day.plusDays(2)).dueCount)
        val stream = ByteArrayOutputStream()
        val backup = BackupRepository(db)
        backup.export(file) { stream }
        val stats = backup.preview(stream.toByteArray().inputStream(), file)
        assertEquals(7298, stats.words)
        backup.restore(file, stats)
        assertEquals(1, study.dashboard(day).newCompleted)
        assertEquals(dash.nextNewWord, db.studyDao().word("atlas-library"))
    }

    @Test fun offlineLookupDoesNotInstallBooksAndSavingKeepsStableIds() = runBlocking {
        val lookup = OfflineDictionary(context.assets, db.libraryDao())
        db.seedFixtures()
        study.selectPacks(setOf(CampusPackId))
        val plan = study.ensurePlan(day)
        val word = lookup.lookup("Libraries").single()
        assertEquals("library", word.spelling)
        assertEquals("carriage", lookup.lookup("carriage").single().spelling)
        assertEquals("atlas-library", lookup.search("library", emptySet()).first().id)
        assertTrue(lookup.search("图书馆", emptySet()).any { it.id == word.id })
        assertTrue(lookup.search("library", setOf(word.id)).none { it.id == word.id })
        assertFalse(db.studyDao().hasPack("atlas-A1"))
        assertNull(db.studyDao().word(word.id))
        library.setSaved(word, true)
        assertTrue(db.libraryDao().isSaved(word.id).first())
        assertFalse(db.studyDao().hasPack("atlas-A1"))
        study.addToDictionary("atlas-A1")
        assertEquals(word, db.studyDao().word(word.id))
        assertTrue(db.libraryDao().isSaved(word.id).first())
        assertEquals(plan.nextNewWord, study.dashboard(day).nextNewWord)
        for (level in atlasSizes.keys) {
            val last = readLevel(context.assets, level).last()
            assertEquals(last, lookup.lookup(last.spelling, true).single())
        }
    }

    @Test fun previewAndDictionaryAreIndependentFromPlanAndFirstStudy() = runBlocking {
        val previews = readLevel(context.assets, "atlas-A1", 3)
        assertEquals(3, previews.size)
        assertFalse(db.studyDao().hasPack("atlas-A1"))
        db.seedFixtures()
        study.selectPacks(setOf(CampusPackId))
        val before = study.ensurePlan(day)
        study.addToDictionary("atlas-A1")
        study.addToDictionary("atlas-A1")
        val after = study.dashboard(day)
        assertEquals(before.selectedPackIds, after.selectedPackIds)
        assertEquals(before.nextNewWord, after.nextNewWord)
        assertEquals(785, db.studyDao().packWordIds("atlas-A1").size)
        assertEquals(previews, db.studyDao().packWords("atlas-A1").take(3))
        val library = requireNotNull(decodeReference(previews.first().reference))
        assertEquals("资料库；收藏", library.senses.single().zh)
        assertEquals(listOf("librarian (n.)"), library.family)
        assertTrue(library.example.contains("libraries"))
        assertNull(decodeReference("[]"))
    }

    @Test fun newNotebookAndFirstWordAreOneTransaction() = runBlocking {
        db.seedFixtures()
        val word = library.snapshot().words.first().word.id
        library.saveNotebook(null, "Travel", word)
        val book = library.snapshot().notebooks.single()
        assertEquals(listOf(NotebookWord(book.id, word)), library.snapshot().memberships)
        assertTrue(runCatching { library.saveNotebook(null, "Invalid", "missing") }.isFailure)
        assertEquals(listOf(book), library.snapshot().notebooks)
    }

    @Test fun multiWordQueueKeepsCountsAndConsumesOnlyTheDisplayedCard() = runBlocking {
        study.setDailyLimit(6)
        db.seedFixtures()
        study.selectPacks(setOf(CampusPackId))
        var today = study.ensurePlan(day)
        val learned = mutableListOf<String>()
        repeat(6) { i ->
            val id = today.nextNewWord!!.id
            learned += id
            today = study.rate(day, StudyMode.New, id, Rating.Forgot).dashboard
            assertEquals(5 - i, today.pendingCount)
            assertEquals(i + 1, today.newCompleted)
            assertFalse(study.rate(day, StudyMode.New, id, Rating.Forgot).accepted)
        }
        assertNull(today.nextNewWord)
        study.selectPacks(emptySet())
        val tomorrow = day.plusDays(1)
        clockDay = tomorrow
        var reviewing = study.dashboard(tomorrow)
        assertEquals(6, reviewing.dueCount)
        for (id in learned.sorted()) {
            assertEquals(id, reviewing.nextDueWord?.id)
            val count = reviewing.dueCount
            reviewing = study.rate(tomorrow, StudyMode.Review, id, Rating.Remembered).dashboard
            assertEquals(count - 1, reviewing.dueCount)
            assertFalse(study.rate(tomorrow, StudyMode.Review, id, Rating.Remembered).accepted)
        }
        assertNull(reviewing.nextDueWord)
        assertEquals(6, reviewing.activity.last().reviews)
        assertEquals(6, study.dashboard(tomorrow.plusDays(3)).dueCount)
        assertEquals(3, study.dashboard(tomorrow.plusDays(3)).nextDueCard?.intervalDays)
    }

    private fun pack(version: Int, content: String) =
        parseBook(("#wordnest\ttravel\t" + version + "\tTrip\n" + content).byteInputStream(), "list.tsv")

    @Test fun revisionsCannotChangeIdentityOrEraseProgressAndNotes() = runBlocking {
        val original = pack(1, "pass\t通过\t\t\tv.\tpass\tp1\nreturn\t返回")
        books.install(original)
        study.selectPacks(setOf(original.id))
        val word = study.ensurePlan(day).nextNewWord!!
        check(study.rate(day, StudyMode.New, word.id, Rating.Forgot).accepted)
        library.setSaved(word.id, true)
        dao.writeNote(WordNote(word.id, "my note"))
        assertEquals(ImportProblem.Same, (runCatching { books.install(original) }.exceptionOrNull() as PackException).issue)
        assertEquals(ImportProblem.Changed, (runCatching { books.install(pack(1, "a\t一")) }.exceptionOrNull() as PackException).issue)
        val changed = pack(2, "road\t路\t\t\tn.\troad\tp1")
        assertEquals(ImportProblem.Identity, (runCatching { books.install(changed) }.exceptionOrNull() as PackException).issue)
        assertEquals(original.words, db.studyDao().packWords(original.id))
        books.install(pack(2, "pass\t经过\t\t\tv.\tpass\tp1\nroute\t路线"))
        assertEquals("return", study.dashboard(day).nextNewWord?.spelling)
        assertEquals("经过", study.dashboard(day.plusDays(1)).nextDueWord?.chineseDefinition)
        assertTrue(library.snapshot().words.single { it.saved }.mistaken)
        assertEquals("my note", dao.note(word.id).first())
        assertEquals(ImportProblem.Older, (runCatching { books.install(original) }.exceptionOrNull() as PackException).issue)
    }

    @Test fun versionOneBackupResumesOldGoalEditAndRotatesAtTheEndOfThePlan() = runBlocking {
        val backups = BackupRepository(db)
        val fixture = InstrumentationRegistry.getInstrumentation().context.assets.open("backup-1-study.json")
        val preview = backups.preview(fixture, file)
        backups.restore(file, preview)
        clockDay = LocalDate.ofEpochDay(100)
        val data = study.dashboard(clockDay)
        assertEquals(1, data.newCompleted)
        assertEquals(3, data.plan?.goal)
        assertTrue(db.libraryDao().isSaved("a").first())
        assertEquals("b", study.ensurePlan(clockDay).nextNewWord?.id)
        assertEquals("a", study.dashboard(clockDay.plusDays(1)).nextDueWord?.id)
    }

    @Test fun reselectingTheOriginalBooksAfterClearingALegacyPlanRestartsRotation() = runBlocking {
        val backups = BackupRepository(db)
        val fixture = InstrumentationRegistry.getInstrumentation().context.assets.open("backup-1-study.json")
        val preview = backups.preview(fixture, file)
        backups.restore(file, preview)
        clockDay = LocalDate.ofEpochDay(100)
        study.selectPacks(emptySet())
        study.selectPacks(setOf("one", "two"))
        db.close()
        val reopened = StudyDatabase.open(context, name)
        try {
            val resumed = StudyRepository(reopened, context.assets) { clockDay }.ensurePlan(clockDay)
            assertEquals(1, resumed.newCompleted)
            assertEquals("c", resumed.nextNewWord?.id)
            assertEquals(listOf("one"), resumed.pendingPackIds)
        } finally {
            reopened.close()
        }
    }

    @Test fun backupKeepsAnExtraCardAndItsRotationButDoesNotExportTheBreakFlag() = runBlocking {
        db.seedFixtures()
        study.selectPacks(setOf("fixture-foundations", "fixture-everyday", CampusPackId))
        study.setDailyLimit(1)
        val id = study.ensurePlan(day).nextNewWord!!.id
        assertTrue(study.rate(day, StudyMode.New, id, Rating.Unsure).offerBreak)
        assertEquals("route-noun", study.ensurePlan(day).nextNewWord?.id)
        val backup = BackupRepository(db)
        val output = ByteArrayOutputStream()
        backup.export(file) { output }
        assertFalse(output.toString("UTF-8").contains("daily_goal_notices"))
        val preview = backup.preview(output.toByteArray().inputStream(), file)
        val otherName = "clean-extra.db"
        context.deleteDatabase(otherName)
        val other = StudyDatabase.open(context, otherName)
        try {
            BackupRepository(other).restore(file, preview)
            val restored = StudyRepository(other, context.assets) { day }
            val data = restored.dashboard(day)
            assertEquals("route-noun", data.nextNewWord?.id)
            assertEquals(listOf("fixture-everyday"), data.pendingPackIds)
            restored.setDailyLimit(2)
            val answer = restored.rate(day, StudyMode.New, "route-noun", Rating.Unsure)
            assertFalse(answer.offerBreak)
            assertEquals("schedule-noun", answer.dashboard.nextNewWord?.id)
        } finally {
            other.close()
            context.deleteDatabase(otherName)
        }
    }

    @Test fun backupRoundTripAndRollbackEvenAfterClearingTables() = runBlocking {
        db.seedFixtures()
        study.selectPacks(setOf(CampusPackId))
        val word = study.ensurePlan(day).nextNewWord!!
        study.rate(day, StudyMode.New, word.id, Rating.Forgot)
        library.saveNotebook(null, "Notes")
        library.setWords(library.snapshot().notebooks.single().id, setOf(word.id))
        library.setSaved(word.id, true)
        dao.writeNote(WordNote(word.id, "一条笔记"))
        val personal = io.github.oungy.wordnest.domain.reading.personalReading("Somewhere", "The last train.", "")
        dao.addArticle(personal.article)
        dao.addArticle(Article("a", "Title", "A schedule.", "日程。", "time", "B1", "model", 1))
        dao.addTargets(listOf(ArticleWord("a", word.id, 0, true)))
        dao.saveConversation(Conversation("private", "secret-chat", "", "", 1))
        val repo = BackupRepository(db)
        val bytes = ByteArrayOutputStream()
        repo.export(file) { bytes }
        val raw = bytes.toString("UTF-8")
        assertFalse(raw.contains("secret-chat"))
        val preview = repo.preview(bytes.toByteArray().inputStream(), file)
        assertEquals(1, preview.learned)
        assertEquals(2, preview.articles)
        val frozen = library.snapshot()
        library.saveNotebook(null, "New")
        val original = library.snapshot()
        file.writeText(raw.replace("一条笔记", "不同的内容"))
        assertTrue(runCatching { repo.restore(file, preview) }.isFailure)
        assertEquals(original, library.snapshot())
        assertTrue(runCatching {
            repo.preview(raw.replace("\"version\":3", "\"version\":9").byteInputStream(), file)
        }.exceptionOrNull() is IncompatibleBackup)
        assertTrue(runCatching { repo.preview(raw.dropLast(20).byteInputStream(), file) }.isFailure)
        file.writeText(raw)
        repo.restore(file, preview)
        assertEquals(frozen, library.snapshot())
        assertEquals("secret-chat", dao.conversation("private")?.title)
        val targetName = "clean-restore.db"
        context.deleteDatabase(targetName)
        val target = StudyDatabase.open(context, targetName)
        try {
            BackupRepository(target).restore(file, preview)
            assertEquals(frozen, LibraryRepository(target).snapshot())
            assertEquals("一条笔记", target.journal().note(word.id).first())
            assertEquals(listOf(word), target.journal().articleWords("a"))
            assertEquals(personal.article, target.journal().article(personal.article.id))
            assertEquals(1, StudyRepository(target, context.assets).dashboard(day).newCompleted)
            assertNull(target.journal().conversation("private"))
        } finally {
            target.close()
            context.deleteDatabase(targetName)
        }
    }
}
