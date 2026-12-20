package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerOptions
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/**
 * "New list" flow: name (validated live), type, then the app picker. Nothing is saved until at
 * least one app is chosen, because the service removes empty lists.
 *
 * @param onCreate called with the trimmed name, the type and a non-empty selection
 */
@Composable
fun NewListEditor(
    initialIsWhitelist: Boolean,
    validate: (String) -> ConfigError?,
    onCreate: (name: String, isWhitelist: Boolean, members: Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    var isWhitelist by rememberSaveable { mutableStateOf(initialIsWhitelist) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var selection by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var emptySelection by rememberSaveable { mutableStateOf(false) }
    val readOnly = LocalReadOnly.current

    val error = validate(name)
    val errorText = LibraryLogic.nameFieldError(error, touched)?.resolve(LocalResources.current)
    val canChoose = error == null && !readOnly
    val chooseApps = {
        touched = true
        if (canChoose) showPicker = true
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ListNameField(
            value = name,
            onValueChange = {
                name = it
                touched = true
            },
            error = errorText,
            onDone = chooseApps,
        )
        Text(
            stringResource(R.string.library_type),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false, true).forEachIndexed { index, whitelist ->
                SegmentedButton(
                    selected = isWhitelist == whitelist,
                    onClick = { isWhitelist = whitelist },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    icon = {
                        SegmentedButtonDefaults.Icon(active = isWhitelist == whitelist) {
                            Icon(listTypeIcon(whitelist), contentDescription = null)
                        }
                    },
                ) {
                    Text(LibraryLogic.typeLabel(whitelist).resolve(LocalResources.current))
                }
            }
        }
        Text(
            stringResource(if (isWhitelist) R.string.library_allow_explanation else R.string.library_hide_explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.library_new_list_needs_apps),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (emptySelection) {
            Text(
                stringResource(R.string.library_new_list_no_apps, name.trim()),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Button(
            onClick = chooseApps,
            enabled = canChoose,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(painterResource(R.drawable.baseline_add_24), contentDescription = null)
            Text(stringResource(R.string.library_choose_apps), Modifier.padding(start = 8.dp))
        }
    }

    if (showPicker) {
        AppPickerDialog(
            title = stringResource(R.string.library_picker_members_title, name.trim()),
            initialSelection = selection.toSet(),
            onDismiss = { showPicker = false },
            onConfirm = { picked ->
                showPicker = false
                selection = picked.toList()
                emptySelection = picked.isEmpty()
                if (picked.isNotEmpty()) onCreate(name.trim(), isWhitelist, picked)
            },
            // Like the legacy member picker (hideMyself = false), the manager app can be a member
            options = AppPickerOptions(confirmLabel = stringResource(R.string.library_create), includeManagerApp = true),
        )
    }
}

/** [NewListEditor] in a bottom sheet (Library FAB). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewListSheet(
    validate: (String) -> ConfigError?,
    onCreate: (name: String, isWhitelist: Boolean, members: Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = HmaDimens.ScreenPadding)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
        ) {
            Text(
                stringResource(R.string.library_new_list),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(bottom = 16.dp)
                    .semantics { heading() },
            )
            NewListEditor(
                initialIsWhitelist = false,
                validate = validate,
                onCreate = { name, whitelist, members ->
                    onCreate(name, whitelist, members)
                    onDismiss()
                },
            )
        }
    }
}
