package org.frknkrc44.hma_oss.ui.compose.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme

/**
 * Chip for a list, smart list or profile attached to an app, with an optional count.
 *
 * When [onRemove] is set (edit context) tapping the chip removes it; [removeLabel] describes the
 * remove icon for accessibility (e.g. "Remove Banking apps"). Otherwise [onClick] opens it; with
 * neither the chip is static. With both set, tapping the chip calls [onClick] and only the close
 * icon (also exposed as an accessibility action labelled [removeLabel]) calls [onRemove].
 *
 * @param smart uses tertiary colors to mark auto-detected smart lists.
 */
@Composable
fun SummaryChip(
    label: String,
    modifier: Modifier = Modifier,
    count: String? = null,
    smart: Boolean = false,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val text: @Composable () -> Unit = {
        Text(if (count != null) "$label · $count" else label)
    }
    val leading: (@Composable () -> Unit)? = if (smart) {
        {
            Icon(
                painter = painterResource(HmaIcons.SmartList),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        }
    } else {
        null
    }

    if (onRemove != null) {
        val openAndRemove = onClick != null
        InputChip(
            selected = false,
            onClick = onClick ?: onRemove,
            label = text,
            enabled = enabled,
            leadingIcon = leading,
            trailingIcon = {
                Icon(
                    painter = painterResource(R.drawable.ic_close_24),
                    contentDescription = if (openAndRemove) null else removeLabel,
                    modifier = if (openAndRemove) {
                        Modifier
                            .clip(CircleShape)
                            .clickable(enabled = enabled, role = Role.Button, onClickLabel = removeLabel, onClick = onRemove)
                            // 24 dp hit area inside the 32 dp chip; TalkBack also gets a custom remove action
                            .padding(3.dp)
                            .size(18.dp)
                    } else {
                        Modifier.size(18.dp)
                    },
                )
            },
            colors = if (smart) {
                InputChipDefaults.inputChipColors(
                    containerColor = colors.tertiaryContainer,
                    labelColor = colors.onTertiaryContainer,
                    leadingIconColor = colors.onTertiaryContainer,
                    trailingIconColor = colors.onTertiaryContainer,
                )
            } else {
                InputChipDefaults.inputChipColors()
            },
            border = if (smart) null else InputChipDefaults.inputChipBorder(enabled = enabled, selected = false),
            modifier = if (openAndRemove && enabled) {
                modifier.semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(removeLabel ?: "") {
                            onRemove()
                            true
                        },
                    )
                }
            } else {
                modifier
            },
        )
    } else if (onClick != null) {
        AssistChip(
            onClick = onClick,
            label = text,
            enabled = enabled,
            leadingIcon = leading,
            colors = if (smart) {
                AssistChipDefaults.assistChipColors(
                    containerColor = colors.tertiaryContainer,
                    labelColor = colors.onTertiaryContainer,
                    leadingIconContentColor = colors.onTertiaryContainer,
                )
            } else {
                AssistChipDefaults.assistChipColors()
            },
            border = if (smart) null else AssistChipDefaults.assistChipBorder(enabled = enabled),
            modifier = modifier,
        )
    } else {
        Surface(
            modifier = modifier.padding(vertical = 8.dp),
            shape = MaterialTheme.shapes.small,
            color = if (smart) colors.tertiaryContainer else Color.Transparent,
            contentColor = if (smart) colors.onTertiaryContainer else colors.onSurfaceVariant,
            border = if (smart) null else BorderStroke(1.dp, colors.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                leading?.invoke()
                ProvideTextStyle(MaterialTheme.typography.labelLarge, text)
            }
        }
    }
}

@HmaPreviews
@Composable
private fun SummaryChipPreview() {
    HmaTheme {
        Surface {
            FlowRow(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SummaryChip(label = "Banking apps", count = "12", onClick = {})
                SummaryChip(label = "Root & modding", count = "5", smart = true, onClick = {})
                SummaryChip(label = "Used by 4 apps")
                SummaryChip(label = "Games", onRemove = {}, removeLabel = "Remove Games")
                SummaryChip(label = "Xposed modules", smart = true, onRemove = {}, removeLabel = "Remove Xposed modules")
                SummaryChip(label = "Banking apps", count = "12", onClick = {}, onRemove = {}, removeLabel = "Remove Banking apps")
            }
        }
    }
}
