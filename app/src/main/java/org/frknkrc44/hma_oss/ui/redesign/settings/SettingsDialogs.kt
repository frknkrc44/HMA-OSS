package org.frknkrc44.hma_oss.ui.redesign.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens

/** An option of [SingleChoiceDialog] / [MultiChoiceDialog]. */
data class ChoiceOption<T>(val value: T, val label: String)

/** Radio list dialog; selecting an option applies it and closes the dialog. */
@Composable
fun <T> SingleChoiceDialog(
    title: String,
    options: List<ChoiceOption<T>>,
    selected: T?,
    onSelect: (T) -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(options, key = { it.value.toString() }) { option ->
                    val isSelected = option.value == selected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = HmaDimens.MinTouchTarget)
                            .selectable(
                                selected = isSelected,
                                role = Role.RadioButton,
                                onClick = {
                                    onSelect(option.value)
                                    onDismissRequest()
                                },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = isSelected, onClick = null)
                        Spacer(Modifier.width(16.dp))
                        Text(option.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/**
 * Checkbox list dialog; [onConfirm] receives the checked values. Shows [emptyText] when
 * there are no options.
 */
@Composable
fun <T> MultiChoiceDialog(
    title: String,
    options: List<ChoiceOption<T>>,
    initial: Set<T>,
    onConfirm: (Set<T>) -> Unit,
    onDismissRequest: () -> Unit,
    emptyText: String? = null,
    showSelectAll: Boolean = false,
) {
    var checked by rememberSaveable(stateSaver = setSaver()) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(title) },
        text = {
            if (options.isEmpty()) {
                Text(emptyText ?: stringResource(R.string.backup_v2_nothing_to_choose))
            } else {
                LazyColumn {
                    if (showSelectAll) {
                        item(key = "\u0000select_all") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { checked = options.mapTo(linkedSetOf()) { it.value } }) {
                                    Text(stringResource(R.string.backup_v2_select_all))
                                }
                                TextButton(onClick = { checked = emptySet() }) {
                                    Text(stringResource(R.string.backup_v2_select_none))
                                }
                            }
                        }
                    }
                    items(options, key = { it.value.toString() }) { option ->
                        val isChecked = option.value in checked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = HmaDimens.MinTouchTarget)
                                .toggleable(
                                    value = isChecked,
                                    role = Role.Checkbox,
                                    onValueChange = { on ->
                                        checked = if (on) checked + option.value else checked - option.value
                                    },
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = isChecked, onCheckedChange = null)
                            Spacer(Modifier.width(16.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(checked)
                onDismissRequest()
            }) { Text(stringResource(android.R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Suppress("UNCHECKED_CAST")
private fun <T> setSaver() = androidx.compose.runtime.saveable.Saver<Set<T>, ArrayList<Any?>>(
    save = { ArrayList(it) },
    restore = { it.toSet() as Set<T> },
)

/**
 * Warning dialog whose confirm button unlocks after [lockSeconds] (legacy `withDisableButton`).
 * It can only be closed with its buttons.
 */
@Composable
fun TimedWarningDialog(
    title: String,
    text: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    lockSeconds: Int = 5,
) {
    var secondsLeft by rememberSaveable { mutableIntStateOf(lockSeconds) }
    LaunchedEffect(Unit) {
        while (secondsLeft > 0) {
            delay(1_000)
            secondsLeft--
        }
    }
    val ok = stringResource(android.R.string.ok)
    AlertDialog(
        onDismissRequest = {},
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = secondsLeft == 0) {
                Text(if (secondsLeft > 0) "$ok ($secondsLeft)" else ok)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

/** Indeterminate progress dialog for blocking maintenance work. */
@Composable
fun ProgressDialog(text: String) {
    AlertDialog(
        onDismissRequest = {},
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                androidx.compose.material3.CircularProgressIndicator()
                Spacer(Modifier.width(24.dp))
                Text(text)
            }
        },
        confirmButton = {},
    )
}
