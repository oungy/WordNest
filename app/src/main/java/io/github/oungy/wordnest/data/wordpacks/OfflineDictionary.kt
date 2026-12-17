package io.github.oungy.wordnest.data.wordpacks

import android.content.res.AssetManager
import io.github.oungy.wordnest.data.local.study.IndexWord
import io.github.oungy.wordnest.data.local.study.LibraryDao
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.data.local.study.parseAtlasRow
import io.github.oungy.wordnest.domain.reading.lookupForms
import java.io.DataInputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Index only the short definitions. Fetch full entries lazily without installing a book. */
internal class OfflineDictionary(private val assets: AssetManager, private val library: LibraryDao) {
    private data class Entry(val word: IndexWord, val level: String, val offset: Int, val size: Int)

    private val index by lazy {
        assets.open("wordpacks/lookup.tsv").bufferedReader().useLines { lines ->
            lines.map { line ->
                val f = line.split('\t')
                Entry(IndexWord("atlas-" + f[0], f[1], f[2], f[3]), f[4], f[5].toInt(), f[6].toInt())
            }.associateBy { it.word.spelling.lowercase(Locale.ROOT) }
        }
    }

    private fun entry(row: Entry): StudyWord {
        val bytes = ByteArray(row.size)
        DataInputStream(assets.open("wordpacks/atlas-" + row.level + ".tsv")).use { stream ->
            check(stream.skipBytes(row.offset) == row.offset)
            stream.readFully(bytes)
        }
        return parseAtlasRow(bytes.toString(Charsets.UTF_8)).also { check(it.id == row.word.id) }
    }

    suspend fun search(raw: String, installed: Set<String>, limit: Int = 24): List<IndexWord> =
        withContext(Dispatchers.Default) {
            val query = raw.trim().lowercase(Locale.ROOT)
            if (query.isBlank()) return@withContext emptyList()
            val terms = withContext(Dispatchers.IO) { index }
            val direct = terms[query]?.word
            val prefix = mutableListOf<IndexWord>()
            val other = mutableListOf<IndexWord>()
            for ((spelling, row) in terms) {
                if (prefix.size >= limit) break
                val word = row.word
                if (word.id in installed || word == direct) continue
                if (spelling.startsWith(query)) prefix.add(word)
                else if (other.size < limit && (spelling.contains(query) || word.chineseDefinition.contains(query) ||
                        word.definition.contains(query, ignoreCase = true))) other.add(word)
            }
            (listOfNotNull(direct?.takeUnless { it.id in installed }) + prefix + other).take(limit)
        }

    suspend fun readingTargets(ids: List<String>): List<StudyWord> = withContext(Dispatchers.IO) {
        ids.map { id ->
            val row = index.getValue(id.removePrefix("atlas-"))
            check(row.word.id == id)
            entry(row)
        }
    }

    suspend fun lookup(raw: String, atlasOnly: Boolean = false): List<StudyWord> = withContext(Dispatchers.IO) {
        val forms = lookupForms(raw)
        if (forms.isEmpty()) return@withContext emptyList()
        if (atlasOnly) return@withContext listOfNotNull(index[forms.first()]?.let(::entry))
        val matches = library.matches(forms).groupBy { it.spelling.lowercase(Locale.ROOT) }
        val results = linkedMapOf<String, StudyWord>()
        for (form in forms) {
            for (match in matches[form].orEmpty()) results[match.id] = match
            val bundled = index[form]
            if (bundled != null && bundled.word.id !in results) {
                results[bundled.word.id] = entry(bundled)
            }
            if (results.isNotEmpty()) break
        }
        results.values.toList()
    }
}
