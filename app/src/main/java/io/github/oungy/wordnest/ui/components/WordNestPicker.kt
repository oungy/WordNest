package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.theme.LocalGlass
import io.github.oungy.wordnest.ui.theme.LocalNight
import io.github.oungy.wordnest.ui.theme.SheetShape

internal val LocalBookPickerOpen = compositionLocalOf { false }

@Composable
internal fun Modifier.bookPickerTrigger(): Modifier {
    val requester = remember { FocusRequester() }
    RestoreSheetFocus(LocalBookPickerOpen.current, requester)
    return focusRequester(requester)
}

// A long selection list has its own scroll state. Anchor the actions to the usable
// window even if rotation recreates it while an IME is still changing the insets.
@Composable
internal fun WordNestPicker(
    title: String,
    onDismiss: () -> Unit,
    actions: @Composable () -> Unit,
    initialFocus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visibility = LocalSheetVisibility.current
    DisposableEffect(Unit) {
        visibility(true)
        onDispose { visibility(false) }
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val dismiss = { keyboard?.hide(); onDismiss() }
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val focus = remember { FocusRequester() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        CompositionLocalProvider(LocalContext provides context, LocalConfiguration provides config) {
            val colors = MaterialTheme.colorScheme
            val view = LocalView.current
            val night = LocalNight.current
            val inputMode = LocalInputModeManager.current
            SideEffect {
                val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !night
            }
            LaunchedEffect(Unit) { (initialFocus ?: focus).requestFocus() }
            Box(Modifier.fillMaxSize().onPreviewKeyEvent {
                if (it.type != KeyEventType.KeyDown || it.key != Key.Escape) return@onPreviewKeyEvent false
                // Escape can be the first key after a touch opened the picker.
                inputMode.requestInputMode(InputMode.Keyboard)
                dismiss()
                true
            }.focusRequester(focus).focusable(), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.matchParentSize().clearAndSetSemantics { }.clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = dismiss,
                ))
                Surface(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().statusBarsPadding().imePadding()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    shape = SheetShape, contentColor = colors.onSurface,
                    color = colors.surfaceContainerHigh.copy(alpha = if (LocalGlass.current) .96f else 1f),
                ) {
                    BoxWithConstraints(Modifier.navigationBarsPadding()) {
                        val wide = maxWidth >= 480.dp && maxHeight < 440.dp
                        val short = maxHeight < 210.dp
                        Column(Modifier.heightIn(max = if (wide) maxHeight else minOf(maxHeight, 720.dp))
                            .padding(horizontal = 18.dp, vertical = if (short) 2.dp else 12.dp),
                            verticalArrangement = Arrangement.spacedBy(if (short) 2.dp else 8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(title, style = if (LocalDensity.current.fontScale > 1.3f) MaterialTheme.typography.titleMedium
                                    else MaterialTheme.typography.titleLarge, maxLines = if (short) 1 else 2,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
                                if (wide) Box(Modifier.width(162.dp)) { actions() }
                                SymbolButton(Glyph.Close, stringResource(R.string.cancel), dismiss, solid = false)
                            }
                            content()
                            if (!wide) actions()
                        }
                    }
                }
            }
        }
    }
}
