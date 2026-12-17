package io.github.oungy.wordnest.ui.library

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.StudyDashboard
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.StudyError
import io.github.oungy.wordnest.ui.learning.StudyStatus
import io.github.oungy.wordnest.ui.theme.ControlShape
import kotlinx.coroutines.launch

@Stable
internal class ShelfFilter(query: String = "", group: BookGroup = BookGroup.All) {
    var query by mutableStateOf(query)
    var group by mutableStateOf(group)
}

@Composable
internal fun rememberShelfFilter() = rememberSaveable(saver = listSaver(
    save = { filter: ShelfFilter -> listOf(filter.query, filter.group.name) },
    restore = { ShelfFilter(it[0], BookGroup.valueOf(it[1])) },
)) { ShelfFilter() }

@Composable
internal fun StudyBookPicker(
    dashboard: StudyDashboard, canConfirm: Boolean, onDismiss: () -> Unit, onConfirm: (Set<String>) -> Unit,
    error: StudyError? = null,
) {
    val books = rememberBooks(dashboard)
    val saver = selectionSaver(books.map { it.id })
    var draft by rememberSaveable(stateSaver = saver) { mutableStateOf(dashboard.selectedPackIds.toSet()) }
    val filter = rememberShelfFilter()
    val scroll = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    WordNestPicker(stringResource(R.string.choose_book), onDismiss, actions = {
        StudyButton(stringResource(R.string.selection_count, draft.size), {
            keyboard?.hide()
            onConfirm(draft.toSet())
        }, Modifier.fillMaxWidth(), enabled = canConfirm && (draft.isNotEmpty() || dashboard.selectedPackIds.isNotEmpty()))
    }) {
        StudyStatus(error)
        BookCollection(books, filter, scroll, Modifier.weight(1f), draft = draft,
            explainQueue = dashboard.pendingCount > 0) { id ->
            draft = if (id in draft) draft - id else draft + id
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BookCollection(
    books: List<StudyBook>,
    filter: ShelfFilter,
    scroll: LazyListState,
    modifier: Modifier,
    draft: Set<String>? = null,
    explainQueue: Boolean = false,
    focus: @Composable (String) -> Modifier = { Modifier },
    open: (String) -> Unit,
) {
    val typing = WindowInsets.isImeVisible
    val wide = with(LocalConfiguration.current) { screenWidthDp >= 480 && screenWidthDp > screenHeightDp }
    val visible = remember(books, filter.query, filter.group) { books.filtered(filter.group, filter.query) }
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<String?>(null) }
    fun search(text: String) {
        filter.query = text.take(128)
        target = null
        scroll.requestScrollToItem(0)
    }
    // Keeping the controls in the same scroll container also leaves room for the
    // confirmation button in landscape, at 200% font size or with the IME open.
    LazyColumn(modifier.fillMaxWidth(), state = scroll, contentPadding = PaddingValues(vertical = 6.dp)) {
        item(key = "book-controls") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                val field: @Composable () -> Unit = {
                    OutlinedTextField(
                        filter.query, ::search, Modifier.fillMaxWidth(), singleLine = true, shape = ControlShape,
                        label = { FieldLabel(stringResource(R.string.search_books), stringResource(R.string.short_search)) },
                        leadingIcon = { Mark(Glyph.Search, 20.dp) },
                        trailingIcon = if (filter.query.isEmpty()) null else ({
                            SymbolButton(Glyph.Close, stringResource(R.string.clear_book_search), { search("") }, solid = false)
                        }),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                    )
                }
                val tabs: @Composable () -> Unit = {
                    BookTabs(filter.group) {
                        filter.group = it
                        keyboard?.hide()
                        target = null
                        scroll.requestScrollToItem(0)
                    }
                }
                if (wide) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.weight(1f)) { field() }
                        Box(Modifier.weight(1f)) { tabs() }
                    }
                } else {
                    field()
                    if (!typing) tabs()
                }
                if (!typing && filter.query.isBlank()) {
                    if (filter.group == BookGroup.College) Caption(stringResource(R.string.college_intro))
                    if (explainQueue) Caption(stringResource(R.string.next_plan_settings))
                }
            }
        }
        if (visible.isEmpty()) {
            item(key = "books-empty") {
                Caption(stringResource(R.string.no_books_found), Modifier.padding(vertical = 18.dp))
                StudyButton(stringResource(R.string.show_all_books), {
                    filter.group = BookGroup.All
                    search("")
                    keyboard?.hide()
                }, primary = false)
            }
        }
        itemsIndexed(visible, key = { _, book -> "book/" + book.id }) { index, book ->
            val requester = remember { FocusRequester() }
            LaunchedEffect(target) {
                if (target == book.id) {
                    requester.requestFocus()
                    target = null
                }
            }
            val keys = Modifier.focusRequester(requester).onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val next = when (event.key) {
                    Key.DirectionUp -> index - 1
                    Key.DirectionDown -> index + 1
                    Key.MoveHome -> 0
                    Key.MoveEnd -> visible.lastIndex
                    else -> return@onPreviewKeyEvent false
                }
                if (next !in visible.indices) return@onPreviewKeyEvent false
                target = visible[next].id
                scope.launch { scroll.scrollToItem(next + 1) }
                true
            }
            BookRow(book, draft?.contains(book.id), focus(book.id).then(keys)) {
                keyboard?.hide()
                open(book.id)
            }
        }
        item(key = "book-origin") {
            Caption(stringResource(R.string.book_atlas), Modifier.padding(vertical = 16.dp))
        }
    }
}

@Composable
private fun BookTabs(group: BookGroup, change: (BookGroup) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.surfaceContainer, ControlShape).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (option in BookGroup.entries) {
            val active = option == group
            var focused by remember { mutableStateOf(false) }
            val shape = RoundedCornerShape(14.dp)
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                .background(if (active) colors.surface else Color.Transparent)
                .onFocusChanged { focused = it.isFocused }
                .then(if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                .selectable(selected = active, role = Role.Tab, onClick = { change(option) })
                .padding(horizontal = 6.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(if (option == BookGroup.All) R.string.pack_filter_all else R.string.books_college),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (active) colors.primary else colors.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BookRow(book: StudyBook, checked: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val choosing = checked != null
    val compact = tightLayout()
    var focused by remember { mutableStateOf(false) }
    val action = if (checked == null) Modifier.clickable(role = Role.Button, onClick = onClick)
        else Modifier.toggleable(checked, role = Role.Checkbox, onValueChange = { onClick() })
    Row(modifier.fillMaxWidth().focusProperties { canFocus = true }.padding(vertical = 3.dp).clip(ControlShape)
        .background(if (checked == true) colors.primaryContainer else Color.Transparent)
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, colors.primary, ControlShape) else Modifier)
        .then(action).padding(horizontal = if (choosing) 10.dp else 5.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 15.dp)) {
        BookCover(book, if (compact) 50.dp else if (choosing) 58.dp else 76.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(book.label, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val count = if (book.installed) stringResource(R.string.pack_progress, book.learned, book.total)
                else pluralStringResource(R.plurals.pack_count, book.total, book.total)
            val state = when {
                book.selected && !choosing -> R.string.pack_activated
                book.level == null -> R.string.series_import
                book.installed && !choosing -> R.string.pack_installed
                else -> null
            }
            Text(if (state == null) count else stringResource(state) + "  ·  " + count,
                style = MaterialTheme.typography.bodyMedium,
                color = if (book.selected && !choosing) colors.primary else colors.onSurfaceVariant)
            if (book.installed && !choosing) BookProgress(book)
        }
        if (choosing) {
            Box(Modifier.size(24.dp).clip(CircleShape)
                .background(if (checked == true) colors.primary else Color.Transparent)
                .border(1.5.dp, if (checked == true) colors.primary else colors.outline, CircleShape),
                contentAlignment = Alignment.Center) {
                if (checked == true) Mark(Glyph.Check, 16.dp, colors.onPrimary)
            }
        } else Mark(Glyph.Next, 17.dp, colors.onSurfaceVariant)
    }
}

@Composable
internal fun BookProgress(book: StudyBook) {
    LinearProgressIndicator(progress = { book.progress }, modifier = Modifier.fillMaxWidth().height(4.dp),
        trackColor = MaterialTheme.colorScheme.outlineVariant, gapSize = 0.dp, drawStopIndicator = {})
}

@Composable
internal fun CurrentBooks(books: List<StudyBook>, modifier: Modifier, enabled: Boolean, choose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val compact = tightLayout()
    val display = if (compact) books.take(1) else books.take(3)
    Row(modifier.fillMaxWidth().focusProperties { canFocus = enabled }.clip(ControlShape).onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, colors.primary, ControlShape) else Modifier)
        .clickable(enabled, role = Role.Button, onClick = choose).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (display.isEmpty()) {
            Box(Modifier.size(44.dp, 58.dp).background(colors.surfaceContainer, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center) { Mark(Glyph.Books, 24.dp, colors.onSurfaceVariant) }
        } else {
            Box(Modifier.width(44.dp + 12.dp * (display.size - 1))) {
                for (index in display.indices.reversed()) {
                    Box(Modifier.offset(x = 12.dp * index)) { BookCover(display[index], 44.dp) }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.today_books), style = MaterialTheme.typography.titleMedium)
            val label = when (books.size) {
                0 -> stringResource(R.string.today_none)
                1 -> books.first().let { it.label + "  ·  " + it.learned + "/" + it.total }
                in 2..3 -> books.joinToString(stringResource(R.string.book_name_separator)) { it.level ?: it.title }
                else -> pluralStringResource(R.plurals.current_book_count, books.size, books.first().label, books.size)
            }
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant,
                maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Mark(Glyph.Next, 17.dp, colors.onSurfaceVariant)
    }
}

@Composable
internal fun ShelfSummary(
    books: List<StudyBook>, browse: () -> Unit, choose: () -> Unit, onImport: () -> Unit,
    focus: @Composable (String) -> Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val covers = remember(books) {
        books.sortedBy { if (it.selected) 0 else if (it.college) 1 else 2 }.take(3)
    }
    var focused by remember { mutableStateOf(false) }
    val large = LocalDensity.current.fontScale > 1.3f
    Tile(color = colors.surfaceContainer, inset = 14.dp, gap = 10.dp) {
        Row(focus("shelf").fillMaxWidth().clip(ControlShape)
            .onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(2.dp, colors.primary, ControlShape) else Modifier)
            .clickable(role = Role.Button, onClick = browse).padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.browse_books), style = MaterialTheme.typography.titleLarge)
                Caption(pluralStringResource(R.plurals.shelf_count, books.size, books.size, books.count { it.selected }))
            }
            if (!large) BookFan(covers)
            Mark(Glyph.Next, 17.dp, colors.onSurfaceVariant)
        }
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (large) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            StudyButton(stringResource(R.string.choose_book), choose,
                focus("books").bookPickerTrigger().weight(1f), compact = true)
            StudyButton(stringResource(R.string.import_book), onImport,
                focus("import").weight(1f), primary = false, compact = true)
        }
    }
}
