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
)

@Composable
internal fun SelectionSheet(
    title: String,
    options: List<SelectionOption>,
    selection: List<String>,
    canConfirm: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    searchLabel: String,
    emptyLabel: String,
    error: String? = null,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val inputMode = LocalInputModeManager.current
    val saver = selectionSaver(options.map { it.id })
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
    fun moveTo(index: Int) {
        val option = visible.getOrNull(index) ?: return
        target = option.id
        scope.launch { state.scrollToItem(index + 1) }
    }

    WordNestPicker(title, onDismiss, actions = {
        StudyButton(
            label = stringResource(R.string.selection_count, draft.size),
            modifier = Modifier.fillMaxWidth(),
            enabled = canConfirm && (draft.isNotEmpty() || selection.isNotEmpty()),
            onClick = { keyboard?.hide(); onConfirm(draft.toSet()) },
        )
    }) {
        LaunchedEffect(Unit) {
            if (inputMode.inputMode == InputMode.Keyboard) {
                val first = visible.indexOfFirst { it.enabled && it.id in draft }
                if (first >= 0) moveTo(first)
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it.take(128); target = null; state.requestScrollToItem(0) },
                    modifier = Modifier.fillMaxWidth(), label = { FieldLabel(searchLabel, stringResource(R.string.short_search)) },
                    shape = ControlShape, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                )
                if (visible.isEmpty()) Caption(emptyLabel, Modifier.padding(vertical = 12.dp))
                if (error != null) Notice(error, true)
            }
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
                    description = option.description.ifBlank { null },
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
    }
}

// Saving thousands of UUID strings can overflow the Activity's state bundle.
// Positions are compact, and can only be restored against the same ID sequence.
@Composable
internal fun selectionSaver(ids: List<String>) = remember(ids) {
    val signature = ids.hashCode()
    Saver<Set<String>, IntArray>(
        save = { chosen ->
            // New books are installed in the draft's iteration order, including after rotation.
            val positions = ids.withIndex().associate { it.value to it.index }
            (listOf(signature) + chosen.mapNotNull(positions::get)).toIntArray()
        },
        restore = { encoded ->
            if (encoded.firstOrNull() != signature) null
            else encoded.drop(1).mapNotNull { ids.getOrNull(it) }.toSet()
        },
    )
}
