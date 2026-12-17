package io.github.oungy.wordnest.data.backup

import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonWriter
import io.github.oungy.wordnest.data.local.study.DailyLimits
import io.github.oungy.wordnest.data.local.study.RetiredIds
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.StudyMode
import io.github.oungy.wordnest.data.local.study.retireBooks
import io.github.oungy.wordnest.data.local.study.retiredBooks
import io.github.oungy.wordnest.data.wordpacks.decodeReference
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.ReviewRuleVersion
import io.github.oungy.wordnest.domain.library.NotebookRules
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class BackupPreview(
    val created: Long, val books: Int, val words: Int, val learned: Int, val notebooks: Int,
    val saved: Int, val articles: Int, val notes: Int, val digest: String,
)

internal class EmptyBackup : Exception()
internal class IncompatibleBackup : Exception()
internal class OversizeBackup : Exception()

// The file cannot supply SQL, table names, column lists or binding types.
// '+' denotes INTEGER. Order preserves parents before children and event row order.
private class Table(val name: String, fields: String) {
    val columns = fields.split(' ')
    val select = columns.joinToString(",") { it.removePrefix("+") }
    val placeholders = columns.joinToString(",") { "?" }
}

private val versionOne = listOf(
    Table("study_words", "id spelling partOfSpeech definition chineseDefinition example chineseExample uk us phrases tip reference"),
    Table("study_packs", "id +position +contentVersion title"),
    Table("study_pack_words", "packId wordId +position"),
    Table("selected_study_packs", "packId"),
    Table("study_preferences", "+id +dailyLimit"),
    Table("daily_plans", "+day +goal"),
    Table("daily_plan_packs", "+day packId +position"),
    Table("daily_plan_words", "+day wordId +position"),
    Table("learning_events", "+day mode wordId rating +recordedAtMillis"),
    Table("review_states", "wordId +dueDay +intervalDays +ruleVersion"),
    Table("notebooks", "id name nameKey"),
    Table("notebook_words", "notebookId wordId"),
    Table("saved_words", "wordId"),
    Table("word_notes", "wordId body"),
    Table("articles", "id title body translation topic level model +created +promptVersion"),
    Table("article_words", "articleId wordId +position +covered"),
)

// The local daily_goal_notices table intentionally stays on the device.
private val schema = versionOne + listOf(
    Table("daily_plan_sources", "+day wordId packId +extra"),
    Table("daily_plan_turns", "+day packId"),
)

private const val MaxBytes = 64L * 1024 * 1024
private const val FormatVersion = 3L

// Match the library's HiddenWordIds without writing unapproved backup data to Room.
// No extra IDs are retained for ordinary backups that contain no archived books.
private class CatalogCounts {
    var archivedBooks = 0
    private val archived = mutableSetOf<String>()
    private val visible = mutableSetOf<String>()

    fun count(table: String, row: List<Any>) {
        if (table == "study_packs" && row[0] in retiredBooks) archivedBooks++
        if (archivedBooks == 0) return
        when (table) {
            "study_pack_words" -> {
                val ids = if (row[0] in retiredBooks) archived else visible
                ids.add(row[1] as String)
            }
            "daily_plan_sources" -> if (row[2] !in retiredBooks) visible.add(row[1] as String)
            "notebook_words", "article_words" -> visible.add(row[1] as String)
            "review_states", "saved_words", "word_notes" -> visible.add(row[0] as String)
        }
    }

    val hiddenWords: Int get() = archived.count { it !in visible }
}

private class Checksum {
    private val hash = MessageDigest.getInstance("SHA-256")
    fun add(value: Any) {
        val bytes = value.toString().toByteArray()
        for (shift in 24 downTo 0 step 8) hash.update((bytes.size ushr shift).toByte())
        hash.update(bytes)
    }
    fun finish() = hash.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
}

internal class BackupRepository(private val db: StudyDatabase) {
    // Copy to app-private storage before touching a document provider. A slow provider
    // never holds an open transaction and a changed file cannot replace the preview.
    suspend fun export(temp: File, output: () -> OutputStream) = withContext(Dispatchers.IO) {
        try {
            db.withTransaction {
                val database = db.openHelper.readableDatabase
                val created = System.currentTimeMillis()
                val sum = Checksum()
                sum.add(FormatVersion)
                sum.add(created)
                JsonWriter(temp.bufferedWriter()).use { json ->
                    json.beginObject().name("format").value("WordNest")
                        .name("version").value(FormatVersion).name("created").value(created)
                        .name("tables").beginObject()
                    for (table in schema) {
                        sum.add(table.name)
                        json.name(table.name).beginArray()
                        database.query("SELECT " + table.select + " FROM " + table.name + " ORDER BY rowid").use { rows ->
                            while (rows.moveToNext()) {
                                currentCoroutineContext().ensureActive()
                                json.beginArray()
                                table.columns.forEachIndexed { i, field ->
                                    if (field.startsWith("+")) {
                                        val value = rows.getLong(i)
                                        json.value(value)
                                        sum.add(value)
                                    } else {
                                        val value = rows.getString(i)
                                        json.value(value)
                                        sum.add(value)
                                    }
                                }
                                json.endArray()
                            }
                        }
                        json.endArray()
                    }
                    json.endObject().name("sha256").value(sum.finish()).endObject()
                }
            }
            if (temp.length() > MaxBytes) throw OversizeBackup()
            // Never offer an export which this version would reject on restore.
            read(temp)
            output().use { dest -> temp.inputStream().use { it.copyTo(dest) } }
            Unit
        } finally {
            temp.delete()
        }
    }

    suspend fun preview(input: InputStream, temp: File): BackupPreview = withContext(Dispatchers.IO) {
        input.use { source ->
            temp.outputStream().use { target ->
                val buffer = ByteArray(32768)
                var total = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = source.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MaxBytes) throw OversizeBackup()
                    target.write(buffer, 0, n)
                }
            }
        }
        read(temp)
    }

    suspend fun restore(temp: File, approved: BackupPreview) = db.withTransaction {
        val sql = db.openHelper.writableDatabase
        for (table in schema.asReversed()) sql.execSQL("DELETE FROM " + table.name)
        check(read(temp, sql) == approved)
        sql.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) }
        fun empty(query: String) = sql.query(query).use { check(!it.moveToFirst()) }
        empty("SELECT wordId FROM review_states EXCEPT SELECT wordId FROM learning_events WHERE mode='New'")
        empty("SELECT wordId FROM learning_events EXCEPT SELECT wordId FROM review_states")
        empty("SELECT day,wordId FROM learning_events WHERE mode='New' EXCEPT SELECT day,wordId FROM daily_plan_words")
        empty("SELECT id FROM study_packs EXCEPT SELECT packId FROM study_pack_words")
        empty("SELECT id FROM articles WHERE promptVersion <> 0 EXCEPT SELECT articleId FROM article_words")
        // Only a revised personal list can drop a queued member. An archived entry
        // cannot acquire a new source just because the backup claims it had one.
        empty("""
            SELECT packId,wordId FROM daily_plan_sources
            WHERE packId NOT GLOB 'personal-*' OR wordId NOT GLOB 'local-*'
               OR wordId IN (SELECT wordId FROM study_pack_words WHERE packId IN $RetiredIds)
            EXCEPT SELECT packId,wordId FROM study_pack_words
        """)
        sql.retireBooks()
        sql.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) }
    }

    private suspend fun read(file: File, sql: SupportSQLiteDatabase? = null): BackupPreview {
        val sizes = mutableMapOf<String, Int>()
        val catalog = CatalogCounts()
        val sum = Checksum()
        val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        JsonReader(InputStreamReader(file.inputStream().buffered(), decoder)).use { reader ->
            reader.strictness = Strictness.STRICT
            fun name(expected: String) = require(reader.nextName() == expected)
            fun number(): Long {
                require(reader.peek() == JsonToken.NUMBER)
                return reader.nextLong()
            }
            fun text(): String {
                require(reader.peek() == JsonToken.STRING)
                return reader.nextString().also { require(it.length <= 32_768 && '\u0000' !in it) }
            }
            reader.beginObject()
            name("format")
            require(text() == "WordNest")
            name("version")
            val version = number()
            val tables = when (version) {
                1L -> versionOne
                2L -> schema
                FormatVersion -> schema.also { sum.add(version) }
                else -> throw IncompatibleBackup()
            }
            name("created")
            val created = number()
            sum.add(created)
            name("tables")
            reader.beginObject()
            for (table in tables) {
                name(table.name)
                sum.add(table.name)
                reader.beginArray()
                var count = 0
                val statement = sql?.compileStatement(
                    "INSERT INTO " + table.name + " (" + table.select + ") VALUES (" + table.placeholders + ")",
                )
                try {
                    while (reader.hasNext()) {
                        currentCoroutineContext().ensureActive()
                        reader.beginArray()
                        val row = table.columns.mapIndexed { i, field ->
                            val value: Any = if (field.startsWith("+")) {
                                number().also { statement?.bindLong(i + 1, it) }
                            } else {
                                text().also { statement?.bindString(i + 1, it) }
                            }
                            sum.add(value)
                            value
                        }
                        reader.endArray()
                        validate(table.name, row)
                        catalog.count(table.name, row)
                        statement?.executeInsert()
                        count++
                    }
                } finally {
                    statement?.close()
                }
                sizes[table.name] = count
                reader.endArray()
            }
            reader.endObject()
            name("sha256")
            val digest = sum.finish()
            require(digest == text())
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT)
            if (version < 3) require(sizes.getValue("study_words") > 0 && sizes.getValue("study_packs") > 0)
            val books = sizes.getValue("study_packs") - catalog.archivedBooks
            val words = sizes.getValue("study_words") - catalog.hiddenWords
            require(words >= 0 && (books == 0 || words > 0))
            val userTables = listOf("review_states", "notebooks", "saved_words", "word_notes", "articles")
            if (books == 0 && userTables.none { sizes.getValue(it) > 0 }) throw EmptyBackup()
            return BackupPreview(
                created, books, words, sizes.getValue("review_states"),
                sizes.getValue("notebooks"), sizes.getValue("saved_words"), sizes.getValue("articles"),
                sizes.getValue("word_notes"), digest,
            )
        }
    }

    private fun validate(table: String, row: List<Any>) {
        fun int(i: Int) = Math.toIntExact(row[i] as Long)
        fun str(i: Int) = row[i] as String
        when (table) {
            "study_words" -> require(str(0).isNotBlank() && str(1).length in 1..96 &&
                str(1).isNotBlank() && str(3).isNotBlank() && str(4).isNotBlank() &&
                (str(11).isEmpty() || decodeReference(str(11)) != null))
            "study_packs" -> require(str(0).isNotBlank() && int(1) >= 0 && int(2) > 0 && str(3).length <= 80)
            "study_preferences" -> require(int(0) == 0 && int(1) in DailyLimits)
            "daily_plans" -> require(int(1) in DailyLimits)
            "daily_plan_packs", "daily_plan_words", "study_pack_words" -> require(int(2) >= 0)
            "daily_plan_sources" -> require(str(1).isNotBlank() && str(2).isNotBlank() && int(3) in 0..1)
            "daily_plan_turns" -> require(str(1).isNotBlank())
            "learning_events" -> {
                StudyMode.valueOf(str(1))
                Rating.valueOf(str(3))
            }
            "review_states" -> require(int(2) in 1..30 && int(3) == ReviewRuleVersion)
            "notebooks" -> require(NotebookRules.isValidName(str(1)) && NotebookRules.nameKey(str(1)) == str(2))
            "word_notes" -> require(str(1).length in 1..2000)
            "articles" -> {
                require(str(1).isNotBlank() && str(1).length <= 160 && str(2).isNotBlank() &&
                    str(2).length <= 6000 && str(3).length <= 6000)
                if (str(0).startsWith("clip-")) {
                    require(int(8) == 0 && str(6).isEmpty() && str(5).isEmpty())
                } else {
                    require(int(8) == 1 && str(6).isNotBlank() && !str(0).startsWith("local-"))
                }
            }
            "article_words" -> require(int(2) in 0..11 && int(3) in 0..1)
        }
    }
}
