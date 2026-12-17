package io.github.oungy.wordnest.data.local.study

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.oungy.wordnest.domain.Rating
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "study-instrumentation.db"
    private val today = LocalDate.of(2026, 11, 18)
    private lateinit var database: StudyDatabase
    private lateinit var repository: StudyRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(databaseName)
        reopen()
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun selectionAndLimitChangesApplyAfterTheSavedPlanAndSurviveReopening() = runBlocking {
        assertTrue(repository.dashboard(today).selectedPackIds.isEmpty())
        assertNull(repository.ensurePlan(today).plan)
        repository.selectPacks(setOf("everyday", "foundations"))
        repository.setDailyLimit(3)
        val plans = List(2) { async { repository.ensurePlan(today) } }.awaitAll()
        assertEquals(plans[0], plans[1])
        assertEquals(listOf("notice-verb", "route-noun", "steady-adjective"), planWords(today))
        assertEquals(3, plans.first().plan?.goal)

        val answers = List(2) {
            async { repository.rate(today, StudyMode.New, "notice-verb", Rating.Forgot) }
        }.awaitAll()
        assertEquals(listOf(false, true), answers.map { it.accepted }.sorted())
        repository.selectPacks(setOf("everyday"))
        repository.setDailyLimit(1)
        database.close()
        reopen()

        val saved = repository.dashboard(today)
        assertEquals(listOf("everyday"), saved.selectedPackIds)
        assertEquals(1, saved.dailyLimit)
        assertEquals(listOf("foundations", "everyday"), saved.planPackIds)
        assertEquals(1, saved.newCompleted)
        assertEquals(3, saved.newTotal)
        assertEquals("route-noun", saved.nextNewWord?.id)
        assertEquals(listOf(1, 1, 0), saved.packs.map { it.learned })
        assertTrue(saved.nextDueWord == null)
        assertEquals(1, countEvents())

        val tomorrow = today.plusDays(1)
        assertEquals("notice-verb", repository.dashboard(tomorrow).nextDueWord?.id)
        val nextPlan = repository.ensurePlan(tomorrow)
        assertEquals(1, nextPlan.newTotal)
        assertEquals(listOf("everyday"), nextPlan.planPackIds)
        assertEquals("route-noun", nextPlan.nextNewWord?.id)
    }

    @Test
    fun smallGoalsRotateAcrossPlansAndKeepTheSameOrderOnReopen() = runBlocking {
        val books = listOf("foundations", "everyday", "campus-and-projects")
        repository.selectPacks(books.toSet())
        repository.setDailyLimit(1)
        val starts = mutableListOf<String>()
        for (offset in listOf(0L, 1L, 4L, 6L)) {
            val day = today.plusDays(offset)
            val plan = repository.ensurePlan(day)
            starts += plan.planPackIds.first()
            assertEquals(books.toSet(), plan.planPackIds.toSet())
            val word = plan.nextNewWord!!.id
            assertEquals(database.studyDao().unlearnedPackWords(plan.planPackIds.first(), 1).single(), word)
            database.close()
            reopen()
            assertEquals(plan, repository.ensurePlan(day))
            assertTrue(repository.rate(day, StudyMode.New, word, Rating.Remembered).accepted)
        }
        assertEquals(books + books.first(), starts)
        assertEquals(books, repository.ensurePlan(today).planPackIds)
        assertEquals(listOf("notice-verb"), planWords(today))
    }

    @Test
    fun bundledCampusWordsCanBeStudiedReopenedAndReviewedOffline() = runBlocking {
        val packId = "campus-and-projects"
        val library = LibraryRepository(database, context.assets)
        assertEquals(40, library.snapshot().words.size)
        assertEquals(PackProgress(packId, 0, 24), repository.dashboard(today).packs.single { it.id == packId })
        assertTrue(repository.dashboard(today).selectedPackIds.isEmpty())

        repository.selectPacks(setOf(packId))
        repository.setDailyLimit(2)
        val first = repository.ensurePlan(today).nextNewWord!!
        assertEquals("schedule-noun", first.id)
        assertEquals("日程表，时间安排", first.chineseDefinition)
        assertTrue(first.example.contains("schedule"))
        assertTrue(repository.rate(today, StudyMode.New, first.id, Rating.Forgot).accepted)

        database.close()
        reopen()
        val resumed = repository.ensurePlan(today)
        assertEquals(1, resumed.newCompleted)
        assertEquals("deadline-noun", resumed.nextNewWord?.id)
        assertEquals(PackProgress(packId, 1, 24), resumed.packs.single { it.id == packId })
        repository.selectPacks(emptySet())
        val tomorrow = today.plusDays(1)
        assertEquals(first, repository.dashboard(tomorrow).nextDueWord)
        assertTrue(repository.rate(tomorrow, StudyMode.Review, first.id, Rating.Remembered).accepted)
        assertTrue(repository.dashboard(tomorrow).nextDueWord == null)
        assertEquals(2, countEvents())
    }

    @Test
    fun reviewSurvivesClearingSelectionAndAdvancesOnlyOnce() = runBlocking {
        repository.selectPacks(setOf("foundations"))
        repository.setDailyLimit(1)
        val first = repository.ensurePlan(today).nextNewWord!!.id
        assertTrue(repository.rate(today, StudyMode.New, first, Rating.Forgot).accepted)
        repository.selectPacks(emptySet())
        val tomorrow = today.plusDays(1)
        val due = repository.ensurePlan(tomorrow)
        assertNull(due.plan)
        assertEquals(first, due.nextDueWord?.id)
        assertTrue(repository.rate(tomorrow, StudyMode.Review, first, Rating.Remembered).accepted)
        assertFalse(repository.rate(tomorrow, StudyMode.Review, first, Rating.Remembered).accepted)
        database.close()
        reopen()
        assertTrue(repository.dashboard(tomorrow).nextDueWord == null)
        assertEquals(first, repository.dashboard(tomorrow.plusDays(3)).nextDueWord?.id)
        assertEquals(2, countEvents())
    }

    @Test
    fun exhaustedBooksShowZeroAndNeverScheduleLearnedWordsAsNew() = runBlocking {
        repository.selectPacks(setOf("foundations"))
        repository.setDailyLimit(200)
        var snapshot = repository.ensurePlan(today)
        assertNotNull(snapshot.plan)
        assertEquals(snapshot.packs.first().total, snapshot.newTotal)
        repeat(snapshot.newTotal) {
            snapshot = repository.rate(today, StudyMode.New, snapshot.nextNewWord!!.id, Rating.Remembered).dashboard
        }
        assertEquals(snapshot.newTotal, snapshot.newCompleted)
        val next = repository.ensurePlan(today.plusDays(1))
        assertNull(next.plan)
        assertEquals(0, next.newTotal)
        assertEquals(snapshot.newTotal, next.packs.first().learned)
    }

    private fun reopen() {
        database = StudyDatabase.open(context, databaseName)
        repository = StudyRepository(database, context.assets)
    }

    private fun planWords(day: LocalDate): List<String> =
        database.openHelper.readableDatabase.query(
            "SELECT wordId FROM daily_plan_words WHERE day = ? ORDER BY position",
            arrayOf(day.toEpochDay()),
        ).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    private fun countEvents(): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM learning_events").use { cursor ->
            check(cursor.moveToFirst())
            cursor.getInt(0)
        }
}
