package io.github.oungy.wordnest.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.PackProgress
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.data.local.study.retiredBooks
import io.github.oungy.wordnest.data.wordpacks.atlasSizes

internal enum class BookGroup { All, College }

private val collegeIds = setOf("atlas-B1", "atlas-B2", "atlas-C1")

internal data class StudyBook(
    val id: String, val title: String, val level: String?, val total: Int, val learned: Int,
    val installed: Boolean, val selected: Boolean,
) {
    val college get() = id in collegeIds
    val label get() = if (level == null) title else "$level · $title"
    val progress get() = (learned.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
}

internal fun bookCatalog(
    packs: List<PackProgress>, selected: Set<String>, levelTitles: Map<String, String>,
): List<StudyBook> {
    val installed = packs.associateBy { it.id }
    // A bundled level is visible before installation and keeps the same identity afterwards.
    return (atlasSizes.keys + installed.keys - retiredBooks).map { id ->
        val pack = installed[id]
        val level = id.takeIf { it in atlasSizes }?.substringAfter('-')
        StudyBook(
            id, levelTitles[id] ?: pack?.title?.ifBlank { id } ?: id, level,
            pack?.total ?: atlasSizes.getValue(id), pack?.learned ?: 0, pack != null, id in selected,
        )
    }
}

internal fun List<StudyBook>.filtered(group: BookGroup, raw: String): List<StudyBook> {
    val query = raw.trim()
    return filter { (group == BookGroup.All || it.college) && it.label.contains(query, ignoreCase = true) }
}

@Composable
internal fun rememberBooks(dashboard: StudyDashboard): List<StudyBook> {
    val titles = mapOf(
        "atlas-A1" to stringResource(R.string.level_a1), "atlas-A2" to stringResource(R.string.level_a2),
        "atlas-B1" to stringResource(R.string.level_b1), "atlas-B2" to stringResource(R.string.level_b2),
        "atlas-C1" to stringResource(R.string.level_c1), "atlas-C2" to stringResource(R.string.level_c2),
    )
    return remember(dashboard.packs, dashboard.selectedPackIds, titles) {
        bookCatalog(dashboard.packs, dashboard.selectedPackIds.toSet(), titles)
    }
}
