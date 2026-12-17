package io.github.oungy.wordnest.data.local.study

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Only these historical IDs are reserved. Titles, spellings and list lengths can coincide.
private const val Foundations = "foundations"
private const val Everyday = "everyday"
private const val Campus = "campus-and-projects"
internal val retiredBooks = setOf(Foundations, Everyday, Campus)
internal const val RetiredIds = "('$Foundations', '$Everyday', '$Campus')"

// Keep original memberships for old plans. Referenced words still appear in lookup and library.
internal const val HiddenWordIds = """(
    SELECT wordId FROM study_pack_words WHERE packId IN $RetiredIds
    EXCEPT SELECT wordId FROM study_pack_words WHERE packId NOT IN $RetiredIds
    EXCEPT SELECT wordId FROM review_states
    EXCEPT SELECT wordId FROM notebook_words
    EXCEPT SELECT wordId FROM saved_words
    EXCEPT SELECT wordId FROM word_notes
    EXCEPT SELECT wordId FROM article_words
    EXCEPT SELECT wordId FROM daily_plan_sources WHERE packId NOT IN $RetiredIds
)"""

internal val retireSampleBooks = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) = db.retireBooks()
}

// Called inside Room's migration or the restore transaction, after validating the original rows.
// A source may have outlived its membership after a personal book revision.
internal fun SupportSQLiteDatabase.retireBooks() {
    execSQL("DELETE FROM daily_plan_turns WHERE packId IN $RetiredIds")
    execSQL("DELETE FROM selected_study_packs WHERE packId IN $RetiredIds")
    val unanswered = "wordId NOT IN (SELECT wordId FROM review_states)"
    val surviving = "SELECT wordId FROM study_pack_words WHERE packId NOT IN $RetiredIds"
    execSQL("""
        UPDATE daily_plan_sources SET packId = (
            SELECT member.packId FROM study_pack_words member
            JOIN study_packs p ON p.id = member.packId
            WHERE member.wordId = daily_plan_sources.wordId AND member.packId NOT IN $RetiredIds
            ORDER BY p.position, p.id LIMIT 1
        )
        WHERE packId IN $RetiredIds AND $unanswered AND wordId IN ($surviving)
    """)
    execSQL("DELETE FROM daily_plan_sources WHERE packId IN $RetiredIds AND $unanswered")
    // Format 1 and Room <= 3 have no per-card sources. Use the stable word ID, never spelling.
    execSQL("""
        DELETE FROM daily_plan_words
        WHERE $unanswered AND wordId IN (
            SELECT wordId FROM study_pack_words WHERE packId IN $RetiredIds
            EXCEPT $surviving
        ) AND NOT EXISTS (
            SELECT 1 FROM daily_plan_sources source
            WHERE source.day = daily_plan_words.day AND source.wordId = daily_plan_words.wordId
        )
    """)
}
