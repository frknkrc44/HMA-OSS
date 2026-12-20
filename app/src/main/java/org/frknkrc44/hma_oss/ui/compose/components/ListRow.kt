package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Row for a hide/allow list or smart list: type icon, name and a usage line such as
 * "12 apps · used by 3".
 *
 * @param smart draws the type icon with tertiary colors, matching smart-list chips.
 * @param selected highlights the row whose detail is shown in a list-detail layout.
 */
@Composable
fun ListRow(
    title: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClickLabel: String? = null,
    smart: Boolean = false,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectedRow(selected, colors.secondaryContainer)
            .heightIn(min = if (subtitle == null) HmaDimens.RowMinHeightOneLine else HmaDimens.RowMinHeightTwoLines)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIcon(
            painter = icon,
            container = if (smart) colors.tertiaryContainer else colors.secondaryContainer,
            content = if (smart) colors.onTertiaryContainer else colors.onSecondaryContainer,
        )
        Spacer(Modifier.width(RowHorizontalGap))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(RowHorizontalGap))
            TrailingChevron()
        }
    }
}

@HmaPreviews
@Composable
private fun ListRowPreview() {
    HmaTheme {
        Surface {
            Column {
                ListRow(
                    title = "Banking apps",
                    subtitle = "12 apps · used by 3",
                    icon = painterResource(HmaIcons.HideList),
                    onClick = {},
                )
                ListRow(
                    title = "Root & modding",
                    subtitle = "Smart list · 5 apps",
                    icon = painterResource(HmaIcons.SmartList),
                    smart = true,
                    onClick = {},
                )
            }
        }
    }
}
