package io.github.oungy.wordnest.data.wordpacks

import androidx.room.withTransaction
import io.github.oungy.wordnest.data.local.study.StudyDatabase
import io.github.oungy.wordnest.data.local.study.StudyPack
import io.github.oungy.wordnest.data.local.study.StudyPackWord
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.data.local.study.ensureBundledCatalog
import java.io.InputStream
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import android.content.res.AssetManager

internal val atlasSizes = linkedMapOf(
    "atlas-A1" to 785, "atlas-A2" to 1039, "atlas-B1" to 1465,
    "atlas-B2" to 2127, "atlas-C1" to 1608, "atlas-C2" to 274,
)

internal data class PersonalBook(
    val id: String, val name: String, val version: Int, val words: List<StudyWord>, val skipped: Int,
)

internal enum class ImportProblem { Format, TooLarge, Duplicate, Older, Changed, Same, Identity }
internal class PackException(val issue: ImportProblem, val line: Int = 0) : Exception()

private fun invalid(line: Int = 0): Nothing = throw PackException(ImportProblem.Format, line)

private fun fingerprint(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).take(16)
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

private fun normalized(s: String) =
    Normalizer.normalize(s.trim(), Normalizer.Form.NFKC).lowercase(Locale.ROOT)

// One physical line per record. Double quotes allow commas/tabs and escaped "".
private fun fields(text: String, delimiter: Char, line: Int): List<String> {
    val result = mutableListOf<String>()
    var pos = 0
    while (true) {
        val field = StringBuilder()
        if (text.getOrNull(pos) == '"') {
            pos++
            while (true) {
                val ch = text.getOrNull(pos++) ?: invalid(line)
                if (ch != '"') field.append(ch)
                else if (text.getOrNull(pos) == '"') { field.append('"'); pos++ }
                else break
            }
            if (pos < text.length && text[pos] != delimiter) invalid(line)
        } else {
            while (pos < text.length && text[pos] != delimiter) {
                if (text[pos] == '"') invalid(line)
                field.append(text[pos++])
            }
        }
        result.add(field.toString().trim())
        if (result.size > 7) invalid(line)
        if (pos >= text.length) return result
        pos++
    }
}

internal fun parseBook(input: InputStream, fileName: String): PersonalBook {
    var name = fileName.substringBeforeLast('.').trim()
    var version = 1
    var key = normalized(name)
    var delimiter: Char? = null
    var header = false
    var hasMeta = false
    var skipped = 0
    val rows = linkedMapOf<String, StudyWord>()
    val utf8 = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
    var size = 0
    val buffer = CharArray(4096)
    val source = StringBuilder()
    java.io.InputStreamReader(input, utf8).use { reader ->
        while (true) {
            val n = reader.read(buffer)
            if (n < 0) break
            size += n
            if (size > 4_000_000) throw PackException(ImportProblem.TooLarge)
            source.append(buffer, 0, n)
        }
    }
    source.removePrefix("\uFEFF").lineSequence().forEachIndexed { index, text ->
        val line = index + 1
        if (text.isBlank()) return@forEachIndexed
        if (text.length > 6000 || text.any { it.isISOControl() && it != '\t' }) invalid(line)
        if (text.startsWith("#wordnest")) {
            if (hasMeta || delimiter != null) invalid(line)
            val meta = text.split('\t')
            if (meta.size != 4 || meta[0] != "#wordnest" ||
                !meta[1].matches(Regex("[A-Za-z0-9._-]{1,64}"))) invalid(line)
            hasMeta = true
            key = meta[1]
            version = meta[2].toIntOrNull()?.takeIf { it > 0 } ?: invalid(line)
            name = meta[3].trim()
            return@forEachIndexed
        }
        if (text.startsWith("#")) return@forEachIndexed
        if (name.isBlank() || name.length > 80 || name.any { it.isISOControl() }) invalid(line)
        val sep = delimiter ?: (if ('\t' in text) '\t' else ',').also { delimiter = it }
        val row = fields(text, sep, line)
        if (row.size < 2) invalid(line)
        if (!header && rows.isEmpty() && normalized(row[0]) in listOf("word", "spelling", "单词") &&
            normalized(row[1]) in listOf("meaning", "zh", "释义", "中文释义", "definition")) {
            header = true
            return@forEachIndexed
        }
        fun field(i: Int, max: Int) = row.getOrNull(i).orEmpty().also { if (it.length > max) invalid(line) }
        val word = field(0, 96)
        val zh = field(1, 600)
        val example = field(2, 1200)
        val translation = field(3, 1200)
        val part = field(4, 32)
        val en = field(5, 600).ifBlank { zh }
        val sense = field(6, 96)
        if (word.none { it.isLetter() } || zh.isBlank() || example.isEmpty() && translation.isNotEmpty()) invalid(line)
        val identity = if (sense.isBlank()) "word:" + normalized(word) + ":" + normalized(part) else "id:$sense"
        val id = "local-" + fingerprint("$key\u0000$identity")
        val entry = StudyWord(id, word, part, en, zh, example, translation)
        val previous = rows.put(id, entry)
        if (previous == entry) skipped++
        else if (previous != null) throw PackException(ImportProblem.Duplicate, line)
        if (rows.size > 10_000) throw PackException(ImportProblem.TooLarge)
    }
    if (rows.isEmpty()) invalid()
    return PersonalBook("personal-" + fingerprint(key), name, version, rows.values.toList(), skipped)
}

internal class WordPackImporter(private val db: StudyDatabase, private val assets: AssetManager) {
    private val dao = db.studyDao()

    suspend fun checkVersion(book: PersonalBook): Int? {
        val old = dao.pack(book.id) ?: return null
        if (old.contentVersion > book.version) throw PackException(ImportProblem.Older)
        if (old.contentVersion == book.version) {
            val same = old.title == book.name && dao.packWords(old.id) == book.words
            throw PackException(if (same) ImportProblem.Same else ImportProblem.Changed)
        }
        return old.contentVersion
    }

    suspend fun install(book: PersonalBook) = db.withTransaction {
        dao.ensureBundledCatalog(assets)
        checkVersion(book)
        val old = dao.pack(book.id)
        dao.putPack(StudyPack(book.id, old?.position ?: dao.nextPosition(), book.version, book.name))
        dao.removeEntries(book.id)
        for (chunk in book.words.chunked(400)) {
            val existing = dao.wordsById(chunk.map { it.id }).associateBy { it.id }
            for (word in chunk) {
                val previous = existing[word.id] ?: continue
                if (normalized(previous.spelling) != normalized(word.spelling)) {
                    throw PackException(ImportProblem.Identity)
                }
            }
            dao.putWords(chunk)
        }
        // Removed words may still be referenced by a plan, note, article, or review.
        dao.insertPackWords(book.words.mapIndexed { i, word -> StudyPackWord(book.id, word.id, i) })
    }
}
