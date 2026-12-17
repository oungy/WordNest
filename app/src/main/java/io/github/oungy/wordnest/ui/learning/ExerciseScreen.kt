package io.github.oungy.wordnest.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.*
import io.github.oungy.wordnest.domain.Rating
import io.github.oungy.wordnest.domain.reading.targetPattern
import io.github.oungy.wordnest.domain.reviewInterval
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.library.Usage
import io.github.oungy.wordnest.ui.library.definitionForLocale
import io.github.oungy.wordnest.ui.theme.LocalOptions

@Composable
internal fun ExerciseScreen(
    modifier: Modifier,
    session: ExerciseSession,
    word: StudyWord?,
    interval: Int?,
    completed: Int,
    total: Int,
    busy: Boolean,
    error: StudyError?,
    speech: OfflinePronunciation?,
    study: StudyViewModel,
    onBack: () -> Unit,
    onAsk: (StudyWord) -> Unit,
) {
    val tutor by study.tutor.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val inputMode = LocalInputModeManager.current
    val actionFocus = remember { FocusRequester() }
    val ratingFocus = remember { FocusRequester() }
    var revealed by rememberSaveable { mutableStateOf(false) }
    var played by rememberSaveable { mutableStateOf(false) }
    val autoSpeak = LocalOptions.current.autoSpeak
    val review = session.mode == StudyMode.Review
    DisposableEffect(speech) { onDispose { speech?.stop() } }
    LaunchedEffect(autoSpeak, speech?.status) {
        if (!played && autoSpeak && word != null && speech?.status == PronunciationStatus.Ready) {
            played = true
            speech.play(word.spelling, SpeechPart.Word)
        }
    }
    LaunchedEffect(revealed, busy) {
        if (!busy && inputMode.inputMode == InputMode.Keyboard) {
            (if (revealed && word != null) ratingFocus else actionFocus).requestFocus()
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        if (word == null) {
            Tile {
                Mark(Glyph.Check, 38.dp, colors.primary)
                Text(stringResource(if (review) R.string.end_review else R.string.end_new),
                    style = MaterialTheme.typography.headlineMedium)
                Caption(stringResource(R.string.study_saved) + " · " + completed + " / " + total)
                StudyButton(stringResource(R.string.back_to_today), onBack,
                    Modifier.fillMaxWidth().focusRequester(actionFocus))
            }
            return@Column
        }
        val saved by remember(word.id) { study.database.libraryDao().isSaved(word.id) }
            .collectAsStateWithLifecycle(initialValue = false)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SymbolButton(Glyph.Back, stringResource(R.string.go_back), onBack)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(if (review) R.string.review_title else R.string.new_study_title),
                    style = MaterialTheme.typography.titleMedium)
                Caption(stringResource(R.string.words_recorded, completed, total))
            }
            SymbolButton(Glyph.Heart, stringResource(if (saved) R.string.library_unsave else R.string.library_save_word),
                { study.saveWord(word.id, !saved) }, enabled = !busy, selected = saved)
        }
        LinearProgressIndicator(
            progress = { if (total <= 0) 0f else (completed.toFloat() / total).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(), trackColor = colors.surfaceVariant,
        )
        StudyStatus(error)
        WordCard(word, revealed, busy, speech)
        if (!revealed) {
            StudyButton(stringResource(R.string.reveal_definition), { revealed = true },
                Modifier.fillMaxWidth().focusRequester(actionFocus), enabled = !busy)
        } else {
            Caption(stringResource(R.string.rate_prompt))
            val stacked = with(LocalDensity.current) {
                fontScale > 1.3f || LocalWindowInfo.current.containerSize.width.toDp() < 350.dp
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Rating.entries.forEach { rating ->
                    val first = rating == Rating.Forgot
                    val last = rating == Rating.Remembered
                    val label = stringResource(when (rating) {
                        Rating.Forgot -> R.string.rating_forgot
                        Rating.Unsure -> R.string.rating_unsure
                        Rating.Remembered -> R.string.rating_remembered
                    })
                    val delay = stringResource(R.string.days_later, reviewInterval(rating, interval))
                    StudyButton(if (stacked) "$label  ·  $delay" else "$label\n$delay",
                        { speech?.stop(); study.rate(word.id, rating) },
                        (if (stacked) Modifier.fillMaxWidth() else Modifier.weight(1f))
                            .then(if (first) Modifier.focusRequester(ratingFocus) else Modifier),
                        enabled = !busy, primary = last, destructive = first)
                }
            }
            StudyButton(stringResource(if (tutor.busy) R.string.ai_in_progress else R.string.ask_word), { onAsk(word) },
                Modifier.fillMaxWidth(), enabled = !busy && !tutor.busy, primary = false, icon = Glyph.Ai)
            if (word.phrases.isNotBlank() || word.tip.isNotBlank() || word.reference.isNotEmpty()) {
                Tile { Usage(word, speech) }
            }
        }
    }
}

@Composable
private fun WordCard(word: StudyWord, revealed: Boolean, busy: Boolean, speech: OfflinePronunciation?) {
    val colors = MaterialTheme.colorScheme
    val chinese = LocalConfiguration.current.locales[0]?.language == "zh"
    val hasExample = word.example.isNotBlank()
    var hint by rememberSaveable { mutableStateOf(false) }
    Tile(inset = 22.dp, gap = 14.dp) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text(word.spelling, style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Serif,
                fontSize = if (word.spelling.length > 11) 30.sp else 40.sp, lineHeight = 48.sp,
                letterSpacing = (-0.5).sp), textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
            val phonetics = if (word.uk.isEmpty()) "" else stringResource(R.string.uk_us, word.uk, word.us)
            if (phonetics.isNotEmpty()) Caption(phonetics)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                if (word.partOfSpeech.isNotBlank()) Caption(word.partOfSpeech)
                SpeakButton(word.spelling, SpeechPart.Word, speech, busy)
            }
            PronunciationNotice(speech)
        }
        HorizontalDivider(color = colors.outlineVariant)
        if (revealed) {
            Text(word.definitionForLocale(), style = MaterialTheme.typography.titleLarge, color = colors.primary)
            if (chinese && word.definition != word.chineseDefinition) Caption(word.definition)
        } else {
            Text(stringResource(R.string.recall_prompt), Modifier.fillMaxWidth(), color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            if (hasExample) {
                StudyButton(stringResource(if (hint) R.string.hide_example_hint else R.string.show_example_hint),
                    { if (hint && speech?.playing == SpeechPart.Example) speech.stop(); hint = !hint },
                    Modifier.fillMaxWidth(), enabled = !busy, primary = false, icon = Glyph.Read)
            }
        }
        if (hasExample && (revealed || hint)) {
            Text(remember(word) { highlightExampleWord(word.example, word.spelling) },
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif, fontSize = 18.sp, lineHeight = 28.sp))
            if (revealed && chinese && word.chineseExample.isNotBlank()) Caption(word.chineseExample)
            SpeakButton(word.example, SpeechPart.Example, speech, busy)
        }
    }
}

@Composable
internal fun PronunciationNotice(speech: OfflinePronunciation?) {
    val message = when {
        speech == null || speech.status == PronunciationStatus.Preparing -> R.string.pronunciation_loading
        speech.status == PronunciationStatus.Incompatible -> R.string.pronunciation_incompatible
        speech.status == PronunciationStatus.Unavailable -> R.string.pronunciation_unavailable
        speech.playbackFailed -> R.string.pronunciation_failed
        else -> return
    }
    Caption(stringResource(message), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
internal fun SpeakButton(text: String, part: SpeechPart, speech: OfflinePronunciation?, busy: Boolean = false) {
    val playing = speech?.playing == part
    val label = stringResource(when {
        playing -> R.string.stop
        part == SpeechPart.Word -> R.string.play_word
        part == SpeechPart.Article -> R.string.play_article
        else -> R.string.play_example
    })
    val state = stringResource(R.string.pronunciation_playing)
    TextButton(
        onClick = { if (playing) speech?.stop() else speech?.play(text, part) },
        modifier = Modifier.heightIn(min = 48.dp).semantics { if (playing) stateDescription = state },
        shape = CircleShape,
        enabled = !busy && speech?.status == PronunciationStatus.Ready,
        colors = ButtonDefaults.textButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
    ) {
        Mark(if (playing) Glyph.Stop else Glyph.Speaker, 18.dp)
        Spacer(Modifier.width(7.dp))
        Text(label, style = MaterialTheme.typography.titleSmall)
    }
}

internal fun highlightExampleWord(example: String, spelling: String): AnnotatedString {
    if (spelling.isBlank()) return AnnotatedString(example)
    return buildAnnotatedString {
        append(example)
        for (match in targetPattern(spelling).findAll(example)) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), match.range.first, match.range.last + 1)
        }
    }
}
