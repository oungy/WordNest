package io.github.oungy.wordnest.ui.library

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.domain.chat.ContextSelection
import io.github.oungy.wordnest.domain.chat.wordContext
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.*
import io.github.oungy.wordnest.ui.theme.LocalGlass
import kotlinx.coroutines.CancellationException

@Composable
internal fun DefinitionSheet(
    study: StudyViewModel, query: String, target: StudyWord? = null, atlasOnly: Boolean = false,
    dismiss: () -> Unit, ask: (ContextSelection) -> Unit,
) {
    val studyState by study.state.collectAsStateWithLifecycle()
    val tutor by study.tutor.state.collectAsStateWithLifecycle()
    var failed by remember(query) { mutableStateOf(false) }
    val rows by produceState<List<StudyWord>?>(null, query, target) {
        try {
            value = if (target == null) study.dictionary.lookup(query, atlasOnly) else listOf(target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
    }
    var selected by rememberSaveable(query) { mutableIntStateOf(0) }
    val word = rows?.getOrNull(selected)
    WordNestSheet(query, LocalGlass.current, dismiss) {
        when {
            failed -> StudyStatus(StudyError.Load)
            rows == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            word == null -> {
                val speech = rememberOfflinePronunciation()
                SpeakButton(query, SpeechPart.Word, speech)
                PronunciationNotice(speech)
                Caption(stringResource(R.string.lookup_none))
            }
            else -> {
                if (!query.equals(word.spelling, ignoreCase = true)) {
                    Caption(stringResource(R.string.lookup_form, word.spelling))
                }
                if (rows.orEmpty().size > 1) {
                    rows.orEmpty().forEachIndexed { index, entry ->
                        ChoiceRow(entry.partOfSpeech + "  " + entry.definitionForLocale(),
                            selected = index == selected, onSelect = { selected = index })
                    }
                }
                key(word.id) {
                    val saved by remember { study.database.libraryDao().isSaved(word.id) }
                        .collectAsStateWithLifecycle(initialValue = null)
                    val atlas = word.id.startsWith("atlas-")
                    if (atlas) Caption(stringResource(R.string.book_atlas))
                    DictionaryCard(word)
                    StudyStatus(studyState.error)
                    StudyButton(stringResource(when {
                        saved == true -> R.string.library_unsave
                        atlas && target == null -> R.string.lookup_favorite
                        else -> R.string.library_save_word
                    }), { study.saveWord(word, saved != true) }, Modifier.fillMaxWidth(),
                        enabled = saved != null && !studyState.busy, icon = Glyph.Heart)
                }
            }
        }
        if (!failed && rows != null) {
            StudyButton(stringResource(if (tutor.busy) R.string.ai_in_progress else R.string.ask_word), {
                ask(if (word == null) ContextSelection(query, query) else wordContext(listOf(word)))
            }, Modifier.fillMaxWidth(), enabled = !tutor.busy, primary = false, icon = Glyph.Ai)
        }
    }
}
