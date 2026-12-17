package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.*
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.library.StudyBookPicker
import io.github.oungy.wordnest.ui.library.definitionForLocale
import io.github.oungy.wordnest.ui.theme.ControlShape
import java.time.LocalDate
import kotlinx.coroutines.delay

// Reading and chat keep their drafts while a first-time user installs a book.
// Only replace the picker when no words are available, never for a filtered miss.
@Composable
internal fun WordPicker(
    study: StudyViewModel, initial: List<StudyWord>, onDismiss: () -> Unit, accept: (List<StudyWord>) -> Unit,
) {
    val state by study.state.collectAsStateWithLifecycle()
    val dashboard = state.dashboard
    var choosingBooks by rememberSaveable { mutableStateOf(false) }
    if (choosingBooks && dashboard != null) {
        StudyBookPicker(dashboard, !state.busy, { choosingBooks = false }, study::selectPacks, state.error)
        LaunchedEffect(dashboard.packs) {
            if (dashboard.packs.isNotEmpty()) choosingBooks = false
        }
    } else {
        WordPicker(study.database, initial, onDismiss, dashboard?.day ?: LocalDate.now(),
            onChooseBook = if (dashboard != null && dashboard.packs.isEmpty()) {
                { choosingBooks = true }
            } else null, accept = accept)
    }
}

@Composable
internal fun WordPicker(
    database: StudyDatabase, initial: List<StudyWord>, onDismiss: () -> Unit,
    today: LocalDate = LocalDate.now(), onChooseBook: (() -> Unit)? = null, accept: (List<StudyWord>) -> Unit,
) {
    val dao = database.libraryDao()
    val keyboard = LocalSoftwareKeyboardController.current
    var query by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("*") }
    var selected by rememberSaveable { mutableStateOf<List<String>>(initial.map { it.id }) }
    var notebooks by remember { mutableStateOf(emptyList<Notebook>()) }
    // Refresh only the dated filter. Chosen IDs belong to the user's draft, even across midnight.
    val filterDay = if (source == "today") today.toEpochDay() else 0L
    var limit by remember(query, source, filterDay) { mutableIntStateOf(60) }
    var failed by remember { mutableStateOf(false) }
    var emptyLibrary by remember(dao) { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(dao) { notebooks = dao.notebooks() }
    val selection by produceState<List<StudyWord>>(initial, selected) {
        val indexed = database.studyDao().wordsById(selected).associateBy { it.id }
        value = selected.mapNotNull { indexed[it] }
    }
    val visible by produceState<List<StudyWord>?>(null, query, source, limit, filterDay) {
        if (limit == 60) {
            if (query.isNotBlank()) delay(120)
            list.requestScrollToItem(0)
        }
        try {
            val rows = dao.pick(source, query.trim(), filterDay, limit + 1)
            emptyLibrary = rows.isEmpty() && (source == "*" && query.isBlank() || !dao.hasPickableWords())
            value = rows
            failed = false
        } catch (_: android.database.SQLException) { failed = true }
    }
    if (emptyLibrary && !failed && selected.isEmpty()) {
        WordNestPicker(stringResource(R.string.new_target), onDismiss, actions = {
            StudyButton(
                stringResource(if (onChooseBook == null) R.string.go_back else R.string.choose_book),
                onChooseBook ?: onDismiss, Modifier.fillMaxWidth(),
            )
        }) {
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                item { Caption(stringResource(R.string.empty_word_library), Modifier.padding(vertical = 16.dp)) }
            }
        }
        return
    }
    val sources = linkedMapOf(
        "*" to stringResource(R.string.library_all),
        "today" to stringResource(R.string.source_today),
        "saved" to stringResource(R.string.library_saved),
    )
    for (book in notebooks) sources[book.id] = book.name
    WordNestPicker(stringResource(R.string.new_target), onDismiss, actions = {
        StudyButton(
            stringResource(R.string.pick_show, selected.size),
            { keyboard?.hide(); accept(selection) }, Modifier.fillMaxWidth(), icon = Glyph.Check,
            enabled = selected.isNotEmpty() && selection.map { it.id } == selected,
        )
    }) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item(key = "word-controls") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sources.keys.toList(), key = { it }) { id ->
                            FilterChip(source == id, { source = id }, { Text(sources.getValue(id)) },
                                shape = ControlShape, modifier = Modifier.heightIn(min = 48.dp),
                                leadingIcon = if (source == id) { { Mark(Glyph.Check, 16.dp) } } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer))
                        }
                    }
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(96) }, singleLine = true, shape = ControlShape,
                        label = { FieldLabel(stringResource(R.string.library_search_words), stringResource(R.string.short_search)) }, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    )
                    if (selection.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(selection, key = { it.id }) { word ->
                                InputChip(true, { selected = selected - word.id }, { Text(word.spelling) },
                                    modifier = Modifier.heightIn(min = 48.dp), shape = ControlShape,
                                    trailingIcon = { Mark(Glyph.Close, 14.dp) },
                                    colors = InputChipDefaults.inputChipColors(selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedTrailingIconColor = MaterialTheme.colorScheme.primary))
                            }
                        }
                    }
                    if (failed) Notice(stringResource(R.string.study_load_error), true)
                }
            }
            val rows = visible
            if (rows == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (rows.isEmpty()) item { Caption(stringResource(R.string.empty_source)) }
            items(rows.orEmpty().take(limit), key = { "word/" + it.id }) { word ->
                val active = word.id in selected
                ChoiceRow(word.spelling, active, {
                    selected = if (active) selected - word.id else selected + word.id
                }, description = word.definitionForLocale(), multiple = true, enabled = active || selected.size < 12)
            }
            if (rows != null && rows.size > limit) item {
                StudyButton(stringResource(R.string.pick_more), { limit += 60 }, Modifier.fillMaxWidth(), primary = false)
            }
        }
    }
}
