package io.github.oungy.wordnest.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.Exchange
import io.github.oungy.wordnest.domain.chat.wordContext
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.ControlShape
import io.github.oungy.wordnest.ui.theme.LocalGlass
import io.github.oungy.wordnest.ui.theme.LocalOptions

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatScreen(
    modifier: Modifier, study: StudyViewModel, onSetup: () -> Unit, back: (() -> Unit)?,
) {
    val tutor = study.tutor
    val state by tutor.state.collectAsStateWithLifecycle()
    var history by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var contextOpen by rememberSaveable { mutableStateOf(false) }
    val question by tutor.question.collectAsStateWithLifecycle()
    val compact = tightLayout()
    val typing = WindowInsets.isImeVisible
    val issue = state.error.takeIf { state.errorSource == Operation.Chat || state.errorSource == Operation.Local }
    val picker = remember { FocusRequester() }
    val historyFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val options = LocalOptions.current
    val chinese = when (options.answerLanguage) {
        "zh-CN" -> true
        "en" -> false
        else -> LocalConfiguration.current.locales[0]?.language == "zh"
    }
    val config = state.service
    val active = state.operation == Operation.Chat
    val context = state.context
    val last = state.messages.lastOrNull()
    val list = rememberLazyListState()
    RestoreSheetFocus(picking || contextOpen, picker)
    RestoreSheetFocus(history, historyFocus)
    if (history) {
        History(modifier, study, state.busy) { history = false }
        return
    }
    LaunchedEffect(last?.id, issue, context) {
        // The new row may not have been measured yet. Use the data index and
        // keep the beginning of the reply visible without chasing each token.
        val count = 1 + (if (last == null) 1 else 0) + (if (state.truncated) 1 else 0) +
            state.messages.size + (if (issue == null) 0 else 1)
        list.requestScrollToItem(if (last != null || issue != null) count - 1 else 0)
    }

    Column(modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(12.dp))
        PageTitle(stringResource(R.string.tutor), back = back, maxLines = 1) {
            if (back == null || !compact) SymbolButton(Glyph.Add, stringResource(R.string.ai_new),
                { tutor.newConversation() }, enabled = !state.busy)
            SymbolButton(Glyph.Review, stringResource(R.string.ai_history), { history = true },
                Modifier.focusRequester(historyFocus), enabled = !state.busy)
            SymbolButton(Glyph.Settings, stringResource(R.string.service_config), onSetup)
        }
        LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item("context") {
                if (context.content.isEmpty() && last == null) {
                    Tile(inset = 0.dp) {
                        ActionRow(stringResource(R.string.ai_context), { picking = true }, Modifier.focusRequester(picker),
                            detail = stringResource(R.string.ai_context_hint), icon = Glyph.Books, enabled = !state.busy)
                    }
                } else if (context.content.isNotEmpty()) {
                    Tile(inset = 0.dp) {
                        ActionRow(stringResource(R.string.ai_full_context), { contextOpen = true },
                            Modifier.focusRequester(picker), detail = context.label, icon = Glyph.Read)
                    }
                }
            }
            if (last == null) item("examples") {
                Tile(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Mark(Glyph.Ai, 32.dp, MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.ai_empty_title), style = MaterialTheme.typography.headlineSmall)
                    Caption(stringResource(R.string.ai_empty_body))
                    val suggestions = when {
                        context.content.isEmpty() -> listOf(R.string.ai_example1, R.string.ai_example2)
                        context.isArticle -> listOf(R.string.ai_example_article)
                        '\n' in context.content -> listOf(R.string.ai_example3)
                        else -> listOf(R.string.ai_single)
                    }
                    for (id in suggestions) {
                        val text = stringResource(id)
                        StudyButton(text, { tutor.setQuestion(text) }, Modifier.fillMaxWidth(), primary = false)
                    }
                }
            }
            if (state.truncated) item("truncated") { Caption(stringResource(R.string.ai_truncated)) }
            items(state.messages, key = { it.id }) { message ->
                MessagePair(message, tutor, active && !message.complete && message.id == last?.id) {
                    if (!state.busy && config.ready) tutor.send(message.question, chinese, options.detailedAnswers)
                }
            }
            if (issue != null) item("issue") { AiNotice(issue) }
            if (!config.ready) item("setup") {
                Tile {
                    Caption(stringResource(R.string.ai_no_key))
                    StudyButton(stringResource(R.string.service_config), onSetup, Modifier.fillMaxWidth(), icon = Glyph.Settings)
                }
            }
        }
        if (state.busy && !active) Caption(stringResource(R.string.ai_in_progress))
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = question, onValueChange = tutor::setQuestion,
                modifier = Modifier.weight(1f), shape = ControlShape, maxLines = if (compact || typing) 2 else 4,
                placeholder = { FieldLabel(stringResource(R.string.ai_prompt), stringResource(R.string.short_ask)) },
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
            )
            if (active) SymbolButton(Glyph.Stop, stringResource(R.string.stop), tutor::cancel, selected = true)
            else SymbolButton(Glyph.Send, stringResource(R.string.ai_send), {
                keyboard?.hide()
                tutor.send(question, chinese, options.detailedAnswers)
            }, enabled = !state.busy && question.isNotBlank() && config.ready, selected = true)
        }
        if (!typing) {
            Caption((config.model.takeIf { config.ready }?.plus(" · ") ?: "") + stringResource(R.string.ai_notice),
                Modifier.padding(vertical = 7.dp))
        } else Spacer(Modifier.height(8.dp))
    }
    if (picking) WordPicker(
        study.database, emptyList(), { picking = false },
        today = study.state.collectAsStateWithLifecycle().value.dashboard?.day ?: LocalDate.now(),
    ) {
        tutor.newConversation(wordContext(it), keepDraft = true)
        picking = false
    }
    if (contextOpen) {
        WordNestSheet(stringResource(R.string.ai_full_context), LocalGlass.current, { contextOpen = false }) {
            Text(context.label, style = MaterialTheme.typography.titleMedium)
            SelectionContainer { Text(context.content) }
            StudyButton(stringResource(R.string.ai_new), { tutor.newConversation(); contextOpen = false },
                Modifier.fillMaxWidth(), enabled = !state.busy)
        }
    }
}

@Composable
private fun MessagePair(message: Exchange, tutor: TutorController, streaming: Boolean, retry: () -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(Modifier.align(Alignment.End).widthIn(max = 360.dp), shape = ControlShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface) {
            SelectionContainer { Text(message.question, Modifier.padding(16.dp)) }
        }
        Tile {
            Caption(message.model, color = MaterialTheme.colorScheme.primary)
            if (streaming) Draft(tutor)
            else {
                if (message.answer.isNotEmpty()) SelectionContainer { Text(message.answer) }
                if (!message.complete) {
                    Caption(stringResource(R.string.ai_partial))
                    val state by tutor.state.collectAsStateWithLifecycle()
                    StudyButton(stringResource(R.string.try_again), retry, primary = false,
                        enabled = !state.busy && state.service.ready)
                }
            }
        }
    }
}

@Composable
private fun Draft(tutor: TutorController) {
    val draft by tutor.draft.collectAsStateWithLifecycle()
    if (draft.isEmpty()) Caption(stringResource(R.string.ai_thinking)) else Text(draft)
}

@Composable
private fun History(modifier: Modifier, study: StudyViewModel, busy: Boolean, close: () -> Unit) {
    val tutor = study.tutor
    val threads by remember { study.database.journal().history() }.collectAsStateWithLifecycle(emptyList())
    var removeId by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(onBack = close)
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { PageTitle(stringResource(R.string.ai_history), back = close) }
        if (threads.isEmpty()) item { Caption(stringResource(R.string.ai_empty)) }
        items(threads, key = { it.id }) { item ->
            Tile(inset = 0.dp) {
                Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActionRow(item.title, { tutor.openThread(item.id); close() }, Modifier.weight(1f),
                        detail = item.contextLabel.ifBlank { stringResource(R.string.ai_free) }, enabled = !busy)
                    val delete = remember { FocusRequester() }
                    RestoreSheetFocus(removeId == item.id, delete)
                    SymbolButton(Glyph.Delete, stringResource(R.string.ai_delete), { removeId = item.id },
                        Modifier.focusRequester(delete), enabled = !busy, solid = false)
                }
            }
        }
    }
    removeId?.let { id ->
        WordNestSheet(stringResource(R.string.ai_delete), LocalGlass.current, { removeId = null }) {
            Text(stringResource(R.string.ai_delete_note))
            StudyButton(stringResource(R.string.remove), { tutor.deleteThread(id); removeId = null },
                Modifier.fillMaxWidth(), enabled = !busy, destructive = true)
        }
    }
}
