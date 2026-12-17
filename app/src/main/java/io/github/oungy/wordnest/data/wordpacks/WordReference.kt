package io.github.oungy.wordnest.data.wordpacks

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

internal data class Sense(val part: String, val en: String, val zh: String)
internal data class WordReference(
    val senses: List<Sense>, val example: String, val translation: String,
    val family: List<String>, val synonyms: List<String>, val antonyms: List<String>,
)

// Optional material stays out of list projections and prompts. Decode only when
// opening the reference section, or when checking data from a backup.
internal fun decodeReference(source: String): WordReference? {
    if (source.isEmpty() || source.length > 8192) return null
    return try {
        val obj = JSONObject(source)
        fun JSONArray.strings(max: Int): List<String> {
            require(length() <= max)
            return List(length()) { i ->
                val value = get(i)
                require(value is String && value.isNotBlank() && value.length <= 1200 && '\u0000' !in value)
                value
            }
        }
        val entries = obj.getJSONArray("senses")
        require(entries.length() <= 6)
        val senses = List(entries.length()) { i ->
            val row = entries.getJSONArray(i).strings(3)
            require(row.size == 3)
            Sense(row[0], row[1], row[2])
        }
        val pair = obj.getJSONArray("example").strings(2)
        require(pair.size == 2)
        WordReference(senses, pair[0], pair[1], obj.getJSONArray("family").strings(12),
            obj.getJSONArray("synonyms").strings(12), obj.getJSONArray("antonyms").strings(12))
    } catch (_: JSONException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
}
