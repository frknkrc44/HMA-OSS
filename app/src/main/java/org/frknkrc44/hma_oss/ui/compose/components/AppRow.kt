package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors
import org.frknkrc44.hma_oss.ui.compose.theme.packageName

/** Trailing content of an [AppRow]. */
sealed interface AppRowTrailing {
    data object None : AppRowTrailing
    data object Chevron : AppRowTrailing

    /** Selection mode: the whole row toggles and is exposed as a checkbox. */
    data class Checkbox(val checked: Boolean) : AppRowTrailing

    /** Independent switch; the row itself still opens [AppRow]'s onClick. */
    data class Switch(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
        val contentDescription: String,
    ) : AppRowTrailing
}

/**
 * Single app row: icon, label, package name (monospace, middle ellipsis) and optional summary.
 *
 * @param icon a Painter, ImageBitmap or any Coil model (e.g. the app icon Drawable).
 * @param onClickLabel accessibility label for the click action, e.g. "Open settings for <label>".
 * @param stateDescription spoken state in selection mode, e.g. "Selected".
 * @param selected highlights the row whose detail is shown in a list-detail layout.
 * @param warning short warning shown below the summary with a warning icon and color.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppRow(
    label: String,
    packageName: String,
    icon: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    trailing: AppRowTrailing = AppRowTrailing.None,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    stateDescription: String? = null,
    enabled: Boolean = true,
    selected: Boolean = false,
    warning: String? = null,
) {
    val selectable = trailing is AppRowTrailing.Checkbox
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(
                min = if (summary == null && warning == null) HmaDimens.RowMinHeightTwoLines else HmaDimens.RowMinHeightThreeLines,
            )
            .selectedRow(selected, MaterialTheme.colorScheme.secondaryContainer)
            .combinedClickable(
                enabled = enabled,
                role = if (selectable) Role.Checkbox else Role.Button,
                onClickLabel = onClickLabel,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClickLabel,
                onClick = onClick,
            )
            .semantics {
                if (trailing is AppRowTrailing.Checkbox) {
                    toggleableState = ToggleableState(trailing.checked)
                }
                if (stateDescription != null) {
                    this.stateDescription = stateDescription
                }
            }
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowImage(model = icon, size = HmaDimens.AppIconSize)
        Spacer(Modifier.width(RowHorizontalGap))
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = packageName,
                style = MaterialTheme.typography.packageName,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (warning != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning_24),
                        contentDescription = null,
                        tint = MaterialTheme.hmaColors.warning,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = warning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.hmaColors.warning,
                    )
                }
            }
        }
        when (trailing) {
            AppRowTrailing.None -> Unit
            AppRowTrailing.Chevron -> {
                Spacer(Modifier.width(RowHorizontalGap))
                TrailingChevron()
            }
            is AppRowTrailing.Checkbox -> {
                Spacer(Modifier.width(8.dp))
                Checkbox(checked = trailing.checked, onCheckedChange = null, enabled = enabled)
            }
            is AppRowTrailing.Switch -> {
                Spacer(Modifier.width(RowHorizontalGap))
                Switch(
                    checked = trailing.checked,
                    onCheckedChange = trailing.onCheckedChange,
                    enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = trailing.contentDescription },
                )
            }
        }
    }
}

@HmaPreviews
@Composable
private fun AppRowPreview() {
    HmaTheme {
        Surface {
            Column {
                val icon = painterResource(R.drawable.outline_android_24)
                AppRow(
                    label = "Example Bank",
                    packageName = "com.example.bank.mobile.android.release",
                    icon = icon,
                    summary = "Hide · Banking profile",
                    trailing = AppRowTrailing.Chevron,
                    onClick = {},
                )
                AppRow(
                    label = "Example Wallet",
                    packageName = "com.example.wallet",
                    icon = icon,
                    trailing = AppRowTrailing.Checkbox(checked = true),
                    stateDescription = "Selected",
                    onClick = {},
                )
                AppRow(
                    label = "Example Game",
                    packageName = "com.example.game",
                    icon = icon,
                    summary = "Not restricted",
                    trailing = AppRowTrailing.Switch(checked = false, onCheckedChange = {}, contentDescription = "Restrict"),
                    onClick = {},
                )
            }
        }
    }
}
