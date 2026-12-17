package io.github.oungy.wordnest.ui.chat

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.remote.deepseek.AiIssue
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.ui.settings.ChooseSetting
import io.github.oungy.wordnest.ui.settings.ToggleSetting
import io.github.oungy.wordnest.ui.theme.LocalOptions
import io.github.oungy.wordnest.ui.theme.ControlShape
import io.github.oungy.wordnest.ui.theme.LocalGlass

@Composable
internal fun AiNotice(issue: AiIssue?) {
    if (issue == null) return
    Notice(stringResource(when (issue) {
        AiIssue.NoKey -> R.string.ai_no_key
        AiIssue.Auth -> R.string.ai_auth
        AiIssue.Balance -> R.string.ai_balance
        AiIssue.RateLimit -> R.string.ai_limit
        AiIssue.Timeout -> R.string.ai_timeout
        AiIssue.Network -> R.string.ai_network
        AiIssue.Busy -> R.string.ai_busy
        AiIssue.Request -> R.string.ai_request
        AiIssue.Invalid -> R.string.ai_invalid
        AiIssue.Interrupted -> R.string.ai_stop
        AiIssue.Storage -> R.string.ai_storage
        AiIssue.Sensitive -> R.string.ai_sensitive
    }), issue != AiIssue.NoKey && issue != AiIssue.Interrupted)
}

@Composable
internal fun ServiceScreen(
    modifier: Modifier, tutor: TutorController, onBack: () -> Unit, saveFailed: Boolean,
    update: (AppearancePreferences) -> Unit,
) {
    val options = LocalOptions.current
    val state by tutor.state.collectAsStateWithLifecycle()
    val config = state.service
    val keyboard = LocalSoftwareKeyboardController.current
    val window = LocalActivity.current?.window
    DisposableEffect(window) {
        val secure = WindowManager.LayoutParams.FLAG_SECURE
        val alreadySecure = window != null && window.attributes.flags and secure != 0
        window?.addFlags(secure)
        onDispose { if (!alreadySecure) window?.clearFlags(secure) }
    }
    // Do not put credentials in a saved instance state, clipboard, ViewModel or backing UI model.
    var input by remember { mutableStateOf("") }
    var removing by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val modelFocus = remember { FocusRequester() }
    val removeFocus = remember { FocusRequester() }
    RestoreSheetFocus(choosing, modelFocus)
    RestoreSheetFocus(removing, removeFocus)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle("DeepSeek", subtitle = stringResource(R.string.service_endpoint), back = onBack)
        if (state.busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Caption(stringResource(R.string.service_busy))
            if (state.canStop) StudyButton(stringResource(R.string.stop), tutor::cancel, primary = false)
        }
        AiNotice(state.error.takeIf { state.errorSource != Operation.Chat && state.errorSource != Operation.Reading })
        if (state.checkReply.isNotBlank()) Notice(state.checkReply)
        Tile {
            if (config.ready) Text(stringResource(R.string.key_connected), color = MaterialTheme.colorScheme.primary)
            Caption(stringResource(R.string.key_warning))
            OutlinedTextField(
                value = input, onValueChange = { if (it.length <= 512) input = it }, enabled = !state.busy,
                label = { FieldLabel(stringResource(R.string.key_label), "API Key") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), shape = ControlShape,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                visualTransformation = PasswordVisualTransformation(),
            )
            if (config.ready) Caption(stringResource(R.string.key_hold))
            StudyButton(stringResource(R.string.key_check), {
                keyboard?.hide()
                tutor.configure(input)
                input = ""
            }, Modifier.fillMaxWidth(), enabled = !state.busy && (input.isNotBlank() || config.ready))
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            ActionRow(stringResource(R.string.service_model), { choosing = true }, Modifier.focusRequester(modelFocus),
                detail = config.model.ifBlank { stringResource(R.string.service_waiting) }, icon = Glyph.Ai,
                enabled = config.ready && !state.busy)
        }
        if (config.ready) {
            Tile {
                Caption(stringResource(R.string.test_note))
                StudyButton(stringResource(R.string.test_connection), tutor::checkService,
                    Modifier.fillMaxWidth(), enabled = !state.busy, primary = false)
                StudyButton(stringResource(R.string.key_clear), { removing = true },
                    Modifier.fillMaxWidth().focusRequester(removeFocus), enabled = !state.busy, destructive = true)
            }
        }
        if (saveFailed) Notice(stringResource(R.string.settings_save_failed), true)
        Tile(inset = 0.dp, gap = 0.dp) {
            ChooseSetting(stringResource(R.string.answer_language),
                linkedMapOf("" to R.string.answer_follow, "zh-CN" to R.string.language_chinese,
                    "en" to R.string.language_english), options.answerLanguage) { update(options.copy(answerLanguage = it)) }
            Line()
            ToggleSetting(R.string.answer_detail, options.detailedAnswers, R.string.answer_detail_note) {
                update(options.copy(detailedAnswers = it))
            }
        }
        Caption(stringResource(R.string.privacy_detail))
    }
    if (choosing && config.ready) {
        WordNestSheet(stringResource(R.string.service_model), LocalGlass.current, { choosing = false }) {
            for (model in config.choices) {
                ChoiceRow(model, config.model == model, { tutor.choose(model); choosing = false })
            }
        }
    }
    if (removing && config.ready) {
        WordNestSheet(stringResource(R.string.key_clear), LocalGlass.current, { removing = false }) {
            Text(stringResource(R.string.key_clear_note))
            StudyButton(stringResource(R.string.key_clear), {
                input = ""
                removing = false
                tutor.forget()
            }, Modifier.fillMaxWidth(), destructive = true)
        }
    }
}
