package io.github.oungy.wordnest.ui.learning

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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.ui.library.rememberBooks
import io.github.oungy.wordnest.ui.library.CurrentBooks
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.library.BookFan
import io.github.oungy.wordnest.ui.library.StudyBook
import io.github.oungy.wordnest.ui.theme.LocalOptions
import io.github.oungy.wordnest.ui.theme.PanelShape
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle

internal enum class TodayAction { Appearance, Books, Goal, Learn, Review, Practice, Reading }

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
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle(stringResource(R.string.today), subtitle = dashboard?.day?.format(format)) {
            SymbolButton(Glyph.Settings, stringResource(R.string.settings), { onAction(TodayAction.Appearance) },
                request(TodayAction.Appearance))
        }
        StudyStatus(state.error)
        if (dashboard == null) {
            if (state.error == null) Caption(stringResource(R.string.study_loading))
            else StudyButton(stringResource(R.string.try_again), onReload, enabled = !state.busy)
            return@Column
        }
        val catalog = rememberBooks(dashboard).associateBy { it.id }
        val books = dashboard.selectedPackIds.mapNotNull { catalog[it] }
        fun shortBookName(id: String) = catalog[id]?.let { it.level ?: it.title }.orEmpty()
        val activity = dashboard.todayActivity
        LearnPanel(dashboard, catalog.values, books.isEmpty(), request(TodayAction.Learn), !state.busy) {
            onAction(TodayAction.Learn)
        }
        if (dashboard.waitingForBookChange) {
            val separator = stringResource(R.string.book_name_separator)
            val original = dashboard.pendingPackIds.map { shortBookName(it) }.joinToString(separator)
            val remaining = pluralStringResource(R.plurals.queue_left, dashboard.pendingCount, original, dashboard.pendingCount)
            val next = dashboard.followingPackIds.map { shortBookName(it) }
            Notice(if (next.isEmpty()) stringResource(R.string.plan_cleared, remaining)
                else stringResource(R.string.plan_changed, remaining, next.joinToString(separator)))
        }
        val due = dashboard.dueCount
        val reviewed = dashboard.reviewedToday
        Tile(inset = 0.dp, gap = 0.dp) {
            ActionRow(
                title = stringResource(R.string.review_title),
                onClick = { onAction(TodayAction.Review) }, modifier = request(TodayAction.Review),
                icon = Glyph.Review,
                detail = when {
                    due > 0 -> pluralStringResource(R.plurals.reviews_due, due, due)
                    reviewed > 0 -> stringResource(R.string.now_reviewed, reviewed)
                    else -> stringResource(R.string.no_reviews_due)
                },
                enabled = due > 0 && !state.busy,
            )
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            CurrentBooks(books, request(TodayAction.Books), !state.busy) { onAction(TodayAction.Books) }
            Line()
            ActionRow(stringResource(R.string.today_goal), { onAction(TodayAction.Goal) },
                request(TodayAction.Goal), icon = Glyph.Goal, enabled = !state.busy,
                value = numberOfWords(dashboard.dailyLimit))
        }
        val article = remember(dashboard.day, dashboard.todayIds) {
            io.github.oungy.wordnest.domain.reading.recommendReading(dashboard.day, dashboard.todayIds)
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            if (activity != null) {
                ActionRow(stringResource(R.string.practice), { onAction(TodayAction.Practice) }, request(TodayAction.Practice),
                    icon = Glyph.Pen, value = numberOfWords(minOf(activity.total, 20)))
                Line()
            }
            ActionRow(stringResource(R.string.today_reading), { onAction(TodayAction.Reading) },
                request(TodayAction.Reading), icon = Glyph.Read, detail = article.article.title + "  ·  " + article.article.level,
                enabled = canRead)
        }
        Week(dashboard)
    }
}

@Composable
private fun LearnPanel(
    dashboard: StudyDashboard, catalog: Collection<StudyBook>, noBooks: Boolean,
    modifier: Modifier, enabled: Boolean, start: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val empty = !dashboard.canLearn && noBooks
    val learned = dashboard.newCompleted
    val goal = dashboard.dailyLimit
    val first = empty && learned == 0
    val large = LocalDensity.current.fontScale > 1.35f
    val lake = LocalOptions.current.landscape
    val inset = if (tightLayout()) 16.dp else 20.dp
    Column(Modifier.fillMaxWidth().clip(PanelShape).background(colors.surfaceContainer)) {
        Box(Modifier.fillMaxWidth()) {
            if (lake) {
                LakeArt(Modifier.align(Alignment.TopEnd).width(260.dp).height(130.dp))
            }
            Row(Modifier.fillMaxWidth().padding(start = inset, top = inset, end = inset, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(stringResource(R.string.new_study_title), style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface, modifier = Modifier.semantics { heading() })
                    when {
                        first -> Text(stringResource(R.string.choose_first),
                            style = MaterialTheme.typography.headlineSmall)
                        learned > goal -> Text(stringResource(R.string.goal_extra, learned, learned - goal),
                            style = MaterialTheme.typography.headlineSmall)
                        else -> FlowRow(itemVerticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(learned.toString(), fontSize = 48.sp, lineHeight = 54.sp,
                                fontWeight = FontWeight.SemiBold, letterSpacing = (-1.4).sp)
                            Text("/  $goal", style = MaterialTheme.typography.headlineSmall,
                                color = colors.onSurfaceVariant)
                            if (learned == goal) Text(stringResource(R.string.goal_achieved),
                                style = MaterialTheme.typography.titleMedium, color = colors.primary)
                        }
                    }
                }
                when {
                    lake -> Spacer(Modifier.width(if (large) 78.dp else 100.dp))
                    first && !large -> BookFan(catalog.filter { it.college })
                }
            }
        }
        Column(Modifier.padding(start = inset, end = inset, bottom = inset),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (!first) {
                LinearProgressIndicator(
                    progress = { (learned.toFloat() / goal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = colors.primary, trackColor = colors.outlineVariant,
                    gapSize = 0.dp, drawStopIndicator = {},
                )
                if (!dashboard.canLearn) {
                    Caption(stringResource(if (empty) R.string.no_study_books else R.string.selected_books_complete))
                }
            }
            StudyButton(
                stringResource(when {
                    empty -> R.string.choose_book
                    !dashboard.canLearn -> R.string.select_another
                    learned > 0 -> R.string.continue_study
                    else -> R.string.start_study
                }),
                start, modifier.fillMaxWidth(), enabled = enabled,
                icon = if (dashboard.canLearn) Glyph.Arrow else Glyph.Books,
            )
        }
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
