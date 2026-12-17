package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.oungy.wordnest.ui.theme.ControlShape

@Composable
internal fun StudyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    icon: Glyph? = null,
    destructive: Boolean = false,
    compact: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val fill = when {
        destructive -> colors.errorContainer
        primary -> colors.onSurface
        else -> colors.surfaceContainerHigh
    }
    val ink = when {
        destructive -> colors.onErrorContainer
        primary -> colors.surface
        else -> colors.onSurface
    }
    Button(
        onClick, modifier.heightIn(min = 50.dp).focusProperties { canFocus = enabled }, enabled,
        shape = ControlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill, contentColor = ink, disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.onSurfaceVariant,
        ),
        contentPadding = if (compact) PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            else PaddingValues(horizontal = 17.dp, vertical = 12.dp),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = if (primary) 2.dp else 1.dp, focusedElevation = 3.dp,
            hoveredElevation = 3.dp, pressedElevation = 0.dp, disabledElevation = 0.dp,
        ),
        border = when {
            focused -> BorderStroke(2.dp, if (primary || destructive) ink else colors.primary)
            !primary && enabled && !destructive -> BorderStroke(1.dp, colors.outlineVariant)
            else -> null
        },
        interactionSource = source,
    ) {
        if (icon != null) {
            Mark(icon, 19.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(label, textAlign = TextAlign.Center, style = if (compact && tightLayout()) {
            MaterialTheme.typography.labelMedium
        } else MaterialTheme.typography.labelLarge)
    }
}
