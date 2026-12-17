package io.github.oungy.wordnest.data.local.study

import android.content.res.AssetManager
import io.github.oungy.wordnest.data.wordpacks.atlasSizes

internal suspend fun StudyDao.installLevel(assets: AssetManager, id: String) {
    val expected = atlasSizes[id] ?: return
    if (hasPack(id)) return
    val words = readLevel(assets, id)
    check(words.size == expected)
    // A reader may have saved an individual dictionary entry before installing this level.
    putWords(words)
    insertPacks(listOf(StudyPack(id, nextPosition(), 1)))
    insertPackWords(words.mapIndexed { i, word -> StudyPackWord(id, word.id, i) })
}

internal fun readLevel(assets: AssetManager, id: String, limit: Int = Int.MAX_VALUE): List<StudyWord> {
    require(id in atlasSizes)
    return assets.open("wordpacks/$id.tsv").bufferedReader().useLines { rows ->
        rows.take(limit).map(::parseAtlasRow).toList()
    }
}

internal fun parseAtlasRow(row: String): StudyWord {
    val f = row.split('\t')
    check(f.size == 13)
    return StudyWord("atlas-" + f[0], f[1], f[2], f[3], f[4], f[5], f[6],
        f[7], f[8], f[9], listOf(f[10], f[11]).filter { it.isNotBlank() }.joinToString("\n"), f[12])
}
