package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.R
import io.github.oungy.wordnest.ui.theme.PanelShape

// Original 24-unit line symbols. Parsing is cached and decoration never competes
// with the containing button's accessible label.
internal enum class Glyph(val path: String) {
    Today("M2.5 17H21.5M6 20.5H18M6 17a6 6 0 1 1 12 0M12 2V5M2 8L4 10M22 8L20 10M6 4L7 6M18 4L17 6"),
    Books("M4 5v15M8.5 3v17M13 6v14M16.5 4L21 19.5M4 7.5h4.5M4 17h4.5"),
    Read("M12 6Q7 2 2 4V18Q7 16 12 20Q17 16 22 18V4Q17 2 12 6V20"),
    Ai("M15 3Q16.3 9.7 23 11Q16.3 12.3 15 19Q13.7 12.3 7 11Q13.7 9.7 15 3ZM5 3V7M3 5H7M6 16V22M3 19H9"),
    Settings("M9.6 3L10.6 1.8H13.4L14.4 4L17 5.3L19.6 5.1L21 7.7L19.7 10L20 13L21.4 15.3L19.8 18L17 18L14.7 19.5L13.6 22H10.4L9.3 19.5L7 18L4.2 18L2.6 15.3L4 13L4 10L2.8 7.7L4.4 5.1L7 5.3L9.6 3ZM15.5 12A3.5 3.5 0 1 1 8.5 12A3.5 3.5 0 1 1 15.5 12"),
    Goal("M21 12A9 9 0 1 1 12 3M16.5 12A4.5 4.5 0 1 1 12 7.5M12 12L21 3M17 3V7H21"),
    Review("M4 9A8.6 8.6 0 1 1 4.2 16M4 4V9H9M12 7V12L15.5 14"),
    Back("M15 5L8 12L15 19"),
    Next("M9 5L16 12L9 19"),
    Arrow("M4 12H20M14 6L20 12L14 18"),
    Add("M12 4V20M4 12H20"),
    Search("M17.5 10.5A7 7 0 1 1 3.5 10.5A7 7 0 1 1 17.5 10.5M16 16L21.5 21.5"),
    Heart("M12 20.8C9 18 2 13.8 2 8.3A5.4 5.4 0 0 1 12 5.6A5.4 5.4 0 0 1 22 8.3C22 13.8 15 18 12 20.8Z"),
    Check("M4 12L9.5 17.5L20 6"),
    Note("M5 4H15L19 8V20H5ZM9 11H15M9 15H13"),
    Speaker("M3 9H7L12 5V19L7 15H3ZM16 9Q19 12 16 15M19 6Q25 12 19 18"),
    Download("M12 3V15M7 10L12 15L17 10M4 15V20H20V15"),
    Send("M12 20V4M5 11L12 4L19 11"),
    Stop("M6 6H18V18H6Z"),
    Close("M6 6L18 18M6 18L18 6"),
    Delete("M4 6H20M9 6V3H15V6M6 6L7 21H17L18 6M10 10V17M14 10V17"),
    TextSize("M2 18L6 9L10 18M4 15H8M11 18L16.5 4L22 18M13 14H20"),
    Leaf("M20 3C20 13 18 21 9 19C0 16 5 6 12 6Q16 6 20 3ZM4 22L14 11"),
    Pen("M4 16L16.5 3.5Q18 2 20 4Q22 6 20.5 7.5L8 20L3 21ZM14 6L18 10M13 21H21"),
}

@Composable
internal fun Mark(
    icon: Glyph, side: Dp = 22.dp, color: Color = LocalContentColor.current, filled: Boolean = false,
) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(Modifier.size(side)) {
        scale(size.minDimension / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            if (filled) drawPath(path, color)
            drawPath(path, color, style = Stroke(1.85f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun SymbolButton(
    icon: Glyph, label: String, action: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, selected: Boolean = false, solid: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    IconButton(
        onClick = action, enabled = enabled,
        modifier = modifier.size(48.dp).onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier)
            .semantics { contentDescription = label },
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = when {
                selected -> colors.primaryContainer
                solid -> colors.surfaceContainer
                else -> Color.Transparent
            },
            contentColor = if (selected) colors.primary else colors.onSurface,
            disabledContainerColor = if (solid) colors.surfaceVariant else Color.Transparent,
            disabledContentColor = colors.onSurfaceVariant,
        ),
    ) { Mark(icon, filled = selected && icon == Glyph.Heart) }
}

@Composable
internal fun PageTitle(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null, back: (() -> Unit)? = null,
    maxLines: Int = Int.MAX_VALUE, backModifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (back != null) SymbolButton(Glyph.Back, stringResource(R.string.go_back), back, backModifier)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = if (back == null) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() }, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Caption(subtitle)
        }
        trailing()
    }
}

@Composable
internal fun tightLayout(): Boolean = with(LocalDensity.current) {
    fontScale > 1.3f || LocalWindowInfo.current.containerSize.width.toDp() < 350.dp
}

@Composable
internal fun FieldLabel(label: String, shortLabel: String = label) {
    Text(if (tightLayout()) shortLabel else label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, modifier, color, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun SectionLabel(title: String) {
    Text(title, Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall)
}

@Composable
internal fun Tile(
    modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    inset: Dp = 18.dp, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = PanelShape, color = color, contentColor = colors.onSurface,
        border = if (color == colors.surfaceContainerHigh) BorderStroke(1.dp, colors.outlineVariant) else null) {
        Column(Modifier.padding(inset.coerceAtLeast(3.dp)), verticalArrangement = Arrangement.spacedBy(gap), content = content)
    }
}

@Composable
internal fun Line() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.6.dp,
        color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun ActionRow(
    title: String, onClick: () -> Unit, modifier: Modifier = Modifier, detail: String? = null,
    icon: Glyph? = null, value: String? = null, enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val stackValue = value != null && tightLayout()
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .focusProperties { canFocus = enabled }
            .clip(RoundedCornerShape(17.dp)).onFocusChanged { focused = it.isFocused }
            .then(if (focused) Modifier.border(2.dp, colors.primary, RoundedCornerShape(17.dp)) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(38.dp).background(colors.surfaceContainer,
                RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Mark(icon, 21.dp, if (enabled) colors.onSurface else colors.onSurfaceVariant)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant)
            if (!detail.isNullOrBlank()) Caption(detail)
            if (stackValue) Text(value, color = colors.primary, style = MaterialTheme.typography.titleMedium)
        }
        if (!stackValue && value != null) Text(value, color = colors.primary, style = MaterialTheme.typography.titleMedium)
        if (enabled) Mark(Glyph.Next, 17.dp, colors.onSurfaceVariant)
    }
}

@Composable
internal fun Notice(message: String, error: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Text(message, Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
        .background(if (error) colors.errorContainer else colors.surfaceContainer)
        .padding(14.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium, color = if (error) colors.onErrorContainer else colors.onSurface)
}
