package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.theme.ControlShape
import kotlinx.coroutines.launch

internal data class SelectionOption(
    val id: String,
    val title: String,
    val description: String,
    val enabled: Boolean = true,
    val progress: String? = null,
)

@Composable
internal fun SelectionSheet(
    title: String,
    options: List<SelectionOption>,
    selection: List<String>,
    canConfirm: Boolean,
    useGlass: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    searchLabel: String = stringResource(R.string.search_books),
    emptyLabel: String = stringResource(R.string.no_books_found),
    error: String? = null,
    footer: String? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val inputMode = LocalInputModeManager.current
    // Saving thousands of UUID strings can overflow the Activity's state bundle.
    // Positions are compact, and can only be restored against the same ID sequence.
    val saver = remember(options) {
        val ids = options.map { it.id }
        val signature = ids.hashCode()
        Saver<Set<String>, IntArray>(
            save = { chosen -> (listOf(signature) + ids.indices.filter { ids[it] in chosen }).toIntArray() },
            restore = { encoded ->
                if (encoded.firstOrNull() != signature) null
                else encoded.drop(1).mapNotNull { ids.getOrNull(it) }.toSet()
            },
        )
    }
    var draft by rememberSaveable(stateSaver = saver) { mutableStateOf(selection.toSet()) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = query.trim()
    val visible = remember(options, search) {
        if (search.isBlank()) options else options.filter {
            it.title.contains(search, true) || it.description.contains(search, true)
        }
    }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var target by remember { mutableStateOf<String?>(null) }
    fun moveTo(index: Int, request: Boolean = true) {
        val option = visible.getOrNull(index) ?: return
        if (request) target = option.id
        scope.launch { state.scrollToItem(index) }
    }

    WordNestSheet(
        title = title,
        useGlass = useGlass,
        onDismiss = onDismiss,
        onExpanded = {
            val first = visible.indexOfFirst { it.enabled && it.id in draft }
            moveTo(if (first < 0) visible.indexOfFirst { it.enabled } else first,
                request = inputMode.inputMode == InputMode.Keyboard)
        },
    ) {
        OutlinedTextField(
            value = query, onValueChange = { query = it.take(128); target = null; state.requestScrollToItem(0) },
            modifier = Modifier.fillMaxWidth(), label = { FieldLabel(searchLabel, stringResource(R.string.short_search)) },
            shape = ControlShape, singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        )
        if (visible.isEmpty()) Caption(emptyLabel, Modifier.padding(vertical = 12.dp))
        LazyColumn(
            Modifier.fillMaxWidth().heightIn(max = with(LocalDensity.current) {
                LocalWindowInfo.current.containerSize.height.toDp() * .44f
            }),
            state = state, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(visible, key = { _, it -> it.id }) { index, option ->
                val requester = remember { FocusRequester() }
                LaunchedEffect(target, option.id) {
                    if (target == option.id) {
                        requester.requestFocus()
                        target = null
                    }
                }
                ChoiceRow(
                    title = option.title,
                    description = listOfNotNull(option.description.takeIf { it.isNotBlank() }, option.progress)
                        .joinToString("\n").ifBlank { null },
                    enabled = option.enabled,
                    multiple = true,
                    selected = option.id in draft,
                    onSelect = { draft = if (option.id in draft) draft - option.id else draft + option.id },
                    modifier = Modifier.focusRequester(requester).onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        val next = when (event.key) {
                            Key.DirectionUp -> (index - 1 downTo 0).firstOrNull { visible[it].enabled }
                            Key.DirectionDown -> (index + 1 until visible.size).firstOrNull { visible[it].enabled }
                            Key.MoveHome -> visible.indexOfFirst { it.enabled }
                            Key.MoveEnd -> visible.indexOfLast { it.enabled }
                            else -> null
                        } ?: return@onPreviewKeyEvent false
                        moveTo(next)
                        true
                    },
                )
            }
        }
        if (footer != null) Caption(footer)
        if (error != null) Notice(error, true)
        StudyButton(
            label = stringResource(R.string.selection_count, draft.size),
            modifier = Modifier.fillMaxWidth(),
            enabled = canConfirm && (draft.isNotEmpty() || selection.isNotEmpty()),
            onClick = { keyboard?.hide(); onConfirm(draft.toSet()) },
        )
    }
}
