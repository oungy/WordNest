package io.github.oungy.wordnest.ui.learning

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.CampusPackId
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.data.wordpacks.atlasSizes
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.LocalNight
import io.github.oungy.wordnest.ui.theme.LocalOptions
import io.github.oungy.wordnest.ui.theme.PanelShape
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

internal enum class TodayAction { Appearance, Books, Goal, Learn, Review, Practice, Reading }

private data class PackLabels(@get:StringRes val title: Int, @get:StringRes val description: Int)

private val packLabels = mapOf(
    "foundations" to PackLabels(R.string.book_foundations, R.string.book_foundations_description),
    "everyday" to PackLabels(R.string.book_everyday, R.string.book_everyday_description),
    CampusPackId to PackLabels(R.string.book_campus_and_projects, R.string.book_campus_and_projects_description),
)

@Composable
internal fun TodayScreen(
    modifier: Modifier,
    state: StudyUiState,
    focus: Map<TodayAction, FocusRequester>,
    onAction: (TodayAction) -> Unit,
    onReload: () -> Unit,
    canRead: Boolean,
) {
    val dashboard = state.dashboard
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) {
        DateTimeFormatter.ofPattern(if (locale.language == "zh") "M月d日  EEEE" else "EEEE, MMMM d", locale)
    }
    fun request(action: TodayAction) = Modifier.focusRequester(focus.getValue(action))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.today), dashboard?.day?.format(format)) {
            SymbolButton(Glyph.Settings, stringResource(R.string.settings), { onAction(TodayAction.Appearance) },
                request(TodayAction.Appearance))
        }
        StudyStatus(state.error)
        if (dashboard == null) {
            if (state.error == null) Caption(stringResource(R.string.study_loading))
            else StudyButton(stringResource(R.string.try_again), onReload, enabled = !state.busy)
            return@Column
        }
        val books = dashboard.selectedPackIds.map { packTitle(it, dashboard) }
        val day = dashboard.day.toEpochDay()
        val activity = dashboard.activity.firstOrNull { it.day == day }
        val empty = !dashboard.canLearn && books.isEmpty()
        val large = LocalDensity.current.fontScale > 1.35f
        val landscape = LocalOptions.current.landscape
        val foreground = if (!landscape) MaterialTheme.colorScheme.onPrimaryContainer else if (LocalNight.current) Color(0xFFE8F9F0) else Color(0xFF133F34)
        val learned = dashboard.newCompleted
        val goal = dashboard.dailyLimit
        Box(Modifier.fillMaxWidth().clip(PanelShape)) {
            if (landscape) LakeArt(Modifier.matchParentSize())
            else Box(Modifier.matchParentSize().background(MaterialTheme.colorScheme.primaryContainer))
            Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.new_study_title), style = MaterialTheme.typography.titleSmall, color = foreground)
                if (empty && learned == 0) {
                    Text(stringResource(R.string.choose_first), style = MaterialTheme.typography.headlineSmall,
                        color = foreground, modifier = Modifier.fillMaxWidth(if (large) 0.83f else 0.65f))
                } else {
                    if (learned > goal) {
                        Text(stringResource(R.string.goal_extra, learned, learned - goal),
                            style = MaterialTheme.typography.headlineSmall, color = foreground)
                    } else {
                        FlowRow(itemVerticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(learned.toString(), fontSize = 51.sp, lineHeight = 57.sp,
                                fontWeight = FontWeight.SemiBold, letterSpacing = (-1.8).sp, color = foreground)
                            Text("/  $goal", style = MaterialTheme.typography.headlineSmall,
                                color = foreground.copy(alpha = .85f))
                            if (learned == goal) {
                                Text(stringResource(R.string.goal_achieved), color = foreground,
                                    style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { (learned.toFloat() / goal).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(if (landscape) .66f else 1f),
                        color = foreground, trackColor = foreground.copy(alpha = .14f),
                        drawStopIndicator = {},
                    )
                    if (!dashboard.canLearn) {
                        Text(stringResource(if (empty) R.string.no_study_books else R.string.selected_books_complete),
                            style = MaterialTheme.typography.titleMedium, color = foreground)
                    }
                }
                Spacer(Modifier.height(6.dp))
                StudyButton(
                    stringResource(when {
                        empty -> R.string.choose_book
                        !dashboard.canLearn -> R.string.select_another
                        learned > 0 -> R.string.continue_study
                        else -> R.string.start_study
                    }),
                    { onAction(TodayAction.Learn) },
                    request(TodayAction.Learn),
                    enabled = !state.busy, icon = if (dashboard.canLearn) Glyph.Arrow else Glyph.Books,
                )
            }
        }
        if (dashboard.waitingForBookChange) {
            val separator = stringResource(R.string.book_name_separator)
            val original = dashboard.pendingPackIds.map { shortBookName(it, dashboard) }.joinToString(separator)
            val remaining = pluralStringResource(R.plurals.queue_left, dashboard.pendingCount, original, dashboard.pendingCount)
            val next = dashboard.selectedPackIds.filter { id ->
                dashboard.packs.any { it.id == id && it.learned < it.total }
            }.map { shortBookName(it, dashboard) }
            Notice(if (next.isEmpty()) stringResource(R.string.plan_cleared, remaining)
                else stringResource(R.string.plan_changed, remaining, next.joinToString(separator)))
        }
        val due = dashboard.dueCount
        val reviewed = activity?.reviews ?: 0
        Tile(inset = 0.dp, gap = 0.dp) {
            ActionRow(
                title = stringResource(R.string.review_title),
                onClick = { onAction(TodayAction.Review) }, modifier = request(TodayAction.Review),
                icon = Glyph.Review, warm = true,
                detail = when {
                    due > 0 -> pluralStringResource(R.plurals.reviews_due, due, due)
                    reviewed > 0 -> stringResource(R.string.now_reviewed, reviewed)
                    else -> stringResource(R.string.no_reviews_due)
                },
                enabled = due > 0 && !state.busy,
            )
            if (activity != null) {
                Line()
                ActionRow(stringResource(R.string.practice), { onAction(TodayAction.Practice) }, request(TodayAction.Practice),
                    icon = Glyph.Pen, value = numberOfWords(minOf(activity.total, 20)))
            }
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            val first = dashboard.packs.firstOrNull { it.id == dashboard.selectedPackIds.firstOrNull() }
            val detail = when (books.size) {
                0 -> stringResource(R.string.today_none)
                1 -> books[0] + if (first == null) "" else " · " + first.learned + "/" + first.total
                else -> books.joinToString(stringResource(R.string.book_name_separator))
            }
            ActionRow(stringResource(R.string.today_books), { onAction(TodayAction.Books) },
                request(TodayAction.Books), detail = detail, icon = Glyph.Books, enabled = !state.busy)
            Line()
            ActionRow(stringResource(R.string.today_goal), { onAction(TodayAction.Goal) },
                request(TodayAction.Goal), icon = Glyph.Goal, enabled = !state.busy,
                value = numberOfWords(dashboard.dailyLimit))
        }
        val article = remember(dashboard.day, dashboard.todayIds) {
            io.github.oungy.wordnest.domain.reading.recommendReading(dashboard.day, dashboard.todayIds)
        }
        Tile(inset = 0.dp) {
            ActionRow(stringResource(R.string.today_reading), { onAction(TodayAction.Reading) },
                request(TodayAction.Reading), icon = Glyph.Read, detail = article.article.title + "  ·  " + article.article.level,
                enabled = canRead)
        }
        Week(dashboard)
    }
}

@Composable
private fun numberOfWords(n: Int) = pluralStringResource(R.plurals.library_word_count, n, n)

@Composable
private fun Week(dashboard: StudyDashboard) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MaterialTheme.colorScheme
    val maximum = dashboard.activity.maxOfOrNull { it.total } ?: 1
    Tile {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.history_week), style = MaterialTheme.typography.titleMedium)
            Caption(stringResource(R.string.week_total, dashboard.activity.sumOf { it.total }))
        }
        Row(Modifier.fillMaxWidth()) {
            for (i in 6 downTo 0) {
                val date = dashboard.day.minusDays(i.toLong())
                val count = dashboard.activity.firstOrNull { it.day == date.toEpochDay() }?.total ?: 0
                val summary = stringResource(R.string.activity_label, date.toString(), count)
                Column(
                    Modifier.weight(1f).clearAndSetSemantics { contentDescription = summary },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.height(34.dp), contentAlignment = Alignment.BottomCenter) {
                        Box(Modifier.width(13.dp).height((5f + 29f * count / maximum).dp)
                            .background(when {
                                count == 0 -> colors.surfaceVariant
                                i == 0 -> colors.primary
                                else -> colors.primary.copy(alpha = .6f)
                            }, CircleShape))
                    }
                    Text(date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (i == 0) colors.primary else colors.onSurfaceVariant,
                        fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }
        if (dashboard.activity.isEmpty()) Caption(stringResource(R.string.activity_empty))
    }
}

@Composable
internal fun StudyStatus(error: StudyError?) {
    val resource = when (error) {
        StudyError.Load -> R.string.study_load_error
        StudyError.Save -> R.string.study_save_error
        StudyError.DayChanged -> R.string.study_day_changed
        null -> return
    }
    Notice(stringResource(resource), error != StudyError.DayChanged)
}

@Composable
internal fun bookOptions(dashboard: StudyDashboard): List<SelectionOption> {
    val descriptions = listOf(R.string.level_a1, R.string.level_a2, R.string.level_b1,
        R.string.level_b2, R.string.level_c1, R.string.level_c2)
    val ids = (listOf(CampusPackId) + atlasSizes.keys + dashboard.packs.map { it.id }).distinct()
    return ids.map { id ->
        val pack = dashboard.packs.firstOrNull { it.id == id }
        SelectionOption(
            id, packTitle(id, dashboard),
            description = when {
                id in atlasSizes -> stringResource(descriptions[atlasSizes.keys.indexOf(id)])
                id in packLabels -> stringResource(packLabels.getValue(id).description)
                else -> stringResource(R.string.book_personal, pack?.contentVersion ?: 1)
            },
            progress = if (pack != null) stringResource(R.string.words_learned, pack.learned, pack.total)
                else stringResource(R.string.book_available, atlasSizes.getValue(id)),
        )
    }
}

@Composable
private fun shortBookName(id: String, dashboard: StudyDashboard) =
    if (id in atlasSizes) id.substringAfter('-') else packTitle(id, dashboard)

@Composable
internal fun packTitle(id: String, dashboard: StudyDashboard): String = when {
    id in packLabels -> stringResource(packLabels.getValue(id).title)
    id in atlasSizes -> stringResource(R.string.book_level, id.substringAfter('-'))
    else -> dashboard.packs.firstOrNull { it.id == id }?.title ?: id
}
