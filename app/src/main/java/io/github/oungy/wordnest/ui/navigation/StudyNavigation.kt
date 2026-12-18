package io.github.oungy.wordnest.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.components.Glyph
import io.github.oungy.wordnest.ui.components.Mark
import io.github.oungy.wordnest.ui.theme.LocalGlass

internal enum class Destination(@get:StringRes val title: Int, val icon: Glyph) {
    Today(R.string.today, Glyph.Today),
    Library(R.string.library_title, Glyph.Books),
    Reading(R.string.reading, Glyph.Read),
    Tutor(R.string.tutor, Glyph.Ai),
}

@Composable
internal fun StudyNavigation(
    selected: Destination, targets: Map<Destination, FocusRequester>, enabled: Boolean, open: (Destination) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val compact = LocalDensity.current.fontScale > 1.5f
    Surface(
        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp),
        shape = RoundedCornerShape(32.dp),
        color = colors.surfaceContainerHigh.copy(alpha = if (LocalGlass.current) .92f else 1f),
        border = BorderStroke(.6.dp, colors.outlineVariant),
        shadowElevation = 5.dp,
    ) {
        Row(Modifier.padding(5.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Destination.entries.forEach { tab ->
                val active = selected == tab
                val ink = if (active) colors.primary else colors.onSurfaceVariant
                var focused by remember { mutableStateOf(false) }
                val shape = RoundedCornerShape(27.dp)
                val label = stringResource(tab.title)
                Column(
                    Modifier.weight(1f).heightIn(min = 54.dp)
                        .focusProperties { canFocus = enabled }
                        .focusRequester(targets.getValue(tab)).onFocusChanged { focused = it.isFocused }
                        .clip(shape).background(if (active) colors.surfaceContainer else Color.Transparent)
                        .then(if (focused) Modifier.border(2.dp, colors.primary, shape) else Modifier)
                        .selectable(active, enabled = enabled, role = Role.Tab, onClick = { open(tab) })
                        .semantics { if (compact) contentDescription = label }
                        .padding(vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Mark(tab.icon, 22.dp, ink)
                    if (!compact) Text(label, color = ink, fontSize = 12.sp, lineHeight = 16.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
