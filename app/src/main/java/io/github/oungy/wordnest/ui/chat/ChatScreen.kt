package io.github.oungy.wordnest.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.study.Exchange
import io.github.oungy.wordnest.domain.chat.wordContext
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.learning.StudyViewModel
import io.github.oungy.wordnest.ui.theme.LocalGlass
import io.github.oungy.wordnest.ui.theme.LocalOptions

@Composable
internal fun ChatScreen(
    modifier: Modifier, study: StudyViewModel, onSetup: () -> Unit, back: (() -> Unit)?,
    navigation: (@Composable (Boolean) -> Unit)? = null,
) {
    val tutor = study.tutor
    val state by tutor.state.collectAsStateWithLifecycle()
    var history by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var contextOpen by rememberSaveable { mutableStateOf(false) }
    val question by tutor.question.collectAsStateWithLifecycle()
    val compact = tightLayout()
    val issue = state.error.takeIf { state.errorSource == Operation.Chat || state.errorSource == Operation.Local }
    val picker = remember { FocusRequester() }
    val historyFocus = remember { FocusRequester() }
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
    var displayedMessage by rememberSaveable { mutableStateOf<String?>(null) }
    ChatKeyboardWindow()
    RestoreSheetFocus(picking || contextOpen, picker)
    RestoreSheetFocus(history, historyFocus)
    if (history) {
        Column(modifier.fillMaxSize()) {
            History(Modifier.weight(1f), study, state.busy) { history = false }
            ChatFooter(navigation, showNotice = false)
        }
        return
    }
    LaunchedEffect(last?.id, issue) {
        // Restoring the same conversation also restores the list offset. Keep it when
        // returning from settings or history, even halfway through a long answer.
        if (issue == null && displayedMessage == last?.id) return@LaunchedEffect
        displayedMessage = last?.id
        // The new row may not have been measured yet. Use the data index and
        // keep the beginning of the reply visible without chasing each token.
        val count = 1 + (if (last == null) 1 else 0) + (if (state.truncated) 1 else 0) +
            state.messages.size + (if (issue == null) 0 else 1)
        list.requestScrollToItem(if (last != null || issue != null) count - 1 else 0)
    }

    val shortWindow = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() < 480.dp }
    val side = if (compact) 12.dp else 16.dp
    Column(modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).padding(horizontal = side)) {
            // Reserve the editor first, even when a landscape keyboard takes most of the window.
            Column(Modifier.weight(1f).chatViewport()) {
                ChatHeader(state, tutor, back, { history = true }, historyFocus, onSetup, shortWindow)
                LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(vertical = if (shortWindow) 6.dp else 14.dp),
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
                        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                Mark(Glyph.Ai, 24.dp, MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.ai_empty_title), style = MaterialTheme.typography.titleLarge)
                            }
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
                        Caption(stringResource(R.string.ai_no_key), Modifier.padding(horizontal = 4.dp))
                    }
                }
            }
            ChatComposer(question, state, tutor, shortWindow) { tutor.send(question, chinese, options.detailedAnswers) }
        }
        ChatFooter(navigation)
    }
    if (picking) WordPicker(study, emptyList(), { picking = false }) {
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
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(Modifier.align(Alignment.End).padding(start = 24.dp).widthIn(max = 420.dp),
            shape = RoundedCornerShape(21.dp, 21.dp, 5.dp, 21.dp),
            color = colors.surfaceContainer, contentColor = colors.onSurface) {
            SelectionContainer { Text(message.question, Modifier.padding(horizontal = 15.dp, vertical = 10.dp)) }
        }
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mark(Glyph.Ai, 18.dp, colors.primary)
                Text(message.model, color = colors.primary,
                    style = MaterialTheme.typography.labelLarge.copy(lineBreak = LineBreak.Heading))
            }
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
