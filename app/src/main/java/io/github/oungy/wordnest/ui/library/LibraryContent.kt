package io.github.oungy.wordnest.ui.library

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.*
import io.github.oungy.wordnest.data.wordpacks.decodeReference
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.*
import io.github.oungy.wordnest.ui.theme.*
import kotlinx.coroutines.launch

internal enum class LibraryGroup(@get:StringRes val title: Int, @get:StringRes val empty: Int, val icon: Glyph) {
    Saved(R.string.library_saved, R.string.library_empty_saved, Glyph.Heart),
    Mistaken(R.string.library_mistaken, R.string.library_empty_mistaken, Glyph.Review),
    Learned(R.string.library_learned, R.string.library_empty_learned, Glyph.Leaf),
    Mastered(R.string.library_mastered, R.string.library_empty_mastered, Glyph.Check),
    All(R.string.library_all, R.string.library_empty_all, Glyph.Search);

    fun contains(entry: LibraryWord): Boolean = when (this) {
        Saved -> entry.saved
        Mistaken -> entry.mistaken
        Learned -> entry.learned
        Mastered -> entry.mastered
        All -> true
    }
}

@Composable
internal fun LibraryHome(
    snapshot: LibrarySnapshot,
    onGroup: (LibraryGroup) -> Unit,
    onNotebook: (String) -> Unit,
    onCreate: () -> Unit,
    onImport: () -> Unit,
    onBooks: () -> Unit,
    onBrowse: () -> Unit,
    focusTarget: @Composable (String) -> Modifier,
) {
    val counts = remember(snapshot) { LibraryGroup.entries.associateWith { snapshot.words.count(it::contains) } }
    Tile(inset = 0.dp, gap = 0.dp) {
        ActionRow(stringResource(R.string.library_search_words), { onGroup(LibraryGroup.All) },
            focusTarget(LibraryGroup.All.name), icon = Glyph.Search,
            detail = stringResource(R.string.lookup_hint, wordCount(snapshot.words.size)))
        Line()
        ActionRow(stringResource(R.string.browse_books), onBrowse, focusTarget("shelf"),
            detail = stringResource(R.string.browse_detail), icon = Glyph.Read)
    }
    SectionLabel(stringResource(R.string.library_records))
    Tile(inset = 0.dp, gap = 0.dp) {
        LibraryGroup.entries.filter { it != LibraryGroup.All }.forEachIndexed { i, group ->
            if (i > 0) Line()
            ActionRow(stringResource(group.title), { onGroup(group) }, focusTarget(group.name),
                icon = group.icon, value = counts.getValue(group).toString(), warm = i < 2)
        }
    }
    SectionLabel(stringResource(R.string.library_notebooks))
    val memberships = remember(snapshot.memberships) { snapshot.memberships.groupingBy { it.notebookId }.eachCount() }
    Tile(inset = 0.dp, gap = 0.dp) {
        ActionRow(stringResource(R.string.library_create), onCreate, focusTarget("create"),
            if (snapshot.notebooks.isEmpty()) stringResource(R.string.library_empty_notebooks) else null,
            icon = Glyph.Add)
        snapshot.notebooks.forEach { book ->
            Line()
            ActionRow(book.name, { onNotebook(book.id) }, focusTarget(book.id), icon = Glyph.Note,
                value = (memberships[book.id] ?: 0).toString())
        }
    }
    SectionLabel(stringResource(R.string.library_local_dictionary))
    Tile(inset = 0.dp, gap = 0.dp) {
        ActionRow(stringResource(R.string.choose_book), onBooks, focusTarget("books").bookPickerTrigger(), icon = Glyph.Books)
        Line()
        ActionRow(stringResource(R.string.import_book), onImport, focusTarget("import"), icon = Glyph.Download)
    }
}

@Composable
internal fun DictionaryCard(word: StudyWord) {
    val chinese = LocalConfiguration.current.locales[0]?.language == "zh"
    val speech = rememberOfflinePronunciation()
    Tile {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            if (word.partOfSpeech.isNotEmpty()) Caption(word.partOfSpeech)
            if (word.uk.isNotBlank()) Caption(stringResource(R.string.uk_us, word.uk, word.us))
            SpeakButton(word.spelling, SpeechPart.Word, speech)
        }
        PronunciationNotice(speech)
        Text(word.definitionForLocale(), style = MaterialTheme.typography.titleLarge)
        if (chinese && word.definition != word.chineseDefinition) Caption(word.definition)
        if (word.example.isNotBlank()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(highlightExampleWord(word.example, word.spelling),
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif))
            if (chinese && word.chineseExample.isNotBlank()) Caption(word.chineseExample)
            SpeakButton(word.example, SpeechPart.Example, speech)
        }
        Usage(word, speech)
    }
}

@Composable
internal fun Usage(word: StudyWord, speech: OfflinePronunciation?) {
    val chinese = LocalConfiguration.current.locales[0]?.language == "zh"
    if (word.phrases.isNotBlank()) {
        SectionLabel(stringResource(R.string.collocations))
        Text(word.phrases.split(" · ").joinToString("\n") { if (chinese) it.replace("｜", "   ") else it.substringBefore("｜") })
    }
    if (word.tip.isNotBlank() && chinese) {
        SectionLabel(stringResource(R.string.usage_tip))
        Caption(word.tip)
    }
    if (word.reference.isEmpty()) return
    var expanded by rememberSaveable(word.id) { mutableStateOf(false) }
    StudyButton(stringResource(if (expanded) R.string.reference_close else R.string.reference_open), {
        if (expanded && speech?.playing == SpeechPart.FurtherExample) speech.stop()
        expanded = !expanded
    }, Modifier.fillMaxWidth(), primary = false, icon = Glyph.Read)
    if (!expanded) return
    val details = remember(word.reference) { decodeReference(word.reference) }
    if (details == null) {
        Notice(stringResource(R.string.study_load_error), true)
        return
    }
    SectionLabel(stringResource(R.string.reference_example))
    Text(highlightExampleWord(details.example, word.spelling),
        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Serif))
    if (chinese) Caption(details.translation)
    SpeakButton(details.example, SpeechPart.FurtherExample, speech)
    if (details.senses.isNotEmpty()) {
        SectionLabel(stringResource(R.string.reference_senses))
        details.senses.forEach { sense ->
            Column {
                Text(sense.part + "   " + if (chinese) sense.zh else sense.en, style = MaterialTheme.typography.titleMedium)
                if (chinese) Caption(sense.en)
            }
        }
    }
    for ((label, values) in listOf(
        R.string.reference_family to details.family,
        R.string.reference_syn to details.synonyms,
        R.string.reference_ant to details.antonyms,
    )) {
        if (values.isNotEmpty()) {
            SectionLabel(stringResource(label))
            Text(values.joinToString("  ·  "))
        }
    }
    Caption(stringResource(R.string.book_atlas))
}

@Composable
internal fun PersonalNote(id: String, dao: JournalDao) {
    val note by remember(id) { dao.note(id) }.collectAsStateWithLifecycle(initialValue = null)
    val focus = remember { FocusRequester() }
    var editing by remember { mutableStateOf(false) }
    RestoreSheetFocus(editing, focus)
    Tile {
        Text(stringResource(R.string.notes_title), style = MaterialTheme.typography.titleMedium)
        if (!note.isNullOrEmpty()) Text(note.orEmpty())
        StudyButton(stringResource(R.string.notes_action), { editing = true },
            Modifier.focusRequester(focus), primary = false, icon = Glyph.Pen)
    }
    if (editing) {
        val scope = rememberCoroutineScope()
        var body by rememberSaveable { mutableStateOf(note.orEmpty()) }
        var failed by remember { mutableStateOf(false) }
        var saving by remember { mutableStateOf(false) }
        fun save() {
            saving = true
            scope.launch {
                try {
                    if (body.isBlank()) dao.deleteNote(id) else dao.writeNote(WordNote(id, body.trim()))
                    editing = false
                } catch (_: android.database.SQLException) { failed = true }
                finally { saving = false }
            }
        }
        WordNestSheet(stringResource(R.string.notes_title), LocalGlass.current, { if (!saving) editing = false }) {
            OutlinedTextField(value = body, onValueChange = { if (it.length <= 2000) body = it },
                shape = ControlShape, minLines = 3, maxLines = 8, enabled = !saving, modifier = Modifier.fillMaxWidth(),
                label = { FieldLabel(stringResource(R.string.notes_hint)) },
                supportingText = { Text(stringResource(R.string.notes_limit)) })
            if (failed) Notice(stringResource(R.string.study_save_error), true)
            val clearing = body.isBlank() && !note.isNullOrBlank()
            StudyButton(stringResource(if (clearing) R.string.notes_clear else R.string.library_save_name),
                ::save, Modifier.fillMaxWidth(), enabled = !saving && body.trim() != note.orEmpty(), destructive = clearing)
        }
    }
}

@Composable
internal fun StudyWord.definitionForLocale(): String =
    if (LocalConfiguration.current.locales[0]?.language == "zh") chineseDefinition else definition

@Composable
internal fun wordCount(count: Int): String = pluralStringResource(R.plurals.library_word_count, count, count)
