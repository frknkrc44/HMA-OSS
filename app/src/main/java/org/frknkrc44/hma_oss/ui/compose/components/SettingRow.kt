package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/** Trailing control of a [SettingRow]. */
sealed interface SettingRowTrailing {
    data object None : SettingRowTrailing
    data object Chevron : SettingRowTrailing

    /** The whole row toggles the switch and is exposed as a switch. */
    data class Switch(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit) : SettingRowTrailing
}

/**
 * Preference-style row: optional icon, title, summary and trailing control.
 * For [SettingRowTrailing.Switch] the row is toggleable and [onClick] is ignored.
 */
@Composable
fun SettingRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    icon: Painter? = null,
    trailing: SettingRowTrailing = SettingRowTrailing.None,
    enabled: Boolean = true,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val interaction = when {
        trailing is SettingRowTrailing.Switch -> Modifier.toggleable(
            value = trailing.checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = trailing.onCheckedChange,
        )
        onClick != null -> Modifier.clickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = onClickLabel,
            onClick = onClick,
        )
        else -> Modifier
    }
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (summary == null) HmaDimens.RowMinHeightOneLine else HmaDimens.RowMinHeightTwoLines)
            .then(interaction)
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val contentAlpha = if (enabled) 1f else 0.38f
        if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier
                    .size(HmaDimens.IconSize)
                    .alpha(contentAlpha),
            )
            Spacer(Modifier.width(RowHorizontalGap + 8.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .alpha(contentAlpha),
        ) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        when (trailing) {
            SettingRowTrailing.None -> Unit
            SettingRowTrailing.Chevron -> {
                Spacer(Modifier.width(RowHorizontalGap))
                TrailingChevron()
            }
            is SettingRowTrailing.Switch -> {
                Spacer(Modifier.width(RowHorizontalGap))
                Switch(checked = trailing.checked, onCheckedChange = null, enabled = enabled)
            }
        }
    }
}

@HmaPreviews
@Composable
private fun SettingRowPreview() {
    HmaTheme {
        Surface {
            Column {
                var checked by remember { mutableStateOf(true) }
                SettingRow(
                    title = "Pure black theme",
                    summary = "Use black surfaces in dark mode",
                    icon = painterResource(R.drawable.outline_dark_mode_24),
                    trailing = SettingRowTrailing.Switch(checked) { checked = it },
                )
                SettingRow(
                    title = "Language",
                    summary = "System default",
                    icon = painterResource(R.drawable.outline_language_24),
                    trailing = SettingRowTrailing.Chevron,
                    onClick = {},
                )
                SettingRow(
                    title = "Detailed logs",
                    summary = "Unavailable while the service is stopped",
                    enabled = false,
                    trailing = SettingRowTrailing.Switch(false) {},
                )
            }
        }
    }
}
