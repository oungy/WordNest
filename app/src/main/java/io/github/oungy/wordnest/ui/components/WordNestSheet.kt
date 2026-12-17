package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.theme.SheetShape
import kotlinx.coroutines.flow.first

internal val LocalSheetVisibility = staticCompositionLocalOf<(Boolean) -> Unit> { {} }

@Composable
internal fun RestoreSheetFocus(open: Boolean, requester: FocusRequester) {
    var returning by remember { mutableStateOf(false) }
    val window = LocalWindowInfo.current.isWindowFocused
    val mode = LocalInputModeManager.current
    LaunchedEffect(open, window) {
        if (open) returning = true
        else if (returning && window) {
            if (mode.inputMode == InputMode.Keyboard) requester.requestFocus()
            returning = false
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WordNestSheet(
    title: String,
    useGlass: Boolean,
    onDismiss: () -> Unit,
    onExpanded: suspend () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val visibility = LocalSheetVisibility.current
    DisposableEffect(Unit) {
        visibility(true)
        onDispose { visibility(false) }
    }
    val sheetFocus = remember { FocusRequester() }
    val colors = MaterialTheme.colorScheme
    val keyboard = LocalSoftwareKeyboardController.current
    val dismiss = {
        keyboard?.hide()
        onDismiss()
    }
    // Modal windows install their own Android locals. Keep the app's language override
    // inside the sheet, including dynamically composed rows and validation messages.
    val localized = LocalContext.current
    val configuration = LocalConfiguration.current
    ModalBottomSheet(
        onDismissRequest = dismiss,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = colors.surfaceContainerHigh.copy(alpha = if (useGlass) 0.96f else 1f),
        contentColor = colors.onSurface,
        scrimColor = Color.Black.copy(alpha = 0.39f),
    ) {
        CompositionLocalProvider(LocalContext provides localized, LocalConfiguration provides configuration) {
            val inputMode = LocalInputModeManager.current
            // Handle Escape as soon as the dialog is attached, even during the opening animation.
            LaunchedEffect(sheetState) {
                sheetFocus.requestFocus()
                snapshotFlow { sheetState.currentValue }.first { it == SheetValue.Expanded }
                onExpanded()
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent {
                        if (it.type == KeyEventType.KeyDown && it.key == Key.Escape) {
                            inputMode.requestInputMode(InputMode.Keyboard)
                            dismiss()
                            true
                        } else {
                            false
                        }
                    }
                    .focusRequester(sheetFocus)
                    .focusable()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                    SymbolButton(Glyph.Close, stringResource(R.string.cancel), dismiss, solid = false)
                }
                content()
            }
        }
    }
}
