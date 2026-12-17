package io.github.oungy.wordnest.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.study.StudyWord
import io.github.oungy.wordnest.domain.chat.ContextSelection
import io.github.oungy.wordnest.ui.learning.PronunciationNotice
import io.github.oungy.wordnest.ui.learning.SpeakButton
import io.github.oungy.wordnest.ui.learning.SpeechPart
import io.github.oungy.wordnest.ui.learning.rememberOfflinePronunciation
import io.github.oungy.wordnest.domain.reading.*
import io.github.oungy.wordnest.ui.chat.*
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.library.DefinitionSheet
import io.github.oungy.wordnest.ui.settings.ToggleSetting
import io.github.oungy.wordnest.ui.settings.readingSizes
import io.github.oungy.wordnest.ui.theme.*

@Composable
internal fun ReadingScreen(
    modifier: Modifier,
    study: StudyViewModel,
    onSetup: () -> Unit,
    onAsk: (ContextSelection) -> Unit,
    update: (AppearancePreferences) -> Unit,
) {
    val tutor = study.tutor
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val state by tutor.state.collectAsStateWithLifecycle()
    val reading = state.reading
    var creating by rememberSaveable { mutableStateOf(false) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    val shelf = rememberLazyListState()
    when {
        reading != null -> {
            LaunchedEffect(reading.article.id) { creating = false; pasting = false }
            BackHandler { tutor.closeReading() }
            key(reading.article.id) {
                Reader(modifier, reading, study, onAsk, update, !state.busy)
            }
        }
        pasting -> PassageEditor(modifier, tutor) {
            tutor.clearError()
            pasting = false
        }
        creating -> {
            fun close() {
                if (state.operation == Operation.Reading) tutor.cancel()
                tutor.clearError()
                creating = false
            }
            BackHandler { close() }
            Generator(modifier, study, state, onSetup, ::close)
        }
        else -> {
            val saved by remember { study.database.journal().articles() }.collectAsStateWithLifecycle(emptyList())
            LazyColumn(modifier.fillMaxSize(), state = shelf, contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    PageTitle(stringResource(R.string.reading))
                }
                item {
                    Tile(color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(stringResource(R.string.reading_new), style = MaterialTheme.typography.titleLarge)
                        Caption(stringResource(R.string.reading_choose), color = MaterialTheme.colorScheme.onPrimaryContainer)
                        StudyButton(stringResource(R.string.reading_hint), {
                            tutor.clearError()
                            creating = true
                        }, icon = Glyph.Ai)
                    }
                }
                item {
                    Tile(inset = 0.dp) {
                        ActionRow(stringResource(R.string.reading_paste), {
                            tutor.clearError()
                            pasting = true
                        }, icon = Glyph.Pen, enabled = state.canRead && !state.busy,
                            detail = stringResource(R.string.lookup_tap))
                    }
                }
                if (state.readingError != null) item { AiNotice(state.readingError) }
                if (state.loadingReading) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                if (saved.isNotEmpty()) {
                    item { SectionLabel(stringResource(R.string.reading_saved)) }
                    items(saved, key = { it.id }) { article ->
                        Tile(inset = 0.dp) {
                            ActionRow(article.title, { tutor.read(article.id) },
                                detail = article.level.ifEmpty { stringResource(R.string.reading_mine) } +
                                    "  ·  " + java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM, locale)
                                    .format(java.util.Date(article.created)), icon = Glyph.Read, enabled = state.canRead)
                        }
                    }
                }
                item { SectionLabel(stringResource(R.string.reading_local)) }
                itemsIndexed(localReadings, key = { _, it -> it.article.id }) { i, item ->
                    val article = item.article
                    val count = article.body.split(Regex("\\s+")).size
                    val colors = MaterialTheme.colorScheme
                    val tint = when (i % 3) {
                        0 -> colors.secondaryContainer
                        1 -> colors.tertiaryContainer
                        else -> colors.primaryContainer
                    }
                    Surface(onClick = { tutor.read(article.id) }, enabled = state.canRead, shape = PanelShape,
                        color = colors.surfaceContainerHigh, contentColor = colors.onSurface) {
                        Row(Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Surface(shape = ControlShape, color = tint, contentColor = colors.onSurface) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                                    Mark(listOf(Glyph.Leaf, Glyph.Speaker, Glyph.Read)[i % 3], 23.dp)
                                    Text(article.level, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(article.title, style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif))
                                Caption(stringResource(R.string.reading_words, count) + "  ·  " +
                                    stringResource(R.string.reading_origin))
                            }
                            Mark(Glyph.Next, 17.dp, colors.onSurfaceVariant)
                        }
                    }
                }
                if (saved.isEmpty()) item { Caption(stringResource(R.string.reading_empty)) }
            }
        }
    }
}

@Composable
private fun Generator(
    modifier: Modifier, study: StudyViewModel, state: TutorState, setup: () -> Unit, close: () -> Unit,
) {
    var topic by rememberSaveable { mutableStateOf("") }
    var level by rememberSaveable { mutableStateOf("B1") }
    var ids by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    RestoreSheetFocus(choosing, focus)
    val words by produceState(emptyList<StudyWord>(), ids) {
        val map = study.database.studyDao().wordsById(ids).associateBy { it.id }
        value = ids.mapNotNull { map[it] }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.reading_new), back = close)
        Tile {
            Text(stringResource(R.string.reading_targets), style = MaterialTheme.typography.titleMedium)
            if (words.isEmpty()) Caption(stringResource(R.string.ai_context_hint))
            else Text(words.joinToString("  ·  ") { it.spelling }, color = MaterialTheme.colorScheme.primary)
            StudyButton(stringResource(if (words.isEmpty()) R.string.new_target else R.string.edit_selection),
                { choosing = true }, Modifier.fillMaxWidth().focusRequester(focus),
                enabled = !state.busy, primary = false, icon = Glyph.Books)
            OutlinedTextField(topic, { topic = it.take(120) }, Modifier.fillMaxWidth(), enabled = !state.busy,
                singleLine = true, shape = ControlShape, label = { FieldLabel(stringResource(R.string.reading_topic)) })
            Text(stringResource(R.string.reading_level), style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (option in listOf("A2", "B1", "B2", "C1")) {
                    FilterChip(level == option, { level = option }, { Text(option) }, enabled = !state.busy,
                        modifier = Modifier.heightIn(min = 48.dp), shape = ControlShape,
                        leadingIcon = if (level == option) { { Mark(Glyph.Check, 16.dp) } } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer))
                }
            }
        }
        AiNotice(state.error.takeIf { state.errorSource == Operation.Reading })
        if (state.operation == Operation.Reading) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Caption(stringResource(R.string.reading_wait))
            StudyButton(stringResource(R.string.stop), study.tutor::cancel, Modifier.fillMaxWidth(), primary = false)
        } else if (!state.service.ready) {
            Caption(stringResource(R.string.ai_no_key))
            StudyButton(stringResource(R.string.service_config), setup, Modifier.fillMaxWidth(), icon = Glyph.Settings)
        } else {
            Caption(state.service.model + "  ·  " + stringResource(R.string.reading_request))
            StudyButton(stringResource(R.string.reading_action), { study.tutor.generate(words, topic, level) },
                Modifier.fillMaxWidth(), enabled = !state.busy && words.isNotEmpty() && words.map { it.id } == ids,
                icon = Glyph.Ai)
        }
    }
    if (choosing) WordPicker(
        study.database, words, { choosing = false },
        today = study.state.collectAsStateWithLifecycle().value.dashboard?.day ?: LocalDate.now(),
    ) {
        ids = it.map { word -> word.id }
        choosing = false
    }
}

@Composable
private fun Reader(
    modifier: Modifier, reading: Reading, study: StudyViewModel, onAsk: (ContextSelection) -> Unit,
    update: (AppearancePreferences) -> Unit, available: Boolean,
) {
    val tutor = study.tutor
    val article = reading.article
    var expanded by rememberSaveable { mutableStateOf(false) }
    var options by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var definition by rememberSaveable { mutableStateOf<String?>(null) }
    var lookup by rememberSaveable { mutableStateOf<String?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val fonts = remember { FocusRequester() }
    val trash = remember { FocusRequester() }
    RestoreSheetFocus(options, fonts)
    RestoreSheetFocus(deleting, trash)
    val prefs = LocalOptions.current
    val colors = MaterialTheme.colorScheme
    val size = prefs.readingSize
    val local = article.id.startsWith("local-")
    val personal = article.id.startsWith("clip-")
    val speech = rememberOfflinePronunciation()
    LaunchedEffect(definition, lookup) { if (definition != null || lookup != null) speech?.stop() }
    val body = remember(reading, prefs.highlight, colors) {
        buildAnnotatedString {
            append(article.body)
            val used = mutableListOf<IntRange>()
            for (word in reading.words.sortedByDescending { it.spelling.length }) {
                for (hit in targetPattern(word.spelling).findAll(article.body)) {
                    if (used.any { hit.range.first <= it.last && hit.range.last >= it.first }) continue
                    used.add(hit.range)
                    val style = if (prefs.highlight) SpanStyle(color = colors.primary,
                        fontWeight = FontWeight.SemiBold, background = colors.primaryContainer) else SpanStyle()
                    addLink(LinkAnnotation.Clickable(word.id,
                        TextLinkStyles(style = style, focusedStyle = SpanStyle(textDecoration = TextDecoration.Underline))) {
                        definition = word.id
                    }, hit.range.first, hit.range.last + 1)
                }
            }
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 21.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SymbolButton(Glyph.Back, stringResource(R.string.go_back), tutor::closeReading)
            Spacer(Modifier.weight(1f))
            SymbolButton(Glyph.TextSize, stringResource(R.string.reading_mode), { options = true }, Modifier.focusRequester(fonts))
            if (!local) SymbolButton(Glyph.Delete, stringResource(R.string.reading_delete), { deleting = true },
                Modifier.focusRequester(trash), enabled = available)
        }
        if (personal) Caption(stringResource(R.string.reading_mine))
        else Caption(article.level + "  ·  " + (if (local) stringResource(R.string.reading_origin)
            else stringResource(R.string.reading_by, article.model)) + "  ·  " +
            stringResource(R.string.reading_coverage, reading.words.size - reading.missing.size, reading.words.size))
        Text(article.title, Modifier.semantics { heading() },
            style = MaterialTheme.typography.displaySmall.copy(fontFamily = FontFamily.Serif))
        SpeakButton(article.body, SpeechPart.Article, speech)
        PronunciationNotice(speech)
        if (reading.missing.isNotEmpty()) Notice(stringResource(R.string.reading_missing,
            reading.missing.joinToString { it.spelling }))
        // Use one hit test for unmarked words instead of composing a link for every word.
        // Highlighted targets retain their own accessible link semantics and stable IDs.
        Text(body, modifier = Modifier.pointerInput(body) {
            detectTapGestures { point ->
                val measure = layout ?: return@detectTapGestures
                val position = measure.getOffsetForPosition(point)
                val index = listOf(position, position - 1).firstOrNull {
                    it in body.indices && measure.getBoundingBox(it).contains(point)
                } ?: return@detectTapGestures
                val link = body.getLinkAnnotations(index, index + 1).firstOrNull()?.item
                if (link is LinkAnnotation.Clickable) definition = link.tag
                else lookup = wordAt(article.body, index)
            }
        }, onTextLayout = { layout = it }, fontSize = size.sp, lineHeight = (size * 1.62f).sp,
            fontFamily = FontFamily.Serif, color = colors.onSurface)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (word in reading.words) {
                val focus = remember(word.id) { FocusRequester() }
                RestoreSheetFocus(definition == word.id, focus)
                StudyButton(word.spelling, { definition = word.id }, Modifier.focusRequester(focus), primary = false)
            }
        }
        if (article.translation.isNotBlank()) StudyButton(stringResource(if (expanded) R.string.reading_hide else R.string.reading_translation),
            { expanded = !expanded }, Modifier.fillMaxWidth(), primary = false, icon = Glyph.Read)
        if (expanded) Tile { Text(article.translation, lineHeight = (size * 1.55f).sp, fontSize = (size - 2).sp) }
        StudyButton(stringResource(R.string.reading_ask), { onAsk(ContextSelection(article.title, article.body, isArticle = true)) },
            Modifier.fillMaxWidth(), enabled = available, icon = Glyph.Ai)
    }
    if (options) WordNestSheet(stringResource(R.string.reading_mode), LocalGlass.current, { options = false }) {
        for ((value, label) in readingSizes) {
            ChoiceRow(stringResource(label), selected = value == size,
                onSelect = { update(prefs.copy(readingSize = value)) })
        }
        ToggleSetting(R.string.reading_highlight, prefs.highlight) { update(prefs.copy(highlight = it)) }
    }
    if (deleting) WordNestSheet(stringResource(R.string.reading_delete), LocalGlass.current, { deleting = false }) {
        Text(stringResource(R.string.reading_remove))
        StudyButton(stringResource(R.string.remove), {
            deleting = false
            tutor.deleteArticle(article.id)
        }, Modifier.fillMaxWidth(), enabled = available, destructive = true)
    }
    reading.words.firstOrNull { it.id == definition }?.let { word ->
        DefinitionSheet(study, word.spelling, target = word, dismiss = { definition = null }, ask = { definition = null; onAsk(it) })
    }
    lookup?.let { spelling ->
        DefinitionSheet(study, spelling, dismiss = { lookup = null }, ask = { lookup = null; onAsk(it) })
    }
}
