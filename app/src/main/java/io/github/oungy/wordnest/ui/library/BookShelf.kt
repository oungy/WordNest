package io.github.oungy.wordnest.ui.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.*
import io.github.oungy.wordnest.data.wordpacks.atlasSizes
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.*
import io.github.oungy.wordnest.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class PackFilter(val label: Int) {
    All(R.string.pack_filter_all), New(R.string.pack_filter_new), Learned(R.string.library_learned),
}

@Composable
private fun entries(count: Int) = pluralStringResource(R.plurals.pack_count, count, count)

@Composable
internal fun BookShelf(
    modifier: Modifier, dashboard: StudyDashboard, scroll: LazyListState, filter: ShelfFilter,
    focus: @Composable (String) -> Modifier, back: () -> Unit, onImport: () -> Unit, open: (String) -> Unit,
) {
    val books = rememberBooks(dashboard)
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        PageTitle(stringResource(R.string.browse_books), back = back, maxLines = 2) {
            SymbolButton(Glyph.Download, stringResource(R.string.import_book), onImport)
        }
        Spacer(Modifier.height(8.dp))
        BookCollection(books, filter, scroll, Modifier.weight(1f), focus = focus, open = open)
    }
}

@Composable
internal fun BookBrowser(
    modifier: Modifier, id: String, state: StudyUiState, dashboard: StudyDashboard, study: StudyViewModel,
    dictionary: List<LibraryWord>, scroll: LazyListState, focus: @Composable (String) -> Modifier,
    query: String, changeQuery: (String) -> Unit, filter: PackFilter, changeFilter: (PackFilter) -> Unit,
    back: () -> Unit, manage: () -> Unit, openWord: (String) -> Unit,
) {
    val book = rememberBooks(dashboard).firstOrNull { it.id == id }
    if (book == null) {
        LaunchedEffect(id) { back() }
        return
    }
    val title = book.label
    val installed = dashboard.packs.firstOrNull { it.id == id }
    val active = id in dashboard.selectedPackIds
    val chinese = LocalConfiguration.current.locales[0]?.language == "zh"
    val keyboard = LocalSoftwareKeyboardController.current
    var showSource by rememberSaveable { mutableStateOf(false) }
    val sourceFocus = remember { FocusRequester() }
    RestoreSheetFocus(showSource, sourceFocus)
    val assets = LocalContext.current.assets
    var failed by remember(id, installed) { mutableStateOf(false) }
    val sample by produceState<List<StudyWord>>(emptyList(), installed, id) {
        if (installed != null || id !in atlasSizes) return@produceState
        try {
            value = withContext(Dispatchers.IO) { readLevel(assets, id, 3) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
    }
    val all by produceState<List<LibraryWord>?>(null, installed, dictionary, id) {
        if (installed == null) return@produceState
        try {
            val ids = study.database.studyDao().packWordIds(id)
            value = withContext(Dispatchers.Default) {
                val indexed = dictionary.associateBy { it.word.id }
                ids.mapNotNull { indexed[it] }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
    }
    val words by produceState<List<LibraryWord>?>(null, all, query, filter) {
        val rows = all ?: return@produceState
        val term = query.trim()
        value = withContext(Dispatchers.Default) {
            rows.filter { row ->
                val match = when (filter) {
                    PackFilter.New -> !row.learned
                    PackFilter.Learned -> row.learned
                    PackFilter.All -> true
                }
                match && (term.isEmpty() || row.word.spelling.contains(term, true) ||
                    row.word.definition.contains(term, true) || row.word.chineseDefinition.contains(term, true))
            }
        }
    }
    val size = book.total
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        PageTitle(title, back = back, maxLines = 2)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Tile {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BookCover(book, if (tightLayout()) 68.dp else 96.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.pack_progress, installed?.learned ?: 0, size),
                                style = MaterialTheme.typography.titleMedium)
                            BookProgress(book)
                            Caption(stringResource(R.string.pack_info, installed?.contentVersion ?: 1, entries(size)))
                        }
                    }
                    if (book.college) Caption(stringResource(R.string.college_intro))
                    if (book.level == null) Text(book.title, style = MaterialTheme.typography.titleMedium)
                    ActionRow(stringResource(R.string.book_source_help), { showSource = true },
                        Modifier.focusRequester(sourceFocus), icon = Glyph.Read)
                    if (installed == null && id in atlasSizes) {
                        Caption(stringResource(R.string.pack_info_study))
                        StudyButton(stringResource(R.string.pack_add), { study.addToDictionary(id) },
                            Modifier.fillMaxWidth(), enabled = !state.busy, primary = false, icon = Glyph.Add)
                    }
                    if (size > 0) {
                        StudyButton(stringResource(if (active) R.string.pack_study else R.string.pack_start), {
                            if (active) manage() else study.selectPacks(dashboard.selectedPackIds.toSet() + id)
                        }, Modifier.fillMaxWidth().bookPickerTrigger(), enabled = !state.busy, icon = Glyph.Books)
                        if (dashboard.pendingCount > 0) Caption(stringResource(R.string.next_plan_settings))
                    }
                }
            }
            if (failed || state.error != null) item { StudyStatus(state.error ?: StudyError.Load) }
            if (installed == null) {
                item { SectionLabel(stringResource(R.string.pack_samples)) }
                items(sample, key = { it.id }) { word ->
                    Tile {
                        Text(word.spelling, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif))
                        Caption(word.partOfSpeech + "  " + word.definitionForLocale())
                        Text(highlightExampleWord(word.example, word.spelling))
                    }
                }
            } else {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel(stringResource(R.string.book_word_content))
                        OutlinedTextField(query, { changeQuery(it.take(128)) },
                            modifier = Modifier.fillMaxWidth(), singleLine = true, shape = ControlShape,
                            label = { FieldLabel(stringResource(R.string.library_search_words), stringResource(R.string.short_search)) },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                            trailingIcon = if (query.isBlank()) null else {
                                { SymbolButton(Glyph.Close, stringResource(R.string.cancel), { changeQuery("") }, solid = false) }
                            })
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PackFilter.entries.forEach { option ->
                                FilterChip(option == filter, { changeFilter(option) },
                                    label = { Text(stringResource(option.label)) }, shape = ControlShape,
                                    leadingIcon = if (option == filter) { { Mark(Glyph.Check, 16.dp) } } else null,
                                    modifier = Modifier.heightIn(min = 48.dp), colors = FilterChipDefaults.filterChipColors(
                                        selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer))
                            }
                        }
                    }
                }
                val results = words
                if (results == null && !failed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (results != null && results.isEmpty()) item {
                    Caption(stringResource(when {
                        query.isNotBlank() -> R.string.library_no_matches
                        filter == PackFilter.New -> R.string.pack_empty
                        else -> R.string.library_empty_learned
                    }))
                }
                items(results.orEmpty(), key = { it.word.id }) { row ->
                    Surface(shape = ControlShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        ActionRow(row.word.spelling, { keyboard?.hide(); openWord(row.word.id) },
                            focus(row.word.id), detail = if (chinese) row.word.chineseDefinition else row.word.definition,
                            icon = if (row.learned) Glyph.Check else null)
                    }
                }
            }
        }
    }
    if (showSource) WordNestSheet(stringResource(R.string.book_detail), LocalGlass.current, { showSource = false }) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Caption(stringResource(R.string.pack_info, installed?.contentVersion ?: 1, entries(size)))
        Text(stringResource(when {
            id in atlasSizes -> R.string.pack_source
            id.startsWith("personal-") -> R.string.pack_own
            else -> R.string.pack_builtin
        }))
        if (id in atlasSizes) Caption("https://github.com/designfuchen/word-atlas\nhttps://creativecommons.org/licenses/by/4.0/")
        Caption(stringResource(R.string.pack_audio))
    }
}
