package io.github.oungy.wordnest.data.local.study

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [
        StudyWord::class,
        StudyPack::class,
        StudyPackWord::class,
        SelectedStudyPack::class,
        StudyPreferences::class,
        DailyPlan::class,
        DailyPlanPack::class,
        DailyPlanWord::class,
        DailyPlanSource::class,
        DailyPlanTurn::class,
        DailyGoalNotice::class,
        LearningEvent::class,
        ReviewState::class,
        Notebook::class,
        NotebookWord::class,
        SavedWord::class,
        WordNote::class,
        Conversation::class,
        Exchange::class,
        Article::class,
        ArticleWord::class,
    ],
    version = 5,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
    ],
)
internal abstract class StudyDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao
    abstract fun libraryDao(): LibraryDao
    abstract fun journal(): JournalDao

    companion object {
        fun open(context: Context, name: String = "wordnest-study.db"): StudyDatabase =
            Room.databaseBuilder(context.applicationContext, StudyDatabase::class.java, name)
                .addMigrations(retireSampleBooks)
                .build()
    }
}

internal data class PackProgress(
    val id: String, val learned: Int, val total: Int, val title: String = "", val contentVersion: Int = 1,
)

internal data class DueCard(@Embedded val word: StudyWord, val intervalDays: Int)

internal data class PlanProgress(val pending: Int, val completed: Int)

internal data class PendingBook(val packId: String, val extra: Boolean)

internal data class ActivityDay(val day: Long, val total: Int, val reviews: Int)

@Dao
internal interface StudyDao {
    @Insert
    suspend fun insertWords(words: List<StudyWord>)

    @Insert
    suspend fun insertPacks(packs: List<StudyPack>)

    @Insert
    suspend fun insertPackWords(entries: List<StudyPackWord>)

    @Query("""
        SELECT EXISTS(SELECT 1 FROM study_packs WHERE id NOT IN $RetiredIds)
            OR EXISTS(SELECT 1 FROM review_states) OR EXISTS(SELECT 1 FROM saved_words)
            OR EXISTS(SELECT 1 FROM notebooks) OR EXISTS(SELECT 1 FROM word_notes)
            OR EXISTS(SELECT 1 FROM articles)
    """)
    fun hasBackupContent(): Flow<Boolean>

    @Query("SELECT EXISTS(SELECT 1 FROM study_packs WHERE id = :id AND id NOT IN $RetiredIds)")
    suspend fun hasPack(id: String): Boolean

    @Query("SELECT * FROM study_packs WHERE id = :id AND id NOT IN $RetiredIds")
    suspend fun pack(id: String): StudyPack?

    @Query("SELECT COALESCE(MAX(position), 0) + 1 FROM study_packs")
    suspend fun nextPosition(): Int

    @Upsert
    suspend fun putPack(pack: StudyPack)

    @Upsert
    suspend fun putWords(words: List<StudyWord>)

    @Query("DELETE FROM study_pack_words WHERE packId = :id")
    suspend fun removeEntries(id: String)

    @Query("SELECT * FROM study_words WHERE id = :id")
    suspend fun word(id: String): StudyWord?

    @Query("SELECT w.* FROM study_pack_words p JOIN study_words w ON p.wordId = w.id WHERE p.packId = :id AND p.packId NOT IN $RetiredIds ORDER BY p.position")
    suspend fun packWords(id: String): List<StudyWord>

    @Query("SELECT wordId FROM study_pack_words WHERE packId=:id AND packId NOT IN $RetiredIds ORDER BY position")
    suspend fun packWordIds(id: String): List<String>

    @Query("SELECT * FROM study_words WHERE id IN (:ids)")
    suspend fun wordsById(ids: List<String>): List<StudyWord>

    @Query("SELECT day, COUNT(*) AS total, SUM(mode = 'Review') AS reviews FROM learning_events WHERE day BETWEEN :start AND :end GROUP BY day ORDER BY day")
    suspend fun activity(start: Long, end: Long): List<ActivityDay>

    @Query("SELECT w.* FROM learning_events e JOIN study_words w ON w.id=e.wordId WHERE e.day=:day ORDER BY e.rating='Forgot' DESC, e.rating='Unsure' DESC, e.rowid DESC LIMIT 20")
    suspend fun practiceWords(day: Long): List<StudyWord>

    @Query("SELECT DISTINCT wordId FROM learning_events WHERE day=:day")
    suspend fun todayIds(day: Long): List<String>

    @Query(
        """
        SELECT pack.id, COUNT(review.wordId) AS learned, COUNT(entry.wordId) AS total, pack.title, pack.contentVersion
        FROM study_packs AS pack
        LEFT JOIN study_pack_words AS entry ON entry.packId = pack.id
        LEFT JOIN review_states AS review ON review.wordId = entry.wordId
        WHERE pack.id NOT IN $RetiredIds
        GROUP BY pack.id
        ORDER BY pack.position
        """,
    )
    suspend fun packProgress(): List<PackProgress>

    @Query(
        """
        SELECT pack.id FROM study_packs AS pack
        INNER JOIN selected_study_packs AS selected ON pack.id = selected.packId
        WHERE pack.id NOT IN $RetiredIds
        ORDER BY pack.position
        """,
    )
    suspend fun selectedPackIds(): List<String>

    @Query("DELETE FROM selected_study_packs")
    suspend fun clearPackSelection()

    @Insert
    suspend fun insertSelection(packs: List<SelectedStudyPack>)

    @Query("SELECT dailyLimit FROM study_preferences WHERE id = 0")
    suspend fun dailyLimit(): Int?

    @Upsert
    suspend fun savePreferences(preferences: StudyPreferences)

    @Query(
        """
        SELECT entry.wordId FROM study_pack_words AS entry
        WHERE entry.packId = :packId AND entry.packId NOT IN $RetiredIds
          AND NOT EXISTS (SELECT 1 FROM review_states AS review WHERE review.wordId = entry.wordId)
          AND NOT EXISTS (SELECT 1 FROM daily_plan_words AS queued
                          WHERE queued.day = :day AND queued.wordId = entry.wordId)
        ORDER BY entry.position
        LIMIT :limit
        """,
    )
    suspend fun unlearnedPackWords(packId: String, limit: Int, day: Long): List<String>

    @Query("SELECT * FROM daily_plans WHERE day = :day")
    suspend fun plan(day: Long): DailyPlan?

    @Query("UPDATE daily_plans SET goal = :goal WHERE day = :day AND goal != :goal")
    suspend fun updateGoal(day: Long, goal: Int)

    @Insert
    suspend fun insertPlan(plan: DailyPlan)

    @Insert
    suspend fun insertPlanPacks(planPacks: List<DailyPlanPack>)

    @Query("SELECT packId FROM daily_plan_packs WHERE day = :day AND packId NOT IN $RetiredIds ORDER BY position")
    suspend fun planPackIds(day: Long): List<String>

    @Query("""
        SELECT packId FROM daily_plan_packs
        WHERE day = (SELECT MAX(day) FROM daily_plans WHERE day < :day) AND packId NOT IN $RetiredIds
        ORDER BY position
    """)
    suspend fun previousPlanPackIds(day: Long): List<String>

    @Insert
    suspend fun insertPlanWords(planWords: List<DailyPlanWord>)

    @Insert
    suspend fun insertSources(sources: List<DailyPlanSource>)

    @Query("""
        SELECT source.packId, source.extra FROM daily_plan_sources AS source
        JOIN daily_plan_words AS queued ON queued.day = source.day AND queued.wordId = source.wordId
        WHERE source.day = :day AND source.packId NOT IN $RetiredIds
          AND NOT EXISTS (SELECT 1 FROM review_states AS review WHERE review.wordId = source.wordId)
        GROUP BY source.packId, source.extra
        ORDER BY MIN(queued.position)
    """)
    suspend fun pendingSources(day: Long): List<PendingBook>

    @Query("SELECT EXISTS(SELECT 1 FROM daily_plan_sources WHERE day = :day)")
    suspend fun hasSources(day: Long): Boolean

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM daily_plan_words WHERE day = :day")
    suspend fun nextPlanPosition(day: Long): Int

    @Query("SELECT packId FROM daily_plan_turns WHERE day = :day")
    suspend fun lastBook(day: Long): String?

    @Upsert
    suspend fun saveTurn(turn: DailyPlanTurn)

    // Only needed once when resuming a 1.0.0 plan without per-word sources.
    @Query("""
        SELECT queued.wordId FROM daily_plan_words queued
        JOIN study_pack_words member ON member.wordId = queued.wordId AND member.packId = :packId
        WHERE queued.day = :day ORDER BY member.position
    """)
    suspend fun legacyCandidates(day: Long, packId: String): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markGoalReached(notice: DailyGoalNotice): Long

    @Query("SELECT COUNT(*) FROM learning_events WHERE day = :day AND mode = 'New'")
    suspend fun newCount(day: Long): Int

    @Query(
        """
        SELECT
            (SELECT COUNT(*) FROM daily_plan_words AS entry
             WHERE entry.day = :day AND NOT EXISTS
               (SELECT 1 FROM review_states AS review WHERE review.wordId = entry.wordId)) AS pending,
            (SELECT COUNT(*) FROM learning_events WHERE day = :day AND mode = 'New') AS completed
        """,
    )
    suspend fun planProgress(day: Long): PlanProgress

    @Query(
        """
        SELECT word.* FROM daily_plan_words AS entry
        INNER JOIN study_words AS word ON word.id = entry.wordId
        WHERE entry.day = :day
          AND NOT EXISTS (SELECT 1 FROM review_states AS review WHERE review.wordId = entry.wordId)
        ORDER BY entry.position LIMIT 1
        """,
    )
    suspend fun nextNewWord(day: Long): StudyWord?

    @Query(
        """
        SELECT word.*, review.intervalDays FROM review_states AS review
        INNER JOIN study_words AS word ON word.id = review.wordId
        WHERE review.dueDay <= :day ORDER BY review.dueDay, review.wordId LIMIT 1
        """,
    )
    suspend fun nextDueCard(day: Long): DueCard?

    @Query("SELECT COUNT(*) FROM review_states WHERE dueDay <= :day")
    suspend fun dueCount(day: Long): Int

    @Query("SELECT * FROM review_states WHERE wordId = :wordId")
    suspend fun reviewState(wordId: String): ReviewState?

    @Upsert
    suspend fun saveReviewState(state: ReviewState)

    @Insert
    suspend fun insertEvent(event: LearningEvent)
}
