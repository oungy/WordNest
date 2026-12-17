package io.github.oungy.wordnest.data.local.study

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "study_words")
internal data class StudyWord(
    @PrimaryKey val id: String,
    val spelling: String,
    val partOfSpeech: String,
    val definition: String,
    val chineseDefinition: String,
    val example: String,
    val chineseExample: String,
    @ColumnInfo(defaultValue = "''") val uk: String = "",
    @ColumnInfo(defaultValue = "''") val us: String = "",
    @ColumnInfo(defaultValue = "''") val phrases: String = "",
    @ColumnInfo(defaultValue = "''") val tip: String = "",
    @ColumnInfo(defaultValue = "''") val reference: String = "",
)

@Entity(tableName = "study_packs")
internal data class StudyPack(
    @PrimaryKey val id: String,
    val position: Int,
    val contentVersion: Int,
    @ColumnInfo(defaultValue = "''") val title: String = "",
)

@Entity(
    tableName = "study_pack_words",
    primaryKeys = ["packId", "wordId"],
    foreignKeys = [
        ForeignKey(entity = StudyPack::class, parentColumns = ["id"], childColumns = ["packId"]),
        ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"]),
    ],
    indices = [Index("wordId"), Index(value = ["packId", "position"], unique = true)],
)
internal data class StudyPackWord(val packId: String, val wordId: String, val position: Int)

@Entity(
    tableName = "selected_study_packs",
    foreignKeys = [
        ForeignKey(entity = StudyPack::class, parentColumns = ["id"], childColumns = ["packId"]),
    ],
)
internal data class SelectedStudyPack(@PrimaryKey val packId: String)

@Entity(tableName = "study_preferences")
internal data class StudyPreferences(@PrimaryKey val id: Int = 0, val dailyLimit: Int)

@Entity(tableName = "daily_plans")
internal data class DailyPlan(@PrimaryKey val day: Long, val goal: Int)

@Entity(
    tableName = "daily_plan_packs",
    primaryKeys = ["day", "packId"],
    foreignKeys = [
        ForeignKey(entity = DailyPlan::class, parentColumns = ["day"], childColumns = ["day"]),
        ForeignKey(entity = StudyPack::class, parentColumns = ["id"], childColumns = ["packId"]),
    ],
    indices = [Index("packId")],
)
internal data class DailyPlanPack(val day: Long, val packId: String, val position: Int)

@Entity(
    tableName = "daily_plan_words",
    primaryKeys = ["day", "wordId"],
    foreignKeys = [
        ForeignKey(entity = DailyPlan::class, parentColumns = ["day"], childColumns = ["day"]),
        ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"]),
    ],
    indices = [Index("wordId"), Index(value = ["day", "position"], unique = true)],
)
internal data class DailyPlanWord(val day: Long, val wordId: String, val position: Int)

// A book update can drop a word from its contents. Keep the book and plan references
// independently so that such an update cannot invalidate a card already in the queue.
@Entity(
    tableName = "daily_plan_sources",
    primaryKeys = ["day", "wordId"],
    foreignKeys = [
        ForeignKey(entity = DailyPlanWord::class, parentColumns = ["day", "wordId"], childColumns = ["day", "wordId"]),
        ForeignKey(entity = StudyPack::class, parentColumns = ["id"], childColumns = ["packId"]),
    ],
    indices = [Index("packId")],
)
internal data class DailyPlanSource(val day: Long, val wordId: String, val packId: String, val extra: Boolean)

// Replacing the selection resets rotation without changing any saved cards.
@Entity(
    tableName = "daily_plan_turns",
    foreignKeys = [
        ForeignKey(entity = DailyPlan::class, parentColumns = ["day"], childColumns = ["day"]),
        ForeignKey(
            entity = SelectedStudyPack::class, parentColumns = ["packId"], childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("packId")],
)
internal data class DailyPlanTurn(@PrimaryKey val day: Long, val packId: String)

// Device-local, independent of exporting or restoring a learning record.
@Entity(tableName = "daily_goal_notices")
internal data class DailyGoalNotice(@PrimaryKey val day: Long)

@Entity(
    tableName = "learning_events",
    primaryKeys = ["day", "mode", "wordId"],
    foreignKeys = [
        ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"]),
    ],
    indices = [Index("wordId")],
)
internal data class LearningEvent(
    val day: Long,
    val mode: String,
    val wordId: String,
    val rating: String,
    val recordedAtMillis: Long,
)

@Entity(
    tableName = "review_states",
    foreignKeys = [
        ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"]),
    ],
    indices = [Index("dueDay")],
)
internal data class ReviewState(
    @PrimaryKey val wordId: String,
    val dueDay: Long,
    val intervalDays: Int,
    val ruleVersion: Int,
)
