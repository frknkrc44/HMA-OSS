package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors

/**
 * Profile row: profile icon, name, sentence summary ("Hide · 3 lists"), usage ("Used by 4 apps")
 * and an optional warning line (e.g. "Out of sync") shown with an icon and warning color.
 *
 * @param selected highlights the row whose detail is shown in a list-detail layout.
 */
@Composable
fun ProfileRow(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    usage: String? = null,
    warning: String? = null,
    onClickLabel: String? = null,
    showChevron: Boolean = true,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectedRow(selected, colors.secondaryContainer)
            .heightIn(min = HmaDimens.RowMinHeightTwoLines)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick)
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TonalIcon(
            painter = painterResource(HmaIcons.Profile),
            container = colors.primaryContainer,
            content = colors.onPrimaryContainer,
        )
        Spacer(Modifier.width(RowHorizontalGap))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (summary != null) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            if (usage != null) {
                Text(usage, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (warning != null) {
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_24),
                        contentDescription = null,
                        tint = MaterialTheme.hmaColors.warning,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(warning, style = MaterialTheme.typography.bodySmall, color = colors.onSurface)
                }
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
private fun ProfileRowPreview() {
    HmaTheme {
        Surface {
            Column {
                ProfileRow(name = "Banking", summary = "Hide · 3 lists", usage = "Used by 4 apps", onClick = {})
                ProfileRow(
                    name = "Strict",
                    summary = "Allow · 1 list",
                    usage = "Used by 1 app",
                    warning = "Out of sync",
                    onClick = {},
                )
            }
        }
    }
}
