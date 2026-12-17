package io.github.oungy.wordnest.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
    modifier: Modifier, dashboard: StudyDashboard, scroll: LazyListState,
    focus: @Composable (String) -> Modifier, back: () -> Unit, onImport: () -> Unit, open: (String) -> Unit,
) {
    val options = bookOptions(dashboard)
    val sections = listOf(
        R.string.series_import to options.filter { it.id.startsWith("personal-") },
        R.string.series_grades to options.filter { it.id in atlasSizes },
        R.string.series_local to options.filterNot { it.id in atlasSizes || it.id.startsWith("personal-") },
    )
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        PageTitle(stringResource(R.string.browse_books), back = back) {
            SymbolButton(Glyph.Download, stringResource(R.string.import_book), onImport)
        }
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((label, entries) in sections) {
                if (entries.isEmpty()) continue
                item { SectionLabel(stringResource(label)) }
                items(entries, key = { it.id }) { book ->
                    val installed = dashboard.packs.firstOrNull { it.id == book.id }
                    val active = book.id in dashboard.selectedPackIds
                    Surface(modifier = focus(book.id), shape = PanelShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(book.id) }.padding(15.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Cover(book.id)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(book.title, style = MaterialTheme.typography.titleMedium)
                                Caption(book.description)
                                val status = when {
                                    active -> stringResource(R.string.pack_activated) + "  ·  "
                                    installed != null -> stringResource(R.string.pack_installed) + "  ·  "
                                    else -> ""
                                }
                                Caption(status + if (installed == null) entries(atlasSizes.getValue(book.id))
                                    else stringResource(R.string.pack_progress, installed.learned, installed.total),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Mark(Glyph.Next, 16.dp, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item { Caption(stringResource(R.string.book_atlas)) }
        }
    }
}

@Composable
private fun Cover(id: String) {
    val colors = MaterialTheme.colorScheme
    val shade = when (id) {
        "atlas-A1" -> Color(0xff277267)
        "atlas-A2" -> Color(0xff436779)
        "atlas-B1" -> Color(0xff9A5A39)
        "atlas-B2" -> Color(0xff645982)
        "atlas-C1" -> Color(0xff804a56)
        "atlas-C2" -> Color(0xff294655)
        else -> if (LocalNight.current) colors.primaryContainer else colors.primary
    }
    Box(
        Modifier.width(60.dp).heightIn(min = 78.dp).clip(RoundedCornerShape(4.dp, 11.dp, 11.dp, 4.dp))
            .background(shade).drawWithCache {
                val w = size.width
                val h = size.height
                fun hill(height: Float, slope: Float) = Path().apply {
                    moveTo(0f, h * height)
                    cubicTo(w * .3f, h * (.65f + slope), w * .5f, h * (.8f - slope), w, h * (.8f + slope))
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val back = hill(.75f, .12f)
                val front = hill(.93f, -.2f)
                val spine = Brush.horizontalGradient(listOf(Color.Black.copy(.23f), Color.White.copy(.13f),
                    Color.Transparent), 0f, 8.dp.toPx())
                onDrawBehind {
                    drawCircle(Color(0xffffdb9c), w * .079f, Offset(w * .72f, h * .52f))
                    drawPath(back, Color.White.copy(.28f))
                    drawPath(front, Color.Black.copy(.22f))
                    drawRect(spine)
                }
            }.padding(start = 11.dp, top = 8.dp, bottom = 25.dp),
    ) {
        if (id in atlasSizes) Text(id.substringAfter('-'), color = Color.White,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold), maxLines = 1)
        else Mark(if (id.startsWith("personal-")) Glyph.Pen else Glyph.Leaf, 18.dp, Color.White)
    }
}

@Composable
internal fun BookBrowser(
    modifier: Modifier, id: String, state: StudyUiState, dashboard: StudyDashboard, study: StudyViewModel,
    dictionary: List<LibraryWord>, scroll: LazyListState, focus: @Composable (String) -> Modifier,
    query: String, changeQuery: (String) -> Unit, filter: PackFilter, changeFilter: (PackFilter) -> Unit,
    back: () -> Unit, manage: () -> Unit, openWord: (String) -> Unit,
) {
    val title = packTitle(id, dashboard)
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
    val size = installed?.total ?: atlasSizes[id] ?: 0
    Column(modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(14.dp))
        PageTitle(title, back = back, maxLines = 2)
        LazyColumn(Modifier.weight(1f), state = scroll, contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Tile {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Cover(id)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.pack_progress, installed?.learned ?: 0, size),
                                style = MaterialTheme.typography.titleMedium)
                            LinearProgressIndicator(
                                progress = { (installed?.learned ?: 0).toFloat() / size.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth(), trackColor = MaterialTheme.colorScheme.outlineVariant)
                            Caption(stringResource(R.string.pack_info, installed?.contentVersion ?: 1, entries(size)))
                        }
                    }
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
                        }, Modifier.fillMaxWidth(), enabled = !state.busy, icon = Glyph.Books)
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
