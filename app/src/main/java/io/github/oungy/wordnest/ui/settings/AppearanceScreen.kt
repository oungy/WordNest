package io.github.oungy.wordnest.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oungy.wordnest.BuildConfig
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.data.local.settings.AppearancePreferences
import io.github.oungy.wordnest.data.local.settings.ThemeMode
import io.github.oungy.wordnest.data.local.settings.Accent
import io.github.oungy.wordnest.ui.theme.LocalNight
import io.github.oungy.wordnest.ui.theme.palette
import io.github.oungy.wordnest.ui.components.*
import io.github.oungy.wordnest.ui.theme.ControlShape
import io.github.oungy.wordnest.ui.theme.LocalGlass
import io.github.oungy.wordnest.ui.theme.LocalOptions

internal enum class SettingsPage { Main, Display, Service, Data, Credits }

@Composable
internal fun SettingsScreen(
    modifier: Modifier, onBack: () -> Unit, open: (SettingsPage) -> Unit, saveFailed: Boolean,
    update: (AppearancePreferences) -> Unit,
) {
    val options = LocalOptions.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle(stringResource(R.string.settings), back = onBack)
        if (saveFailed) Notice(stringResource(R.string.settings_save_failed), true)
        Tile(inset = 0.dp, gap = 0.dp) {
            ActionRow(stringResource(R.string.screen_appearance), { open(SettingsPage.Display) }, icon = Glyph.TextSize,
                detail = stringResource(R.string.appearance) + " · " + stringResource(R.string.display_language) +
                    " · " + stringResource(R.string.reading_size))
            Line()
            ActionRow("DeepSeek", { open(SettingsPage.Service) }, icon = Glyph.Ai,
                detail = stringResource(R.string.privacy_ai))
        }
        SectionLabel(stringResource(R.string.screen_learning))
        Tile(inset = 0.dp, gap = 0.dp) {
            ChooseSetting(stringResource(R.string.voice_setting),
                linkedMapOf("" to R.string.voice_default, "US" to R.string.voice_us, "GB" to R.string.voice_uk),
                options.voice, stringResource(R.string.voice_description)) { update(options.copy(voice = it)) }
            Line()
            ToggleSetting(R.string.auto_speak, options.autoSpeak, R.string.auto_speak_note) {
                update(options.copy(autoSpeak = it))
            }
            Line()
            ReminderSetting { update(options.copy(reminderMinutes = it)) }
        }
        SectionLabel(stringResource(R.string.screen_data))
        Tile(inset = 0.dp, gap = 0.dp) {
            ActionRow(stringResource(R.string.backup_title), { open(SettingsPage.Data) },
                detail = stringResource(R.string.import_book), icon = Glyph.Download)
            Line()
            ActionRow(stringResource(R.string.screen_about), { open(SettingsPage.Credits) },
                icon = Glyph.Leaf, detail = "WordNest  " + BuildConfig.VERSION_NAME)
        }
    }
}

@Composable
internal fun AppearanceScreen(
    modifier: Modifier, onBack: () -> Unit, saveFailed: Boolean, update: (AppearancePreferences) -> Unit,
) {
    val options = LocalOptions.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        PageTitle(stringResource(R.string.screen_appearance), back = onBack)
        if (saveFailed) Notice(stringResource(R.string.settings_save_failed), true)
        if (options.accent != Accent.Tide || options.landscape) {
            Tile(color = MaterialTheme.colorScheme.surfaceContainer, inset = 16.dp) {
                Caption(stringResource(R.string.new_look_note))
                StudyButton(stringResource(R.string.new_look), {
                    update(options.copy(accent = Accent.Tide, landscape = false))
                }, Modifier.fillMaxWidth())
            }
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            ChooseSetting(stringResource(R.string.theme_label),
                linkedMapOf(ThemeMode.System to R.string.theme_system, ThemeMode.Light to R.string.theme_light,
                    ThemeMode.Dark to R.string.theme_dark), options.theme) { update(options.copy(theme = it)) }
            Line()
            ChooseSetting(stringResource(R.string.accent),
                linkedMapOf(Accent.Tide to R.string.tide, Accent.Pine to R.string.pine, Accent.Berry to R.string.berry),
                options.accent) { update(options.copy(accent = it)) }
            Line()
            ChooseSetting(stringResource(R.string.display_language),
                linkedMapOf("" to R.string.language_system, "zh-CN" to R.string.language_chinese,
                    "en" to R.string.language_english), options.language) { update(options.copy(language = it)) }
            Line()
            ToggleSetting(R.string.landscape, options.landscape) { update(options.copy(landscape = it)) }
            Line()
            ToggleSetting(R.string.reduce_transparency, options.reduceTransparency, R.string.reduce_transparency_description) {
                update(options.copy(reduceTransparency = it))
            }
        }
        SectionLabel(stringResource(R.string.reading))
        Tile {
            Text("The first train travels north, past the lake and into the hills.",
                fontFamily = FontFamily.Serif, fontSize = options.readingSize.sp,
                lineHeight = (options.readingSize * 1.6f).sp)
        }
        Tile(inset = 0.dp, gap = 0.dp) {
            ChooseSetting(stringResource(R.string.reading_size), readingSizes, options.readingSize) {
                update(options.copy(readingSize = it))
            }
            Line()
            ToggleSetting(R.string.reading_highlight, options.highlight) { update(options.copy(highlight = it)) }
        }
    }
}

internal val readingSizes = linkedMapOf(17 to R.string.reading_small, 19 to R.string.reading_normal, 23 to R.string.reading_large)

@Composable
internal fun ToggleSetting(
    label: Int, value: Boolean, detail: Int? = null, change: (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, ControlShape) else Modifier)
            .toggleable(value, role = Role.Switch, onValueChange = change)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
            if (detail != null) Caption(stringResource(detail))
        }
        Switch(checked = value, onCheckedChange = null)
    }
}

@Composable
internal fun <T> ChooseSetting(
    title: String, choices: Map<T, Int>, current: T, description: String? = null, select: (T) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    RestoreSheetFocus(open, focus)
    ActionRow(title, { open = true }, Modifier.focusRequester(focus), detail = stringResource(choices.getValue(current)))
    if (open) {
        WordNestSheet(title, LocalGlass.current, { open = false }) {
            if (description != null) Caption(description)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((value, label) in choices) {
                    ChoiceRow(stringResource(label), current == value, { open = false; select(value) }) {
                        if (value is Accent) {
                            Box(Modifier.size(20.dp).background(palette(LocalNight.current, value).primary, CircleShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun CreditsScreen(modifier: Modifier, onBack: () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(stringResource(R.string.screen_about), back = onBack)
        Tile {
            Text("WordNest  " + BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleLarge)
            Caption(stringResource(R.string.screen_about_text))
            Text(stringResource(R.string.privacy_ai), style = MaterialTheme.typography.titleMedium)
            Caption(stringResource(R.string.privacy_detail))
            Line()
            Text(stringResource(R.string.code_license), style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Text("https://github.com/oungy/WordNest", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
        SectionLabel(stringResource(R.string.screen_sources))
        Tile {
            Text(stringResource(R.string.credit_main), style = MaterialTheme.typography.titleMedium)
            Text("Word Atlas contributors — CC BY 4.0")
            Caption(stringResource(R.string.credit_note))
            SelectionContainer {
                Text("https://github.com/designfuchen/word-atlas\nhttps://creativecommons.org/licenses/by/4.0/",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Line()
            Caption(stringResource(R.string.credit_local))
            Caption(stringResource(R.string.credit_user))
        }
    }
}
