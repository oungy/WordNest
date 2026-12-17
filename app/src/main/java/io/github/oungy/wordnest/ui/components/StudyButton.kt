package io.github.oungy.wordnest.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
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
        primary -> colors.primary
        else -> colors.primaryContainer
    }
    val ink = when {
        destructive -> colors.onErrorContainer
        primary -> colors.onPrimary
        else -> colors.onPrimaryContainer
    }
    Button(
        onClick, modifier.heightIn(min = 50.dp).focusProperties { canFocus = enabled }, enabled,
        shape = ControlShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = fill, contentColor = ink, disabledContainerColor = colors.surfaceVariant,
            disabledContentColor = colors.onSurfaceVariant.copy(alpha = 0.7f),
        ),
        contentPadding = if (compact) PaddingValues(horizontal = 4.dp, vertical = 8.dp)
            else PaddingValues(horizontal = 17.dp, vertical = 12.dp),
        border = if (focused) BorderStroke(2.dp, ink) else null,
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
