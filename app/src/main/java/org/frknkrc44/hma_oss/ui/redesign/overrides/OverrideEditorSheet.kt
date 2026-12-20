package org.frknkrc44.hma_oss.ui.redesign.overrides

import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import icu.nullptr.hidemyapplist.common.Utils
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

/**
 * Bottom sheet adding or editing one setting override: table (Global / Secure / System), key
 * with suggestions from the device ([loadSettingNames]), value or "not set".
 *
 * @param items the other entries of the set, to reject a second override of the same setting
 * @param onDelete removes [OverrideEditorRequest.original]; null hides the action
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverrideEditorSheet(
    request: OverrideEditorRequest,
    items: List<ReplacementItem>,
    loadSettingNames: suspend (OverrideDatabase) -> List<String>,
    onSave: (original: ReplacementItem?, item: ReplacementItem) -> Unit,
    onDelete: ((ReplacementItem) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val readOnly = LocalReadOnly.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    fun hideThen(action: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { action() }
    }

    val initial = remember(request.id) { OverrideLogic.draftOf(request.prefill ?: request.original) }
    var databaseIndex by rememberSaveable(request.id) { mutableIntStateOf(initial.database?.ordinal ?: -1) }
    var key by rememberSaveable(request.id, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial.key, TextRange(initial.key.length)))
    }
    var valueText by rememberSaveable(request.id) { mutableStateOf(initial.value) }
    var notSet by rememberSaveable(request.id) { mutableStateOf(initial.notSet) }
    var keyTouched by rememberSaveable(request.id) { mutableStateOf(false) }
    var saveAttempted by rememberSaveable(request.id) { mutableStateOf(false) }
    var keyFocused by remember { mutableStateOf(false) }
    var showBrowser by rememberSaveable(request.id) { mutableStateOf(false) }

    val database = OverrideDatabase.entries.getOrNull(databaseIndex)
    val draft = OverrideDraft(database, key.text, valueText, notSet)
    val error = OverrideLogic.validate(draft, items, request.original)
    val names by produceState<List<String>?>(initialValue = null, database) {
        value = database?.let { loadSettingNames(it) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = HmaDimens.ScreenPaddingWide)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (request.original == null) R.string.overrides_editor_add_title else R.string.overrides_editor_edit_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )

            Text(stringResource(R.string.overrides_db_label), style = MaterialTheme.typography.labelLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                OverrideDatabase.entries.forEachIndexed { index, db ->
                    SegmentedButton(
                        selected = databaseIndex == index,
                        onClick = { databaseIndex = index },
                        enabled = !readOnly,
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = OverrideDatabase.entries.size),
                    ) { Text(stringResource(db.label)) }
                }
            }
            if (error == OverrideDraftError.MissingDatabase && saveAttempted) {
                ErrorText(stringResource(R.string.overrides_db_required))
            }

            val keyError = when (error) {
                OverrideDraftError.BlankKey -> if (keyTouched || saveAttempted) stringResource(R.string.overrides_key_blank) else null
                OverrideDraftError.Duplicate -> stringResource(R.string.overrides_key_duplicate)
                else -> null
            }
            OutlinedTextField(
                value = key,
                onValueChange = {
                    if (it.text != key.text) keyTouched = true
                    key = it
                },
                label = { Text(stringResource(R.string.overrides_key)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
                enabled = !readOnly,
                isError = keyError != null,
                supportingText = {
                    when {
                        keyError != null -> Text(keyError, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        database == null -> Text(stringResource(R.string.overrides_suggestions_choose_db))
                        names == null -> Text(stringResource(R.string.overrides_suggestions_loading))
                        names.isNullOrEmpty() -> Text(stringResource(R.string.overrides_suggestions_unavailable))
                    }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { keyFocused = it.isFocused },
            )

            val allNames = names.orEmpty()
            if (allNames.isNotEmpty() && !readOnly) {
                val suggestions = if (keyFocused) OverrideLogic.suggestions(allNames, key.text) else emptyList()
                suggestions.forEach { suggestion ->
                    SuggestionRow(suggestion) {
                        key = TextFieldValue(suggestion, TextRange(suggestion.length))
                        keyTouched = true
                    }
                }
                TextButton(
                    onClick = { showBrowser = true },
                    modifier = Modifier.heightIn(min = HmaDimens.MinTouchTarget),
                ) {
                    Text(stringResource(R.string.overrides_browse_all, allNames.size))
                }
            }

            HorizontalDivider()
            val notSetTitle = stringResource(R.string.overrides_not_set_switch)
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = HmaDimens.MinTouchTarget)
                    .toggleable(value = notSet, enabled = !readOnly, role = Role.Switch) {
                        notSet = it
                        // Same as the legacy editor: "not set" clears the typed value
                        if (it) valueText = ""
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(notSetTitle, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.overrides_not_set_summary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(checked = notSet, onCheckedChange = null, enabled = !readOnly)
            }
            OutlinedTextField(
                value = valueText,
                onValueChange = { valueText = it },
                label = { Text(stringResource(R.string.overrides_value)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                enabled = !notSet && !readOnly,
                supportingText = {
                    if (!notSet && valueText.isEmpty()) Text(stringResource(R.string.overrides_value_empty_hint))
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val original = request.original
                if (original != null && onDelete != null) {
                    TextButton(
                        onClick = { hideThen { onDelete(original) } },
                        enabled = !readOnly,
                        modifier = Modifier.heightIn(min = HmaDimens.MinTouchTarget),
                    ) {
                        Icon(painterResource(R.drawable.outline_delete_24), contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.overrides_delete_item), color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { hideThen(onDismiss) }) { Text(stringResource(R.string.library_cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        saveAttempted = true
                        if (error == null) {
                            val item = OverrideLogic.toItem(draft, request.original)
                            hideThen { onSave(request.original, item) }
                        }
                    },
                    enabled = !readOnly,
                ) { Text(stringResource(R.string.library_save)) }
            }
        }
    }

    if (showBrowser && database != null) {
        SettingBrowserDialog(
            databaseLabel = stringResource(database.label),
            names = OverrideLogic.matching(names.orEmpty(), key.text),
            onChoose = {
                showBrowser = false
                key = TextFieldValue(it, TextRange(it.length))
                keyTouched = true
            },
            onDismiss = { showBrowser = false },
        )
    }
}

@Composable
private fun ErrorText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun SuggestionRow(name: String, onClick: () -> Unit) {
    Text(
        text = name,
        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.MinTouchTarget)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.overrides_use_suggestion, name), onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    )
}

@Composable
private fun SettingBrowserDialog(databaseLabel: String, names: List<String>, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.overrides_browse_title, databaseLabel, names.size)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(names, key = { it }) { name -> SuggestionRow(name) { onChoose(name) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
    )
}

/**
 * "Add" button with the legacy quick adds: a custom setting, a random Android ID and the default
 * keyboard (both secure table). Quick adds open the editor prefilled so the value can be reviewed.
 */
@Composable
fun AddOverrideButton(
    enabled: Boolean,
    onAdd: (prefill: ReplacementItem?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    var chooseKeyboard by rememberSaveable { mutableStateOf(false) }
    val description = stringResource(R.string.overrides_add_description)
    Box(modifier) {
        TextButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = HmaDimens.MinTouchTarget)
                .semantics { this.contentDescription = description },
        ) {
            Icon(painterResource(R.drawable.baseline_add_24), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.overrides_add))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.overrides_add_custom)) },
                leadingIcon = { Icon(painterResource(R.drawable.outline_edit_24), contentDescription = null) },
                onClick = {
                    open = false
                    onAdd(null)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.overrides_add_random_id)) },
                leadingIcon = { Icon(painterResource(R.drawable.reset_settings_24px), contentDescription = null) },
                onClick = {
                    open = false
                    onAdd(randomAndroidId())
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.overrides_add_keyboard)) },
                leadingIcon = { Icon(painterResource(R.drawable.plug_connect_24px), contentDescription = null) },
                onClick = {
                    open = false
                    chooseKeyboard = true
                },
            )
        }
    }
    if (chooseKeyboard) {
        KeyboardChooserDialog(
            onChoose = {
                chooseKeyboard = false
                onAdd(ReplacementItem(Settings.Secure.DEFAULT_INPUT_METHOD, it.component, OverrideDatabase.SECURE.key))
            },
            onDismiss = { chooseKeyboard = false },
        )
    }
}

private fun randomAndroidId() =
    ReplacementItem(Settings.Secure.ANDROID_ID, Utils.generateRandomHex(16), OverrideDatabase.SECURE.key)

@Composable
private fun KeyboardChooserDialog(onChoose: (KeyboardChoice) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val keyboards by produceState<List<KeyboardChoice>?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) { installedKeyboards(context) }
    }
    val resources = LocalResources.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.overrides_keyboard_title)) },
        text = {
            val list = keyboards
            when {
                list == null -> CircularProgressIndicator()
                list.isEmpty() -> Text(stringResource(R.string.overrides_keyboard_none))
                else -> LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(list, key = { it.component }) { keyboard ->
                        Text(
                            keyboard.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = HmaDimens.MinTouchTarget)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = resources.getString(R.string.overrides_use_suggestion, keyboard.label),
                                ) { onChoose(keyboard) }
                                .padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
    )
}
