package io.github.oungy.wordnest.data.local.study

import android.content.res.AssetManager
import androidx.room.withTransaction
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.ReviewRuleVersion
import io.github.oungy.wordnest.domain.afterBook
import io.github.oungy.wordnest.domain.reviewInterval
import io.github.oungy.wordnest.domain.selectNewWords
import io.github.oungy.wordnest.domain.planBookOrder
import java.time.Instant
import java.time.LocalDate

internal const val DefaultDailyLimit = 5
internal val DailyLimits = 1..200

internal enum class StudyMode { New, Review }

internal data class StudyDashboard(
    val day: LocalDate,
    val packs: List<PackProgress>,
    val selectedPackIds: List<String>,
    val dailyLimit: Int,
    val plan: DailyPlan?,
    val planPackIds: List<String>,
    val pendingPackIds: List<String>,
    val waitingForBookChange: Boolean,
    val followingPackIds: List<String>,
    val pendingCount: Int,
    val newCompleted: Int,
    val nextNewWord: StudyWord?,
    val nextDueCard: DueCard?,
    val dueCount: Int,
    val activity: List<ActivityDay>,
    val todayIds: Set<String>,
) {
    val todayActivity: ActivityDay? get() = activity.firstOrNull { it.day == day.toEpochDay() }
    val reviewedToday: Int get() = todayActivity?.reviews ?: 0
    val nextDueWord: StudyWord? get() = nextDueCard?.word
    val canLearn: Boolean get() = nextNewWord != null ||
        packs.any { it.id in selectedPackIds && it.learned < it.total }
}

internal data class StudyAnswer(
    val accepted: Boolean,
    val dashboard: StudyDashboard,
    val offerBreak: Boolean = false,
)

internal class StudyRepository(
    private val database: StudyDatabase,
    private val assets: AssetManager,
    private val currentDay: () -> LocalDate = LocalDate::now,
) {
    private val dao = database.studyDao()

    suspend fun dashboard(day: LocalDate): StudyDashboard = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        readDashboard(day)
    }

    suspend fun selectPacks(packIds: Set<String>) = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        for (id in packIds) dao.installLevel(assets, id)
        require(packIds.all { dao.hasPack(it) })
        if (dao.selectedPackIds().toSet() == packIds) return@withTransaction
        // A 1.0.0 plan has no sources. Preserve its original attribution before resetting
        // rotation, so reselecting the same books cannot revive the discarded turn.
        val date = currentDay().toEpochDay()
        if (!dao.hasSources(date)) {
            val original = dao.planPackIds(date)
            if (original.isNotEmpty()) dao.insertSources(legacySources(date, original))
        }
        dao.clearPackSelection()
        dao.insertSelection(packIds.map(::SelectedStudyPack))
    }

    suspend fun addToDictionary(id: String) = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        dao.installLevel(assets, id)
        require(dao.hasPack(id))
    }

    suspend fun setDailyLimit(limit: Int) = database.withTransaction {
        require(limit in DailyLimits)
        val date = currentDay().toEpochDay()
        val previous = goal()
        dao.savePreferences(StudyPreferences(dailyLimit = limit))
        dao.updateGoal(date, limit)
        // Editing the goal is not an answer. Neither a lower goal nor a previously
        // completed day restored on this device should cause a later repeat prompt.
        if (dao.newCount(date) >= minOf(previous, limit)) dao.markGoalReached(DailyGoalNotice(date))
    }

    suspend fun ensurePlan(day: LocalDate): StudyDashboard = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        val actual = currentDay()
        if (day != actual) return@withTransaction readDashboard(actual)
        val date = day.toEpochDay()
        if (dao.plan(date) == null) createPlan(date) else continueIfEmpty(date)
        readDashboard(day)
    }

    private suspend fun createPlan(date: Long) {
        val selected = dao.selectedPackIds()
        val goal = goal()
        val candidates = selected.associateWith { dao.unlearnedPackWords(it, goal, date) }
        val previous = if (selected.size > 1) dao.previousPlanPackIds(date) else emptyList()
        val order = planBookOrder(selected, previous, candidates.filterValues { it.isNotEmpty() }.keys)
        val words = selectNewWords(order.map { candidates.getValue(it) }, goal)
        if (words.isEmpty()) return
        dao.insertPlan(DailyPlan(date, goal))
        dao.insertPlanPacks(order.mapIndexed { position, id -> DailyPlanPack(date, id, position) })
        dao.insertPlanWords(words.mapIndexed { position, word -> DailyPlanWord(date, word.wordId, position) })
        dao.insertSources(words.map { DailyPlanSource(date, it.wordId, order[it.bookIndex], extra = false) })
        dao.saveTurn(DailyPlanTurn(date, order[words.last().bookIndex]))
    }

    private suspend fun continueIfEmpty(date: Long) {
        if (dao.nextNewWord(date) != null) return
        val selected = dao.selectedPackIds()
        if (selected.isEmpty()) return
        val last = dao.lastBook(date) ?: legacyLastBook(date, selected)
        for (packId in afterBook(selected, last)) {
            val id = dao.unlearnedPackWords(packId, 1, date).firstOrNull() ?: continue
            dao.insertPlanWords(listOf(DailyPlanWord(date, id, dao.nextPlanPosition(date))))
            dao.insertSources(listOf(DailyPlanSource(date, id, packId, extra = true)))
            dao.saveTurn(DailyPlanTurn(date, packId))
            return
        }
    }

    private suspend fun legacyLastBook(date: Long, selected: List<String>): String? {
        if (selected.size == 1 || dao.hasSources(date)) return null
        val order = dao.planPackIds(date)
        if (order.toSet() != selected.toSet()) return null
        return legacySources(date, order).lastOrNull()?.packId
    }

    private suspend fun legacySources(date: Long, order: List<String>): List<DailyPlanSource> {
        val books = order.map { dao.legacyCandidates(date, it) }
        return selectNewWords(books, DailyLimits.last).map {
            DailyPlanSource(date, it.wordId, order[it.bookIndex], extra = false)
        }
    }

    suspend fun rate(day: LocalDate, mode: StudyMode, wordId: String, rating: Rating): StudyAnswer =
        database.withTransaction {
            val actual = currentDay()
            if (day != actual) return@withTransaction StudyAnswer(false, readDashboard(actual))
            val date = day.toEpochDay()
            val due = if (mode == StudyMode.Review) dao.nextDueCard(date) else null
            val expectedWord = if (mode == StudyMode.New) dao.nextNewWord(date) else due?.word
            if (expectedWord?.id != wordId) return@withTransaction StudyAnswer(false, readDashboard(day))

            val interval = reviewInterval(rating, due?.intervalDays)
            dao.insertEvent(LearningEvent(date, mode.name, wordId, rating.name, Instant.now().toEpochMilli()))
            dao.saveReviewState(ReviewState(wordId, date + interval, interval, ReviewRuleVersion))

            val reached = mode == StudyMode.New && dao.newCount(date) == goal() &&
                dao.markGoalReached(DailyGoalNotice(date)) != -1L
            if (mode == StudyMode.New && !reached) continueIfEmpty(date)
            val dashboard = readDashboard(day)
            StudyAnswer(true, dashboard, offerBreak = reached && dashboard.canLearn)
        }

    private suspend fun goal(): Int = dao.dailyLimit() ?: DefaultDailyLimit

    private suspend fun readDashboard(day: LocalDate): StudyDashboard {
        val date = day.toEpochDay()
        val selected = dao.selectedPackIds()
        val goal = goal()
        val stored = dao.plan(date)
        val progress = if (stored != null) dao.planProgress(date) else PlanProgress(0, 0)
        // 1.0.0 could save a new preference while today's plan kept its old goal.
        val plan = if (stored != null && stored.goal != goal && day == currentDay()) {
            dao.updateGoal(date, goal)
            stored.copy(goal = goal)
        } else stored
        val original = if (plan == null) emptyList() else dao.planPackIds(date)
        val next = if (progress.pending > 0) dao.nextNewWord(date) else null
        val sources = if (next == null) emptyList() else dao.pendingSources(date)
        val extra = sources.firstOrNull()?.takeIf { it.extra }
        val changed = when {
            next == null -> false
            extra != null -> dao.lastBook(date) == null && selected.singleOrNull() != extra.packId
            else -> original.toSet() != selected.toSet()
        }
        return StudyDashboard(
            day = day,
            packs = dao.packProgress(),
            selectedPackIds = selected,
            dailyLimit = goal,
            plan = plan,
            planPackIds = original,
            pendingPackIds = when {
                next == null -> emptyList()
                sources.isEmpty() -> original // Legacy plans may lack per-card attribution.
                else -> sources.map { it.packId }
            },
            waitingForBookChange = changed,
            followingPackIds = if (changed) selected.filter {
                dao.unlearnedPackWords(it, 1, date).isNotEmpty()
            } else emptyList(),
            pendingCount = progress.pending,
            newCompleted = progress.completed,
            nextNewWord = next,
            nextDueCard = dao.nextDueCard(date),
            dueCount = dao.dueCount(date),
            activity = dao.activity(date - 6, date),
            todayIds = dao.todayIds(date).toSet(),
        )
    }
}
