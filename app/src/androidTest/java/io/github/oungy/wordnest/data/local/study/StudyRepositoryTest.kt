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
    private var clockDay = today
    private lateinit var database: StudyDatabase
    private lateinit var repository: StudyRepository

    @Before
    fun openDatabase() {
        context.deleteDatabase(databaseName)
        reopen()
        runBlocking { database.seedFixtures() }
    }

    @After
    fun closeDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun changingTheGoalAndBooksPreservesTheSavedQueueOnReopen() = runBlocking {
        assertTrue(repository.dashboard(today).selectedPackIds.isEmpty())
        assertNull(repository.ensurePlan(today).plan)
        repository.selectPacks(setOf("fixture-everyday", "fixture-foundations"))
        repository.setDailyLimit(3)
        val plans = List(2) { async { repository.ensurePlan(today) } }.awaitAll()
        assertEquals(plans[0], plans[1])
        assertEquals(listOf("notice-verb", "route-noun", "steady-adjective"), planWords(today))
        assertEquals(3, plans.first().plan?.goal)

        val answers = List(2) {
            async { repository.rate(today, StudyMode.New, "notice-verb", Rating.Forgot) }
        }.awaitAll()
        assertEquals(listOf(false, true), answers.map { it.accepted }.sorted())
        repository.selectPacks(setOf("fixture-everyday"))
        repository.setDailyLimit(1)
        database.close()
        reopen()

        val saved = repository.dashboard(today)
        assertEquals(listOf("fixture-everyday"), saved.selectedPackIds)
        assertEquals(1, saved.dailyLimit)
        assertEquals(1, saved.plan?.goal)
        assertEquals(listOf("fixture-foundations", "fixture-everyday"), saved.planPackIds)
        assertEquals(1, saved.newCompleted)
        assertEquals(2, saved.pendingCount)
        assertEquals("route-noun", saved.nextNewWord?.id)
        assertEquals(listOf(1, 1, 0), saved.packs.map { it.learned })
        assertTrue(saved.nextDueWord == null)
        assertEquals(1, countEvents())

        val tomorrow = today.plusDays(1)
        clockDay = tomorrow
        assertEquals("notice-verb", repository.dashboard(tomorrow).nextDueWord?.id)
        val nextPlan = repository.ensurePlan(tomorrow)
        assertEquals(1, nextPlan.pendingCount)
        assertEquals(listOf("fixture-everyday"), nextPlan.planPackIds)
        assertEquals("route-noun", nextPlan.nextNewWord?.id)
    }

    @Test
    fun smallGoalsRotateAcrossPlansAndKeepTheSameOrderOnReopen() = runBlocking {
        val books = listOf("fixture-foundations", "fixture-everyday", CampusPackId)
        repository.selectPacks(books.toSet())
        repository.setDailyLimit(1)
        val starts = mutableListOf<String>()
        val learned = mutableSetOf<String>()
        for (offset in listOf(0L, 1L, 4L, 6L)) {
            val day = today.plusDays(offset)
            clockDay = day
            val plan = repository.ensurePlan(day)
            starts += plan.planPackIds.first()
            assertEquals(books.toSet(), plan.planPackIds.toSet())
            val word = plan.nextNewWord!!.id
            assertEquals(database.studyDao().packWordIds(plan.planPackIds.first()).first { it !in learned }, word)
            database.close()
            reopen()
            assertEquals(plan, repository.ensurePlan(day))
            assertTrue(repository.rate(day, StudyMode.New, word, Rating.Remembered).accepted)
            learned.add(word)
        }
        assertEquals(books + books.first(), starts)
        clockDay = today
        assertEquals(books, repository.dashboard(today).planPackIds)
        assertEquals(listOf("notice-verb"), planWords(today))
    }

    @Test
    fun fixtureCampusWordsCanBeStudiedReopenedAndReviewedOffline() = runBlocking {
        val packId = CampusPackId
        val library = LibraryRepository(database)
        assertEquals(40, library.snapshot().words.size)
        assertEquals(PackProgress(packId, 0, 24, "校园与项目协作"), repository.dashboard(today).packs.single { it.id == packId })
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
        assertEquals(PackProgress(packId, 1, 24, "校园与项目协作"), resumed.packs.single { it.id == packId })
        repository.selectPacks(emptySet())
        val tomorrow = today.plusDays(1)
        clockDay = tomorrow
        assertEquals(first, repository.dashboard(tomorrow).nextDueWord)
        assertTrue(repository.rate(tomorrow, StudyMode.Review, first.id, Rating.Remembered).accepted)
        assertTrue(repository.dashboard(tomorrow).nextDueWord == null)
        assertEquals(2, countEvents())
    }

    @Test
    fun reviewSurvivesClearingSelectionAndAdvancesOnlyOnce() = runBlocking {
        repository.selectPacks(setOf("fixture-foundations"))
        repository.setDailyLimit(1)
        val first = repository.ensurePlan(today).nextNewWord!!.id
        assertTrue(repository.rate(today, StudyMode.New, first, Rating.Forgot).accepted)
        repository.selectPacks(emptySet())
        val tomorrow = today.plusDays(1)
        clockDay = tomorrow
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
        repository.selectPacks(setOf("fixture-foundations"))
        repository.setDailyLimit(200)
        var snapshot = repository.ensurePlan(today)
        assertNotNull(snapshot.plan)
        val available = snapshot.packs.first().total
        assertEquals(available, snapshot.pendingCount)
        repeat(available) {
            snapshot = repository.rate(today, StudyMode.New, snapshot.nextNewWord!!.id, Rating.Remembered).dashboard
        }
        assertEquals(0, snapshot.pendingCount)
        assertEquals(available, snapshot.newCompleted)
        assertFalse(snapshot.canLearn)
        clockDay = today.plusDays(1)
        val next = repository.ensurePlan(clockDay)
        assertNull(next.plan)
        assertEquals(0, next.pendingCount)
        assertEquals(available, next.packs.first().learned)
    }

    @Test
    fun goalEditsChangeOnlyTheGoalAndPreserveTheNineteenthAnswerAndNextCard() = runBlocking {
        val day = today
        repository.selectPacks(setOf(CampusPackId))
        repository.setDailyLimit(20)
        var current = repository.ensurePlan(day)
        val original = planWords(day)
        repeat(19) {
            current = repository.rate(day, StudyMode.New, current.nextNewWord!!.id, Rating.Unsure).dashboard
        }
        repository.setDailyLimit(25)
        assertEquals(25, repository.dashboard(day).plan?.goal)
        repository.setDailyLimit(20)
        database.close()
        reopen()
        val restored = repository.dashboard(day)
        assertEquals(20, restored.plan?.goal)
        assertEquals(19, restored.newCompleted)
        assertEquals(original.last(), restored.nextNewWord?.id)
        assertEquals(original, planWords(day))
    }

    @Test
    fun failedPlanUpdateRollsBackTheDefaultToo() = runBlocking {
        val day = today
        repository.selectPacks(setOf(CampusPackId))
        repository.setDailyLimit(4)
        val plan = repository.ensurePlan(day)
        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_update BEFORE UPDATE ON daily_plans BEGIN SELECT RAISE(ABORT, 'no space'); END",
        )
        assertTrue(runCatching { repository.setDailyLimit(9) }.isFailure)
        assertEquals(plan, repository.dashboard(day))
    }

    @Test
    fun todayContainsOnlyAnsweredWordsAndReviewDoesNotCountAsNew() = runBlocking {
        repository.selectPacks(setOf(CampusPackId))
        val new = repository.ensurePlan(today)
        val id = new.nextNewWord!!.id
        suspend fun picked(day: LocalDate) =
            database.libraryDao().pick("today", "", day.toEpochDay(), 12).map { it.id }
        assertTrue(picked(today).isEmpty())
        assertTrue(new.todayIds.isEmpty())
        val result = repository.rate(today, StudyMode.New, id, Rating.Forgot)
        assertEquals(setOf(id), result.dashboard.todayIds)
        assertEquals(listOf(id), picked(today))
        val tomorrow = today.plusDays(1)
        clockDay = tomorrow
        repository.ensurePlan(tomorrow)
        val review = repository.rate(tomorrow, StudyMode.Review, id, Rating.Remembered)
        assertTrue(review.accepted)
        assertEquals(setOf(id), review.dashboard.todayIds)
        assertEquals(listOf(id), picked(tomorrow))
        assertEquals(0, review.dashboard.newCompleted)
    }

    @Test
    fun movingBackOneDateSkipsWordsLearnedElsewhereWithoutCreditingAnotherAnswer() = runBlocking {
        repository.selectPacks(setOf(CampusPackId))
        val first = repository.ensurePlan(today).nextNewWord!!
        val tomorrow = today.plusDays(1)
        clockDay = tomorrow
        repository.ensurePlan(tomorrow)
        assertTrue(repository.rate(tomorrow, StudyMode.New, first.id, Rating.Forgot).accepted)
        clockDay = today
        val earlier = repository.dashboard(today)
        assertEquals(0, earlier.newCompleted)
        assertEquals("deadline-noun", earlier.nextNewWord?.id)
        assertTrue(earlier.todayIds.isEmpty())
    }

    @Test
    fun continueTwiceSchedulesOneWordThenAdvancesWithoutAnotherPause() = runBlocking {
        repository.selectPacks(setOf(CampusPackId))
        repository.setDailyLimit(1)
        val first = repository.ensurePlan(today).nextNewWord!!
        val answered = repository.rate(today, StudyMode.New, first.id, Rating.Remembered)
        assertNull(answered.dashboard.nextNewWord)
        assertEquals(listOf(first.id), planWords(today))
        val continued = List(2) { async { repository.ensurePlan(today) } }.awaitAll()
        assertNotNull(continued.first().nextNewWord)
        assertEquals(continued.first(), continued.last())
        assertEquals(2, planWords(today).size)
        var card = continued.first().nextNewWord!!
        for (n in 2..7) {
            val result = repository.rate(today, StudyMode.New, card.id, Rating.Forgot)
            assertTrue(result.accepted)
            assertEquals(n, result.dashboard.newCompleted)
            assertFalse(repository.rate(today, StudyMode.New, card.id, Rating.Unsure).accepted)
            card = result.dashboard.nextNewWord!!
            assertEquals(n + 1, planWords(today).size)
        }
        database.close()
        reopen()
        assertEquals(card, repository.ensurePlan(today).nextNewWord)
        assertEquals(7, countEvents())
    }

    @Test
    fun extraWordsRotatePastTheLastContributingBookEvenAfterReopeningAndSharedEntries() = runBlocking {
        val selection = setOf("fixture-foundations", "fixture-everyday", CampusPackId)
        repository.selectPacks(selection)
        repository.setDailyLimit(1)
        val expected = listOf("notice-verb", "route-noun", "schedule-noun", "steady-adjective")
        for (id in expected) {
            val offered = repository.ensurePlan(today)
            assertFalse(offered.waitingForBookChange)
            assertEquals(id, offered.nextNewWord?.id)
            assertTrue(repository.rate(today, StudyMode.New, id, Rating.Remembered).accepted)
            database.close()
            reopen()
            repository.selectPacks(selection)
        }
        assertEquals(4, countEvents())
        assertEquals(5, planWords(today).distinct().size)
    }

    @Test
    fun switchAtEightPreservesAllTwentyIncludingWhenTheGoalChanges() = runBlocking {
        repository.selectPacks(setOf("atlas-B1"))
        repository.setDailyLimit(20)
        var card = repository.ensurePlan(today)
        val ordered = planWords(today)
        assertEquals(20, ordered.size)
        repeat(8) { card = repository.rate(today, StudyMode.New, ordered[it], Rating.Unsure).dashboard }
        repository.selectPacks(setOf("atlas-A1"))
        repository.selectPacks(setOf("atlas-B2"))
        repository.setDailyLimit(10)
        val nextBook = database.studyDao().packWordIds("atlas-B2").filterNot { it in ordered }
        for (index in 8..19) {
            assertEquals(ordered[index], card.nextNewWord?.id)
            card = repository.rate(today, StudyMode.New, ordered[index], Rating.Forgot).dashboard
            if (index == 9) {
                assertTrue(card.waitingForBookChange)
                assertEquals(10, card.pendingCount)
                assertEquals(listOf("atlas-B1"), card.pendingPackIds)
                assertEquals(ordered, planWords(today))
                repository.setDailyLimit(25)
                database.close()
                reopen()
                card = repository.ensurePlan(today)
            }
        }
        repeat(5) { i ->
            assertEquals(nextBook[i], card.nextNewWord?.id)
            card = repository.rate(today, StudyMode.New, nextBook[i], Rating.Remembered).dashboard
        }
        assertEquals(25, card.newCompleted)
        assertEquals(listOf("atlas-B2"), card.pendingPackIds)
        assertFalse(card.waitingForBookChange)
        assertEquals(listOf("atlas-B1"), card.planPackIds)
        assertEquals(ordered + nextBook.take(5), planWords(today).take(25))
    }

    @Test
    fun clearingSelectionKeepsTheCurrentQueueAndAReplacementCanStartBeforeGoal() = runBlocking {
        repository.selectPacks(setOf("fixture-foundations", "fixture-everyday"))
        repository.setDailyLimit(50)
        var snapshot = repository.ensurePlan(today)
        val original = planWords(today)
        repository.selectPacks(emptySet())
        for (id in original) {
            assertEquals(id, snapshot.nextNewWord?.id)
            snapshot = repository.rate(today, StudyMode.New, id, Rating.Remembered).dashboard
        }
        assertNull(repository.ensurePlan(today).nextNewWord)
        assertEquals(50, snapshot.dailyLimit)
        assertTrue(original.containsAll(listOf("book-noun", "book-verb")))
        repository.selectPacks(setOf(CampusPackId))
        assertEquals("schedule-noun", repository.ensurePlan(today).nextNewWord?.id)
        assertEquals(original.size, countEvents())
    }

    @Test
    fun noTwoHundredWordCeilingAndSpellingPracticeStaysShort() = runBlocking {
        repository.selectPacks(setOf("atlas-A1"))
        repository.setDailyLimit(200)
        var snapshot = repository.ensurePlan(today)
        repeat(201) { i ->
            if (i == 200) snapshot = repository.ensurePlan(today)
            val id = requireNotNull(snapshot.nextNewWord) { "No new card at ${i + 1}" }.id
            snapshot = repository.rate(today, StudyMode.New, id, Rating.Remembered).dashboard
        }
        assertEquals(201, snapshot.newCompleted)
        assertEquals(201, snapshot.todayIds.size)
        assertEquals(20, database.studyDao().practiceWords(today.toEpochDay()).size)
        assertEquals(201, countEvents())
    }

    @Test
    fun reachingOnlyByAnswerOffersOneBreakPerDateEvenIfTheGoalChanges() = runBlocking {
        repository.setDailyLimit(1)
        repository.selectPacks(setOf(CampusPackId))
        val first = repository.ensurePlan(today).nextNewWord!!
        assertTrue(repository.rate(today, StudyMode.New, first.id, Rating.Unsure).offerBreak)
        database.close()
        reopen()
        repository.setDailyLimit(2)
        val second = repository.ensurePlan(today).nextNewWord!!
        val again = repository.rate(today, StudyMode.New, second.id, Rating.Forgot)
        assertFalse(again.offerBreak)
        assertNotNull(again.dashboard.nextNewWord)
        repository.setDailyLimit(1)
        assertEquals(2, repository.dashboard(today).newCompleted)
        clockDay = today.plusDays(1)
        val third = repository.ensurePlan(clockDay).nextNewWord!!
        assertTrue(repository.rate(clockDay, StudyMode.New, third.id, Rating.Unsure).offerBreak)
    }

    @Test
    fun lateStartAndSubmissionReturnTodaysDashboardWithoutWritingToEitherDate() = runBlocking {
        repository.selectPacks(setOf(CampusPackId))
        val id = repository.ensurePlan(today).nextNewWord!!.id
        clockDay = today.plusDays(1)
        val late = repository.rate(today, StudyMode.New, id, Rating.Remembered)
        assertFalse(late.accepted)
        assertEquals(clockDay, late.dashboard.day)
        assertNull(repository.ensurePlan(today).plan)
        assertEquals(0, countEvents())
        assertEquals(id, repository.ensurePlan(clockDay).nextNewWord?.id)
    }

    @Test
    fun shortageAndRemovalOfAllBooksDoNotOfferADeadEndContinueButton() = runBlocking {
        repository.setDailyLimit(1)
        repository.selectPacks(setOf("fixture-foundations"))
        val next = repository.ensurePlan(today).nextNewWord!!
        repository.selectPacks(emptySet())
        val pending = repository.dashboard(today)
        assertEquals(listOf("fixture-foundations"), pending.pendingPackIds)
        assertTrue(pending.canLearn)
        val result = repository.rate(today, StudyMode.New, next.id, Rating.Remembered)
        assertFalse(result.offerBreak)
        assertFalse(result.dashboard.canLearn)
    }

    @Test
    fun failedAppendRollsBackTheAnswerAndTurnSoTheSameCardCanBeRetried() = runBlocking {
        repository.selectPacks(setOf("fixture-foundations", "fixture-everyday"))
        repository.setDailyLimit(1)
        val first = repository.ensurePlan(today).nextNewWord!!
        assertTrue(repository.rate(today, StudyMode.New, first.id, Rating.Forgot).offerBreak)
        val next = repository.ensurePlan(today)
        assertEquals("route-noun", next.nextNewWord?.id)
        val sql = database.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER fail_append BEFORE INSERT ON daily_plan_sources BEGIN SELECT RAISE(ABORT, 'full'); END")
        assertTrue(runCatching { repository.rate(today, StudyMode.New, "route-noun", Rating.Forgot) }.isFailure)
        assertEquals(next, repository.dashboard(today))
        assertEquals(1, countEvents())
        sql.execSQL("DROP TRIGGER fail_append")
        val retried = repository.rate(today, StudyMode.New, "route-noun", Rating.Forgot)
        assertEquals("steady-adjective", retried.dashboard.nextNewWord?.id)
        assertEquals(2, countEvents())
    }

    private fun reopen() {
        database = StudyDatabase.open(context, databaseName)
        repository = StudyRepository(database, context.assets) { clockDay }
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
