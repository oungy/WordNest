package io.github.oungy.wordnest.data.local.study

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "word_notes",
    foreignKeys = [ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"])],
)
internal data class WordNote(@PrimaryKey val wordId: String, val body: String)

@Entity(tableName = "conversations")
internal data class Conversation(
    @PrimaryKey val id: String,
    val title: String,
    val contextLabel: String,
    val contextText: String,
    val updated: Long,
)

// A pending row is already safe to show after process death. Only completed answers
// may become part of a later request. Draft tokens stay in memory.
@Entity(
    tableName = "exchanges",
    foreignKeys = [ForeignKey(
        entity = Conversation::class, parentColumns = ["id"], childColumns = ["conversationId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("conversationId")],
)
internal data class Exchange(
    @PrimaryKey val id: String,
    val conversationId: String,
    val question: String,
    val answer: String,
    val model: String,
    val complete: Boolean,
)

@Entity(tableName = "articles")
internal data class Article(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val translation: String,
    val topic: String,
    val level: String,
    val model: String,
    val created: Long,
    val promptVersion: Int = 1,
)

@Entity(
    tableName = "article_words",
    primaryKeys = ["articleId", "wordId"],
    indices = [Index("wordId")],
    foreignKeys = [
        ForeignKey(entity = Article::class, parentColumns = ["id"], childColumns = ["articleId"],
            onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = StudyWord::class, parentColumns = ["id"], childColumns = ["wordId"]),
    ],
)
internal data class ArticleWord(val articleId: String, val wordId: String, val position: Int, val covered: Boolean)

internal data class ArticleSummary(val id: String, val title: String, val level: String, val created: Long)
internal data class ThreadSummary(val id: String, val title: String, val contextLabel: String, val updated: Long)

@Dao
internal interface JournalDao {
    @Query("SELECT body FROM word_notes WHERE wordId=:wordId")
    fun note(wordId: String): Flow<String?>

    @Upsert
    suspend fun writeNote(note: WordNote)

    @Query("DELETE FROM word_notes WHERE wordId=:id")
    suspend fun deleteNote(id: String)

    @Query("SELECT id, title, contextLabel, updated FROM conversations ORDER BY updated DESC, rowid DESC")
    fun history(): Flow<List<ThreadSummary>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun conversation(id: String): Conversation?

    @Upsert
    suspend fun saveConversation(conversation: Conversation)

    @Query("SELECT * FROM exchanges WHERE conversationId=:id ORDER BY rowid")
    suspend fun messages(id: String): List<Exchange>

    @Upsert
    suspend fun saveExchange(exchange: Exchange)

    @Query("DELETE FROM conversations WHERE id=:id")
    suspend fun deleteConversation(id: String)

    @Query("SELECT id, title, level, created FROM articles ORDER BY created DESC, rowid DESC")
    fun articles(): Flow<List<ArticleSummary>>

    @Query("SELECT * FROM articles WHERE id = :id")
    suspend fun article(id: String): Article?

    @Query("SELECT w.* FROM article_words aw JOIN study_words w ON w.id = aw.wordId WHERE articleId=:id ORDER BY aw.position")
    suspend fun articleWords(id: String): List<StudyWord>

    @Insert
    suspend fun addArticle(article: Article)

    @Insert
    suspend fun addTargets(words: List<ArticleWord>)

    @Query("DELETE FROM articles WHERE id=:id")
    suspend fun deleteArticle(id: String)
}
