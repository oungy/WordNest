package io.github.oungy.wordnest.data.local.study

import android.content.res.AssetManager
import androidx.room.withTransaction
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.ReviewRuleVersion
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
    val newTotal: Int,
    val newCompleted: Int,
    val nextNewWord: StudyWord?,
    val nextDueCard: DueCard?,
    val dueCount: Int,
    val activity: List<ActivityDay>,
    val todayIds: Set<String>,
) {
    val nextDueWord: StudyWord? get() = nextDueCard?.word
}

internal data class StudyAnswer(val accepted: Boolean, val dashboard: StudyDashboard)

internal class StudyRepository(private val database: StudyDatabase, private val assets: AssetManager) {
    private val dao = database.studyDao()

    suspend fun dashboard(day: LocalDate): StudyDashboard = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        readDashboard(day)
    }

    suspend fun selectPacks(packIds: Set<String>) = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        for (id in packIds) dao.installLevel(assets, id)
        require(packIds.all { dao.hasPack(it) })
        dao.clearPackSelection()
        dao.insertSelection(packIds.map(::SelectedStudyPack))
    }

    suspend fun addToDictionary(id: String) = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        dao.installLevel(assets, id)
        require(dao.hasPack(id))
    }

    suspend fun setDailyLimit(limit: Int, day: LocalDate = LocalDate.now()) = database.withTransaction {
        require(limit in DailyLimits)
        dao.savePreferences(StudyPreferences(dailyLimit = limit))
        dao.updateGoal(day.toEpochDay(), limit)
    }

    suspend fun ensurePlan(day: LocalDate): StudyDashboard = database.withTransaction {
        dao.ensureBundledCatalog(assets)
        val date = day.toEpochDay()
        if (dao.plan(date) == null) {
            val selected = dao.selectedPackIds()
            val goal = dao.dailyLimit() ?: DefaultDailyLimit
            val candidates = selected.associateWith { dao.unlearnedPackWords(it, goal) }
            val previous = if (selected.size > 1) dao.previousPlanPackIds(date) else emptyList()
            val order = planBookOrder(selected, previous, candidates.filterValues { it.isNotEmpty() }.keys)
            val words = selectNewWords(order.map { candidates.getValue(it) }, goal)
            if (words.isNotEmpty()) {
                dao.insertPlan(DailyPlan(date, goal))
                dao.insertPlanPacks(order.mapIndexed { position, id -> DailyPlanPack(date, id, position) })
                dao.insertPlanWords(words.mapIndexed { position, id -> DailyPlanWord(date, id, position) })
            }
        }
        readDashboard(day)
    }

    suspend fun rate(day: LocalDate, mode: StudyMode, wordId: String, rating: Rating): StudyAnswer =
        database.withTransaction {
            val date = day.toEpochDay()
            val due = if (mode == StudyMode.Review) dao.nextDueCard(date) else null
            val expectedWord = if (mode == StudyMode.New) dao.nextNewWord(date) else due?.word
            val accepted = expectedWord?.id == wordId
            if (accepted) {
                val interval = reviewInterval(rating, due?.intervalDays)
                dao.insertEvent(LearningEvent(date, mode.name, wordId, rating.name, Instant.now().toEpochMilli()))
                dao.saveReviewState(ReviewState(wordId, date + interval, interval, ReviewRuleVersion))
            }
            StudyAnswer(accepted, readDashboard(day))
        }

    private suspend fun availableWords(selected: List<String>, limit: Int): List<String> =
        selectNewWords(selected.map { dao.unlearnedPackWords(it, limit) }, limit)

    private suspend fun readDashboard(day: LocalDate): StudyDashboard {
        val date = day.toEpochDay()
        val selected = dao.selectedPackIds()
        val goal = dao.dailyLimit() ?: DefaultDailyLimit
        val plan = dao.plan(date)
        val progress = if (plan != null) dao.planProgress(date) else PlanProgress(availableWords(selected, goal).size, 0)
        return StudyDashboard(
            day = day,
            packs = dao.packProgress(),
            selectedPackIds = selected,
            dailyLimit = goal,
            plan = plan,
            planPackIds = if (plan == null) emptyList() else dao.planPackIds(date),
            newTotal = progress.completed + progress.pending,
            newCompleted = progress.completed,
            nextNewWord = if (plan != null && progress.pending > 0) dao.nextNewWord(date) else null,
            nextDueCard = dao.nextDueCard(date),
            dueCount = dao.dueCount(date),
            activity = dao.activity(date - 6, date),
            todayIds = dao.todayIds(date).toSet(),
        )
    }
}
