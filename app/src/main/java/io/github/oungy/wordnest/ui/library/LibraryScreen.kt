package io.github.oungy.wordnest.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.data.local.study.*
import io.github.oungy.wordnest.domain.chat.ContextSelection
import io.github.oungy.wordnest.domain.chat.wordContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.StudyStatus
import io.github.oungy.wordnest.ui.learning.StudyError
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.ControlShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Panel(val trigger: String) {
    Create("create"), Rename("rename"), Delete("delete"), EditWords("words"), Memberships("memberships")
}

@Composable
internal fun LibraryScreen(
    modifier: Modifier,
    snapshot: LibrarySnapshot,
    useGlass: Boolean,
    onBack: () -> Unit,
    study: StudyViewModel,
    onImport: () -> Unit,
    onSettings: () -> Unit,
    onAsk: (ContextSelection) -> Unit,
    onBooks: () -> Unit,
    submitEdit: (suspend LibraryRepository.() -> Unit) -> String,
    awaitEdit: suspend (String) -> Boolean,
) {
    var group by rememberSaveable { mutableStateOf<LibraryGroup?>(null) }
    var notebookId by rememberSaveable { mutableStateOf<String?>(null) }
    var wordId by rememberSaveable { mutableStateOf<String?>(null) }
    var browsing by rememberSaveable { mutableStateOf(false) }
    var packId by rememberSaveable { mutableStateOf<String?>(null) }
    val shelfScroll = rememberLazyListState()
    val shelfFilter = rememberShelfFilter()
    val packScroll = key(packId) { rememberLazyListState() }
    var packQuery by rememberSaveable(packId) { mutableStateOf("") }
    var packFilter by rememberSaveable(packId) { mutableStateOf(PackFilter.All) }
    var panel by rememberSaveable { mutableStateOf<Panel?>(null) }
    var query by rememberSaveable(group, notebookId) { mutableStateOf("") }
    var needsPracticeOnly by rememberSaveable(group) { mutableStateOf(false) }
    var restoreFocus by remember { mutableStateOf<String?>(null) }
    var pendingEdit by rememberSaveable { mutableStateOf<String?>(null) }
    val writing = pendingEdit != null
    var saveFailed by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val focusTarget: @Composable (String) -> Modifier = { id ->
        val requester = remember(id) { FocusRequester() }
        LaunchedEffect(restoreFocus, windowFocused, panel, writing, id) {
            if (restoreFocus == id && windowFocused && panel == null && !writing) {
                requester.requestFocus()
                restoreFocus = null
            }
        }
        Modifier.focusRequester(requester)
    }

    val book = snapshot.notebooks.firstOrNull { it.id == notebookId }
    // The last bookmark can be the only thing keeping an archived word in the
    // list. Keep the open detail independent of that list so the action is reversible.
    val openedId = wordId
    val listed = remember(snapshot.words, openedId) {
        if (openedId == null) null else snapshot.words.firstOrNull { it.word.id == openedId }
    }
    val detail by key(openedId) {
        produceState<StudyWord?>(null) {
            if (openedId != null) {
                value = study.database.studyDao().word(openedId)
                if (value == null && wordId == openedId) {
                    wordId = null
                    panel = null
                    restoreFocus = "back"
                }
            }
        }
    }
    val entry = listed?.word ?: detail?.let { IndexWord(it.id, it.spelling, it.definition, it.chineseDefinition) }
    var lookup by rememberSaveable { mutableStateOf<String?>(null) }
    val lookupFocus = remember { FocusRequester() }
    RestoreSheetFocus(lookup != null, lookupFocus)
    val activeGroup = group
    val bookWordIds = remember(snapshot.memberships, notebookId) {
        snapshot.memberships.filter { it.notebookId == notebookId }.map { it.wordId }.toSet()
    }
    val wordNotebookIds = remember(snapshot.memberships, wordId) {
        snapshot.memberships.filter { it.wordId == wordId }.map { it.notebookId }.toSet()
    }
    val search = query.trim()
    val chinese = LocalConfiguration.current.locales[0]?.language == "zh"
    val showOffline = activeGroup == LibraryGroup.All && search.isNotBlank()
    var offlineFailed by remember(search) { mutableStateOf(false) }
    val offline by produceState<List<IndexWord>?>(null, search, showOffline, snapshot) {
        if (showOffline) {
            value = null
            delay(160)
            try {
                val ids = withContext(Dispatchers.Default) { snapshot.words.mapTo(hashSetOf()) { it.word.id } }
                value = study.dictionary.search(search, ids)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { offlineFailed = true }
        } else value = emptyList()
    }
    val filtered by produceState<List<LibraryWord>?>(null, snapshot, activeGroup, needsPracticeOnly, bookWordIds, search) {
        if (activeGroup == null && notebookId == null) value = emptyList()
        else value = withContext(Dispatchers.Default) {
            snapshot.words.filter { item ->
                val member = activeGroup?.contains(item) ?: (item.word.id in bookWordIds)
                member && (!needsPracticeOnly || activeGroup != LibraryGroup.Mistaken || item.needsPractice) &&
                    (search.isEmpty() || item.word.spelling.contains(search, true) ||
                        item.word.definition.contains(search, true) || item.word.chineseDefinition.contains(search, true))
            }.let { list ->
                if (search.isEmpty()) list else list.sortedBy {
                    when {
                        it.word.spelling.equals(search, true) -> 0
                        it.word.spelling.startsWith(search, true) -> 1
                        else -> 2
                    }
                }
            }
        }
    }
    val words = filtered.orEmpty()
    fun dismiss() {
        restoreFocus = panel?.trigger
        panel = null
        saveFailed = false
    }
    fun openPanel(next: Panel) {
        saveFailed = false
        panel = next
    }
    fun back() {
        if (writing) return
        saveFailed = false
        when {
            panel != null -> dismiss()
            wordId != null -> {
                restoreFocus = if (packId != null || words.any { it.word.id == wordId }) wordId else "back"
                wordId = null
            }
            packId != null -> {
                restoreFocus = packId
                packId = null
            }
            browsing -> {
                restoreFocus = "shelf"
                browsing = false
            }
            group != null || notebookId != null -> {
                restoreFocus = notebookId ?: group?.name
                notebookId = null
                group = null
            }
            else -> onBack()
        }
    }
    fun write(action: suspend LibraryRepository.() -> Unit) {
        if (pendingEdit != null) return
        saveFailed = false
        pendingEdit = submitEdit(action)
    }
    LaunchedEffect(pendingEdit) {
        val id = pendingEdit ?: return@LaunchedEffect
        val saved = awaitEdit(id)
        val removed = panel == Panel.Delete && (saved || book == null)
        if (saved || removed) {
            val createdFromWord = panel == Panel.Create && entry != null
            dismiss()
            if (removed) {
                notebookId = null
                restoreFocus = Panel.Create.trigger
            } else if (createdFromWord) {
                restoreFocus = Panel.Memberships.trigger
            }
        } else {
            saveFailed = true
        }
        pendingEdit = null
    }
    BackHandler(enabled = panel == null, onBack = ::back)
    val homeScroll = rememberScrollState()
    val listScroll = key(group, notebookId, search, needsPracticeOnly) { rememberLazyListState() }
    val detailScroll = key(wordId) { rememberScrollState() }
    val saveError = if (saveFailed) stringResource(R.string.study_save_error) else null
    fun label(word: IndexWord) = if (chinese) word.chineseDefinition else word.definition
    val padding = PaddingValues(horizontal = 20.dp, vertical = 18.dp)
    // Attaching a restored scroll state to the short loading skeleton clamps its
    // offset to zero. Wait for the actual dictionary card before measuring the page.
    val current = detail
    when {
        entry != null && current != null -> {
            val id = entry.id
            val saved = listed?.saved == true
            Column(modifier.verticalScroll(detailScroll).padding(padding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PageTitle(entry.spelling, back = ::back) {
                    SymbolButton(Glyph.Heart, stringResource(if (saved) R.string.library_unsave else R.string.library_save_word),
                        { write { setSaved(id, !saved) } }, enabled = !writing, selected = saved)
                }
                if (saveError != null && panel == null) Notice(saveError, true)
                val tutor by study.tutor.state.collectAsStateWithLifecycle()
                DictionaryCard(current)
                AskButton(stringResource(if (tutor.busy) R.string.ai_in_progress else R.string.ask_word),
                    enabled = !tutor.busy, primary = false, scroll = detailScroll) { onAsk(wordContext(listOf(current))) }
                Tile {
                    Text(stringResource(R.string.library_word_notebooks), style = MaterialTheme.typography.titleMedium)
                    val names = snapshot.notebooks.filter { it.id in wordNotebookIds }.map { it.name }
                    if (names.isEmpty()) Caption(stringResource(R.string.library_no_memberships))
                    else names.forEach { Caption(it) }
                    if (snapshot.notebooks.isNotEmpty()) {
                        StudyButton(stringResource(R.string.library_edit_memberships), { openPanel(Panel.Memberships) },
                            focusTarget(Panel.Memberships.trigger), enabled = !writing, primary = false, icon = Glyph.Books)
                    }
                    StudyButton(stringResource(R.string.library_create_join), { openPanel(Panel.Create) },
                        focusTarget(Panel.Create.trigger), enabled = !writing, primary = snapshot.notebooks.isEmpty(),
                        icon = Glyph.Add)
                }
                PersonalNote(id, study.database.journal())
            }
        }
        openedId != null -> Caption(stringResource(R.string.study_loading), modifier.padding(padding))
        browsing -> {
            val state by study.state.collectAsStateWithLifecycle()
            val dashboard = state.dashboard
            if (dashboard != null) {
                val id = packId
                if (id == null) {
                    BookShelf(modifier, dashboard, shelfScroll, shelfFilter, focusTarget, ::back, onImport) { packId = it }
                } else BookBrowser(
                    modifier, id, state, dashboard, study, snapshot.words, packScroll, focusTarget,
                    packQuery, { packQuery = it }, packFilter, { packFilter = it }, ::back, onBooks,
                ) { wordId = it }
            } else StudyStatus(state.error)
        }
        book != null || activeGroup != null -> {
            Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(14.dp))
                PageTitle(book?.name ?: stringResource(checkNotNull(activeGroup).title), back = ::back,
                    maxLines = 2, backModifier = focusTarget("back")) {
                    if (book != null) {
                        SymbolButton(Glyph.Pen, stringResource(R.string.library_rename), { openPanel(Panel.Rename) },
                            focusTarget(Panel.Rename.trigger), enabled = !writing)
                        SymbolButton(Glyph.Delete, stringResource(R.string.library_delete), { openPanel(Panel.Delete) },
                            focusTarget(Panel.Delete.trigger), enabled = !writing)
                    }
                }
                if (saveError != null && panel == null) Notice(saveError, true)
                if (activeGroup == LibraryGroup.All || book != null && bookWordIds.size > 12) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(128) }, singleLine = true,
                        label = { FieldLabel(stringResource(R.string.library_search_words), stringResource(R.string.short_search)) },
                        leadingIcon = { Mark(Glyph.Search) },
                        trailingIcon = if (query.isEmpty()) null else {
                            { SymbolButton(Glyph.Close, stringResource(R.string.cancel), { query = "" }, solid = false) }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).focusRequester(lookupFocus), shape = ControlShape,
                    )
                }
                LazyColumn(Modifier.weight(1f), state = listScroll, verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 14.dp)) {
                    if (book != null) item {
                        StudyButton(stringResource(R.string.library_edit_words), { openPanel(Panel.EditWords) },
                            focusTarget(Panel.EditWords.trigger).fillMaxWidth(), icon = Glyph.Add)
                    }
                    if (activeGroup == LibraryGroup.Mistaken) item {
                        ChoiceRow(stringResource(R.string.library_needs_practice), selected = needsPracticeOnly,
                            onSelect = { needsPracticeOnly = !needsPracticeOnly }, multiple = true)
                    }
                    if (activeGroup == LibraryGroup.Mastered) item { Caption(stringResource(R.string.library_mastery_rule)) }
                    val matches = if (showOffline) offline.orEmpty() else emptyList()
                    val pending = filtered == null || (showOffline && offline == null && !offlineFailed)
                    if (pending && words.isEmpty()) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    if (offlineFailed && showOffline) item { StudyStatus(StudyError.Load) }
                    if (!pending && words.isEmpty() && matches.isEmpty()) item {
                        val empty = when {
                            query.isNotBlank() -> R.string.library_no_matches
                            activeGroup == LibraryGroup.Mistaken && needsPracticeOnly -> R.string.library_empty_practice
                            else -> activeGroup?.empty ?: R.string.library_empty_book
                        }
                        Caption(stringResource(empty))
                    }
                    fun LazyListScope.dictionaryResults() {
                        item { SectionLabel(stringResource(R.string.lookup_shelf)) }
                        items(matches, key = { "dictionary-" + it.id }) { result ->
                            Surface(shape = ControlShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                ActionRow(result.spelling, {
                                    keyboard?.hide()
                                    lookup = result.spelling
                                }, detail = label(result), icon = Glyph.Read)
                            }
                        }
                        if (matches.size == 24) item { Caption(stringResource(R.string.lookup_more)) }
                    }
                    val dictionaryFirst = matches.firstOrNull()?.spelling?.equals(search, ignoreCase = true) == true &&
                        words.firstOrNull()?.word?.spelling?.equals(search, ignoreCase = true) != true
                    if (dictionaryFirst) {
                        dictionaryResults()
                        if (words.isNotEmpty()) item { SectionLabel(stringResource(R.string.library_local_dictionary)) }
                    }
                    items(words, key = { it.word.id }) { item ->
                        Surface(shape = ControlShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            ActionRow(item.word.spelling, {
                                keyboard?.hide()
                                wordId = item.word.id
                            }, focusTarget(item.word.id), detail = label(item.word))
                        }
                    }
                    if (matches.isNotEmpty() && !dictionaryFirst) dictionaryResults()
                }
            }
        }
        else -> Column(modifier.verticalScroll(homeScroll).padding(padding), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PageTitle(stringResource(R.string.library_title)) {
                SymbolButton(Glyph.Settings, stringResource(R.string.settings), onSettings)
            }
            if (saveError != null && panel == null) Notice(saveError, true)
            val state by study.state.collectAsStateWithLifecycle()
            LibraryHome(snapshot, state.dashboard, { group = it }, { notebookId = it }, { openPanel(Panel.Create) },
                onImport, onBooks, { browsing = true }, focusTarget)
        }
    }

    lookup?.let { spelling ->
        DefinitionSheet(study, spelling, atlasOnly = true, dismiss = { lookup = null }, ask = { lookup = null; onAsk(it) })
    }
    val onDismiss = { if (!writing) dismiss() }
    when (panel) {
        Panel.Create, Panel.Rename -> {
            val editing = book.takeIf { panel == Panel.Rename }
            val first = entry?.takeIf { panel == Panel.Create }
            NotebookNameSheet(
                firstWord = first?.spelling,
                snapshot = snapshot, editing = editing, useGlass = useGlass, busy = writing,
                saveError = saveError, onDismiss = onDismiss,
                onSave = { name ->
                    write { saveNotebook(editing?.id, name, first?.id) }
                },
            )
        }
        Panel.Delete -> if (book != null) {
            WordNestSheet(stringResource(R.string.library_delete), useGlass, onDismiss) {
                Text(stringResource(R.string.library_delete_message, book.name))
                if (saveError != null) Text(saveError, color = MaterialTheme.colorScheme.error)
                StudyButton(stringResource(R.string.library_delete_confirm), {
                    write { deleteNotebook(book.id) }
                }, Modifier.fillMaxWidth(), enabled = !writing, destructive = true)
            }
        }
        Panel.EditWords -> if (book != null) {
            SelectionSheet(
                title = stringResource(R.string.library_edit_words),
                options = remember(snapshot.words, chinese) { snapshot.words.map {
                    SelectionOption(it.word.id, it.word.spelling, label(it.word))
                } },
                selection = bookWordIds.toList(), canConfirm = !writing,
                onDismiss = onDismiss, onConfirm = { ids -> write { setWords(book.id, ids) } },
                searchLabel = stringResource(R.string.library_search_words),
                emptyLabel = stringResource(R.string.library_no_matches), error = saveError,
            )
        }
        Panel.Memberships -> if (entry != null) {
            SelectionSheet(
                title = stringResource(R.string.library_edit_memberships),
                options = snapshot.notebooks.map { SelectionOption(it.id, it.name, "") },
                selection = wordNotebookIds.toList(), canConfirm = !writing,
                onDismiss = onDismiss, onConfirm = { ids -> write { setNotebooks(entry.id, ids) } },
                searchLabel = stringResource(R.string.library_search_notebooks),
                emptyLabel = stringResource(R.string.library_no_matching_notebooks), error = saveError,
            )
        }
        null -> Unit
    }
}
