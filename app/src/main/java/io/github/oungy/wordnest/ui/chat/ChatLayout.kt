package io.github.oungy.wordnest.ui.chat

import android.os.Build
import android.view.WindowManager.LayoutParams
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.ControlShape

// On R+ the IME insets are delivered directly. Let the footer move the editor without
// also letting the window pan the whole conversation to the cursor on a rapid re-open.
// Older releases rely on adjustResize to supply the IME height.
@Composable
internal fun ChatKeyboardWindow() {
    val window = LocalActivity.current?.window ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        DisposableEffect(window) {
            val previous = window.attributes.softInputMode
            window.setSoftInputMode((previous and LayoutParams.SOFT_INPUT_MASK_ADJUST.inv()) or
                LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            onDispose { window.setSoftInputMode(previous) }
        }
    }
}

// Keep the header before the editor in the focus order. When the IME leaves less than
// a single touch target, skip placing the viewport instead of showing clipped actions.
internal fun Modifier.chatViewport(): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    layout(content.width, content.height) {
        if (content.height >= 48.dp.roundToPx()) content.placeRelative(0, 0)
    }
}

// Both children are measured in the same pass. The larger one reserves space below the
// composer. System bars have already been consumed by the host, so only the remaining IME
// height counts. Keep the footer at the screen edge while the keyboard uncovers it.
@Composable
internal fun ChatFooter(navigation: (@Composable (Boolean) -> Unit)?, showNotice: Boolean = true) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val system = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    val covered by remember(ime, system, density) {
        derivedStateOf { ime.getBottom(density) > system.getBottom(density) }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        Spacer(Modifier.padding(top = 8.dp).windowInsetsBottomHeight(ime))
        Column(
            modifier = if (covered) Modifier.clearAndSetSemantics {} else Modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showNotice) {
                Text(
                    stringResource(R.string.ai_notice),
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall.copy(lineBreak = LineBreak.Heading),
                )
            }
            navigation?.invoke(!covered)
        }
    }
}

@Composable
internal fun ChatComposer(
    question: String, state: TutorState, tutor: TutorController, shortWindow: Boolean, send: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val active = state.operation == Operation.Chat
    val compact = tightLayout()
    if (state.busy && !active) Caption(stringResource(R.string.ai_in_progress))
    Row(Modifier.fillMaxWidth().padding(top = if (shortWindow) 2.dp else 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = question, onValueChange = tutor::setQuestion,
            modifier = Modifier.weight(1f).onPreviewKeyEvent {
                if (it.key != Key.Escape) return@onPreviewKeyEvent false
                if (it.type == KeyEventType.KeyDown) keyboard?.hide()
                true
            },
            shape = ControlShape,
            maxLines = when {
                shortWindow -> 1
                compact -> 2
                else -> 4
            },
            placeholder = { FieldLabel(stringResource(R.string.ai_prompt), stringResource(R.string.short_ask)) },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = colors.surfaceContainer, focusedContainerColor = colors.surfaceContainer,
                unfocusedBorderColor = colors.outlineVariant,
            ),
        )
        if (active) SymbolButton(Glyph.Stop, stringResource(R.string.stop), tutor::cancel, selected = true)
        else SymbolButton(Glyph.Send, stringResource(R.string.ai_send), {
            keyboard?.hide()
            send()
        }, enabled = !state.busy && question.isNotBlank() && state.service.ready, selected = true)
    }
}
