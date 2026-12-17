package io.github.oungy.wordnest.ui.reading

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.chat.AiNotice
import io.github.oungy.wordnest.ui.chat.Operation
import io.github.oungy.wordnest.ui.chat.TutorController
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.ControlShape
import io.github.oungy.wordnest.ui.theme.LocalGlass

@Composable
internal fun PassageEditor(modifier: Modifier, tutor: TutorController, initial: String = "", close: () -> Unit) {
    val state by tutor.state.collectAsStateWithLifecycle()
    val suggestion = remember(initial) { initial.lineSequence().firstOrNull().orEmpty().take(50).trim() }
    var title by rememberSaveable { mutableStateOf(suggestion) }
    var body by rememberSaveable { mutableStateOf(initial) }
    var translation by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var tooLong by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val english = body.any { it in 'A'..'Z' || it in 'a'..'z' }
    val field = remember { FocusRequester() }
    RestoreSheetFocus(confirm, field)
    fun back() {
        if (state.operation == Operation.Local) return
        keyboard?.hide()
        val pristine = title == suggestion && body == initial && translation.isBlank()
        if (pristine || listOf(title, body, translation).all { it.isBlank() }) close() else confirm = true
    }
    BackHandler(enabled = !confirm, onBack = ::back)
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.reading_paste), back = ::back)
        Caption(stringResource(R.string.reading_paste_hint))
        OutlinedTextField(title, { title = it.take(160) }, Modifier.fillMaxWidth().focusRequester(field),
            shape = ControlShape, singleLine = true, label = { FieldLabel(stringResource(R.string.reading_title_input)) })
        OutlinedTextField(body, {
            tooLong = it.length > 6000
            if (!tooLong) body = it
        }, Modifier.fillMaxWidth(), label = { FieldLabel(stringResource(R.string.reading_body_input)) },
            shape = ControlShape, minLines = 5, maxLines = 12,
            supportingText = { Text(stringResource(R.string.reading_text_size, body.length)) })
        if (body.isNotBlank() && !english) Notice(stringResource(R.string.reading_paste_letter), true)
        OutlinedTextField(translation, {
            tooLong = it.length > 6000
            if (!tooLong) translation = it
        }, Modifier.fillMaxWidth(), label = { FieldLabel(stringResource(R.string.reading_zh_input)) },
            shape = ControlShape, minLines = 2, maxLines = 6)
        if (tooLong) Notice(stringResource(R.string.reading_paste_long), true)
        AiNotice(state.error.takeIf { state.errorSource == Operation.Local })
        StudyButton(stringResource(R.string.reading_save_local), {
            keyboard?.hide()
            tutor.savePassage(title, body, translation)
        }, Modifier.fillMaxWidth(), icon = Glyph.Read, enabled = english && title.isNotBlank() && !state.busy)
    }
    if (confirm) WordNestSheet(stringResource(R.string.reading_discard), LocalGlass.current, { confirm = false }) {
        StudyButton(stringResource(R.string.reading_discard_no), { confirm = false }, Modifier.fillMaxWidth())
        StudyButton(stringResource(R.string.reading_discard_yes), { confirm = false; close() },
            Modifier.fillMaxWidth(), destructive = true)
    }
}
