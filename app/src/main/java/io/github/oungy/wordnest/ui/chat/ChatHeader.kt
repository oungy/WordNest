package io.github.oungy.wordnest.ui.chat

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.security.ServiceConfig
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.ControlShape
import io.github.oungy.wordnest.ui.theme.LocalGlass

@Composable
internal fun ModelSheet(
    config: ServiceConfig, busy: Boolean, choose: (String) -> Unit, dismiss: () -> Unit,
) {
    val selected = remember { FocusRequester() }
    val compact = tightLayout()
    val type = MaterialTheme.typography
    val modelStyle = if (compact) type.bodyMedium.copy(fontWeight = FontWeight.Medium) else type.titleSmall
    WordNestSheet(stringResource(if (compact) R.string.chat_model_title else R.string.service_model), LocalGlass.current, dismiss,
        onExpanded = { if (!busy) selected.requestFocus() }) {
        Caption(stringResource(R.string.service_model_note))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (model in config.choices) {
                val current = model == config.model
                ChoiceRow(model, current, {
                    if (!current) choose(model)
                    dismiss()
                }, modifier = if (current) Modifier.focusRequester(selected) else Modifier, enabled = !busy,
                    titleStyle = modelStyle.copy(lineBreak = LineBreak.Heading))
            }
        }
    }
}

// The stored ID is used for requests and historical answers. Only the header abbreviates it.
@Composable
private fun modelLabel(config: ServiceConfig, compact: Boolean): String {
    if (!config.ready) return stringResource(if (compact) R.string.chat_model_setup_short else R.string.chat_model_setup)
    return when (config.model) {
        "deepseek-flash", "deepseek-v4-flash" -> "Flash"
        "deepseek-v4-pro" -> "V4 Pro"
        "deepseek-chat" -> "Chat"
        "deepseek-reasoner" -> "Reasoner"
        else -> stringResource(R.string.chat_model_view)
    }
}

@Composable
internal fun ChatHeader(
    state: TutorState, tutor: TutorController, back: (() -> Unit)?, history: () -> Unit,
    historyFocus: FocusRequester, onSetup: () -> Unit, shortWindow: Boolean,
) {
    val config = state.service
    val compact = tightLayout()
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val input = LocalInputModeManager.current
    val backFocus = remember { FocusRequester() }
    var entered by rememberSaveable { mutableStateOf(false) }
    val modelFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var returnToModel by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var focused by remember { mutableStateOf(false) }
    fun closeInput() {
        keyboard?.hide()
        focus.clearFocus()
    }
    fun setup(fromModel: Boolean) {
        closeInput()
        returnToModel = fromModel
        onSetup()
    }
    // Older devices with a physical keyboard can transfer focus from the source
    // page to the editor. Start on Back so opening a word never starts typing.
    LaunchedEffect(Unit) {
        if (!entered && back != null && input.inputMode == InputMode.Keyboard) backFocus.requestFocus()
        entered = true
    }
    LaunchedEffect(choosing, state.busy) {
        if (!choosing && !state.busy) {
            val model = returnToModel ?: return@LaunchedEffect
            (if (model) modelFocus else settingsFocus).requestFocus()
            returnToModel = null
        }
    }

    val vertical = when {
        shortWindow -> 0.dp
        compact -> 5.dp
        else -> 10.dp
    }
    Row(Modifier.fillMaxWidth().padding(vertical = vertical),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (back != null) SymbolButton(Glyph.Back, stringResource(R.string.go_back), back,
            Modifier.focusRequester(backFocus))
        val label = stringResource(if (config.ready) R.string.service_model else R.string.chat_model_setup)
        FlowRow(
            Modifier.weight(1f).heightIn(min = 48.dp).focusRequester(modelFocus)
                .onFocusChanged { focused = it.isFocused }.clip(ControlShape)
                .then(if (focused) Modifier.border(2.dp, colors.primary, ControlShape) else Modifier)
                .clickable(enabled = !state.busy, role = Role.Button, onClickLabel = label) {
                    if (!config.ready) setup(true) else {
                        closeInput()
                        choosing = true
                    }
                }
                .padding(horizontal = 5.dp, vertical = if (shortWindow) 0.dp else 3.dp),
            maxItemsInEachRow = if (shortWindow) 2 else 1,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(stringResource(R.string.tutor), Modifier.semantics { heading() },
                style = when {
                    compact || shortWindow -> MaterialTheme.typography.titleLarge
                    back != null -> MaterialTheme.typography.headlineSmall
                    else -> MaterialTheme.typography.displaySmall
                })
            Row(Modifier.alpha(if (state.busy) .5f else 1f),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(modelLabel(config, compact), Modifier.weight(1f, fill = false),
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (config.ready) Box(Modifier.rotate(90f)) { Mark(Glyph.Next, 15.dp, colors.onSurfaceVariant) }
            }
        }
        if (back == null || !compact) SymbolButton(Glyph.Add, stringResource(R.string.ai_new),
            { closeInput(); tutor.newConversation() }, enabled = !state.busy)
        SymbolButton(Glyph.Review, stringResource(R.string.ai_history), { closeInput(); history() },
            Modifier.focusRequester(historyFocus), enabled = !state.busy)
        SymbolButton(Glyph.Settings, stringResource(R.string.service_config), { setup(false) },
            Modifier.focusRequester(settingsFocus))
    }
    if (choosing && config.ready) {
        ModelSheet(config, state.busy, tutor::choose) {
            choosing = false
            returnToModel = true
        }
    }
}
