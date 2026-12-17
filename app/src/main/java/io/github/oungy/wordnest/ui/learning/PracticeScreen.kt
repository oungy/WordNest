package io.github.oungy.wordnest.ui.learning

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.library.definitionForLocale
import io.github.oungy.wordnest.ui.theme.ControlShape
import java.time.LocalDate

@Composable
internal fun PracticeScreen(modifier: Modifier, study: StudyViewModel, close: () -> Unit) {
    val day = rememberSaveable { LocalDate.now().toEpochDay() }
    var list by remember { mutableStateOf<List<StudyWord>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(day) {
        try { list = study.database.studyDao().practiceWords(day) }
        catch (_: android.database.SQLException) { failed = true }
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var guess by rememberSaveable(index) { mutableStateOf("") }
    var checked by rememberSaveable(index) { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        PageTitle(stringResource(R.string.practice), back = close)
        val words = list
        when {
            failed -> StudyStatus(StudyError.Load)
            words == null -> Caption(stringResource(R.string.study_loading))
            words.isEmpty() -> Caption(stringResource(R.string.practice_none))
            index >= words.size -> {
                Tile {
                    Text(stringResource(R.string.practice_finished), style = MaterialTheme.typography.headlineSmall)
                    Caption(stringResource(R.string.practice_score, score, words.size))
                    StudyButton(stringResource(R.string.try_another), { index = 0; score = 0 }, Modifier.fillMaxWidth())
                    StudyButton(stringResource(R.string.back_to_today), close, Modifier.fillMaxWidth(), primary = false)
                }
            }
            else -> {
                val word = words[index]
                val correct = guess.trim().equals(word.spelling, ignoreCase = true)
                fun check() {
                    if (checked || guess.isBlank()) return
                    keyboard?.hide()
                    if (correct) score++
                    checked = true
                }
                Caption(stringResource(R.string.practice_hint))
                Tile {
                    Caption((index + 1).toString() + " / " + words.size)
                    Text(word.definitionForLocale(), style = MaterialTheme.typography.headlineSmall)
                    if (word.partOfSpeech.isNotBlank()) Caption(word.partOfSpeech)
                    OutlinedTextField(
                        value = guess, onValueChange = { guess = it.take(128) },
                        modifier = Modifier.fillMaxWidth(), readOnly = checked, singleLine = true,
                        label = { FieldLabel(stringResource(R.string.practice_input)) }, shape = ControlShape,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { check() }),
                    )
                    if (checked) {
                        Notice(if (correct) stringResource(R.string.practice_right)
                            else stringResource(R.string.practice_wrong, word.spelling), !correct)
                        if (word.example.isNotBlank()) Text(highlightExampleWord(word.example, word.spelling))
                        StudyButton(stringResource(if (index + 1 == words.size) R.string.practice_done else R.string.practice_next),
                            { index++ }, Modifier.fillMaxWidth())
                    } else StudyButton(stringResource(R.string.practice_check), ::check, Modifier.fillMaxWidth(),
                        enabled = guess.isNotBlank())
                }
            }
        }
    }
}
