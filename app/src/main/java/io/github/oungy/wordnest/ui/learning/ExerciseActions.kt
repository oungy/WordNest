package io.github.oungy.wordnest.ui.learning

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.data.local.study.StudyMode
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.ControlShape

@Composable
internal fun ExerciseActions(
    revealed: Boolean, review: Boolean, compact: Boolean, busy: Boolean, asking: Boolean,
    mainFocus: FocusRequester, askFocus: FocusRequester,
    reveal: () -> Unit, rate: (Rating) -> Unit, ask: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val askEnabled = revealed && !busy && !asking
    val askLabel = stringResource(if (asking) R.string.ai_in_progress else R.string.ask_word)
    val target = Modifier.focusRequester(mainFocus)
    val askTarget = Modifier.focusRequester(askFocus).focusProperties { canFocus = askEnabled }
    HorizontalDivider(color = colors.outlineVariant)
    Column(
        Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 12.dp, bottom = if (compact) 4.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!revealed) {
                StudyButton(stringResource(R.string.reveal_definition), reveal, target.weight(1f), enabled = !busy)
            } else {
                for (rating in Rating.entries) {
                    val label = stringResource(when (rating) {
                        Rating.Forgot -> if (review) R.string.rating_forgot else R.string.rating_unknown
                        Rating.Unsure -> R.string.rating_unsure
                        Rating.Remembered -> R.string.rating_remembered
                    })
                    StudyButton(
                        label, { rate(rating) },
                        Modifier.weight(1f).fillMaxHeight().then(if (rating == Rating.Forgot) target else Modifier),
                        enabled = !busy, primary = rating == Rating.Remembered, compact = true,
                    )
                }
            }
            if (compact) {
                SymbolButton(Glyph.Ai, askLabel, ask, askTarget, enabled = askEnabled)
            }
        }
        if (!compact) {
            val source = remember { MutableInteractionSource() }
            val focused by source.collectIsFocusedAsState()
            TextButton(
                onClick = ask,
                modifier = askTarget.fillMaxWidth().heightIn(min = 48.dp),
                enabled = askEnabled,
                shape = ControlShape,
                border = if (focused) BorderStroke(2.dp, colors.primary) else null,
                interactionSource = source,
                colors = ButtonDefaults.textButtonColors(disabledContentColor = colors.onSurfaceVariant),
            ) {
                Mark(Glyph.Ai, 19.dp)
                Spacer(Modifier.width(8.dp))
                Text(askLabel, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun ExerciseSummary(
    modifier: Modifier, session: ExerciseSession, dashboard: StudyDashboard, busy: Boolean,
    error: StudyError?, onBack: () -> Unit, onChooseBooks: () -> Unit, start: (StudyMode) -> Unit,
) {
    val first = remember { FocusRequester() }
    val input = LocalInputModeManager.current
    val review = session.mode == StudyMode.Review
    val tight = tightLayout()
    val canContinue = session.offerBreak && dashboard.canLearn
    val noBooks = dashboard.selectedPackIds.isEmpty()
    val completed = dashboard.newCompleted
    val title = when {
        review -> stringResource(R.string.end_review)
        canContinue -> pluralStringResource(R.plurals.break_message, completed, completed)
        noBooks -> stringResource(R.string.no_study_books)
        else -> stringResource(R.string.selected_books_complete)
    }
    LaunchedEffect(busy) {
        if (!busy && input.inputMode == InputMode.Keyboard) first.requestFocus()
    }
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(if (tight) 12.dp else 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        StudyStatus(error)
        Tile(inset = if (tight) 16.dp else 22.dp, gap = if (tight) 10.dp else 14.dp) {
            Mark(Glyph.Check, if (tight) 28.dp else 36.dp, MaterialTheme.colorScheme.primary)
            Text(title, style = if (tight) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
            if (!canContinue) {
                Caption(if (review) stringResource(R.string.now_reviewed, dashboard.reviewedToday)
                    else stringResource(R.string.saved_today, completed))
            }
            val main = Modifier.fillMaxWidth().focusRequester(first)
            when {
                review -> StudyButton(stringResource(R.string.back_to_today), onBack, main)
                canContinue -> {
                    StudyButton(stringResource(R.string.continue_study), { start(StudyMode.New) }, main,
                        enabled = !busy, icon = if (tight) null else Glyph.Arrow)
                    StudyButton(stringResource(R.string.rest_now), onBack, Modifier.fillMaxWidth(), primary = false)
                }
                else -> {
                    StudyButton(stringResource(if (noBooks) R.string.choose_book else R.string.select_another),
                        onChooseBooks, main, enabled = !busy, icon = Glyph.Books)
                    if (dashboard.dueCount > 0) {
                        StudyButton(stringResource(R.string.review_title), { start(StudyMode.Review) },
                            Modifier.fillMaxWidth(), enabled = !busy, primary = false, icon = Glyph.Review)
                    }
                    StudyButton(stringResource(R.string.back_to_today), onBack, Modifier.fillMaxWidth(), primary = false)
                }
            }
        }
    }
}
