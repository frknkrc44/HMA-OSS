package org.frknkrc44.hma_oss.ui.redesign.overrides

import android.content.res.Resources
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.library.resolveJoined
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.EditSnackbarOutcome
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator

/** Label of a stored table key; the raw key when it is not one of the three tables. */
fun databaseLabel(key: String, resources: Resources): String =
    OverrideDatabase.fromKey(key)?.let { resources.getString(it.label) } ?: key

/**
 * One setting override: key (monospace), table chip and value. Read-only when [onClick] is null.
 * TalkBack reads "key, table, value" as one item.
 */
@Composable
fun OverrideItemRow(
    item: ReplacementItem,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    builtIn: Boolean = false,
) {
    val resources = LocalResources.current
    val value = OverrideLogic.valueOf(item, builtIn)
    val valueText = OverrideLogic.valueText(value)?.resolve(resources) ?: (value as OverrideValue.Text).value
    val table = databaseLabel(item.database, resources)
    val description = stringResource(R.string.overrides_item_description, item.name, table, valueText)
    val editLabel = stringResource(R.string.overrides_edit_item_label, item.name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.RowMinHeightTwoLines)
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = editLabel, onClick = onClick) else Modifier,
            )
            .clearAndSetSemantics { contentDescription = description }
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                item.name,
                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                DatabaseChip(table)
                Spacer(Modifier.width(8.dp))
                if (value == OverrideValue.Dynamic) {
                    Icon(
                        painterResource(R.drawable.plug_connect_24px),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    valueText,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = if (value is OverrideValue.Text) FontFamily.Monospace else FontFamily.Default,
                        fontStyle = if (value is OverrideValue.Text) FontStyle.Normal else FontStyle.Italic,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(16.dp))
            Icon(
                painterResource(R.drawable.outline_edit_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DatabaseChip(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Body text with screen padding. */
@Composable
internal fun OverrideBodyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    )
}

/** Shows [OverrideEvent]s: edits with Undo, errors, and opening duplicated sets. */
@Composable
fun OverrideEventsEffect(events: Flow<OverrideEvent>, feedback: EditFeedback, navigator: HmaNavigator?) {
    val resources = LocalResources.current
    LaunchedEffect(events, feedback, navigator) {
        events.collect { event ->
            when (event) {
                // Launched so later events are not held back while an Undo snackbar is visible
                is OverrideEvent.Edit -> launch {
                    when (feedback.show(event.result, event.message.resolveJoined(resources))) {
                        EditSnackbarOutcome.Undone -> {
                            event.onUndone?.invoke()
                            if (event.navigateUpIfUndone) navigator?.navigateUp()
                        }
                        EditSnackbarOutcome.Kept -> if (event.navigateUpIfKept) navigator?.navigateUp()
                        else -> Unit
                    }
                }
                is OverrideEvent.Error -> launch { feedback.showError(event.error) }
                is OverrideEvent.OpenSet -> navigator?.navigate(
                    R.id.nav_override_set_detail,
                    OverrideSetDetailFragmentArgs(name = event.name).toBundle(),
                )
            }
        }
    }
}
