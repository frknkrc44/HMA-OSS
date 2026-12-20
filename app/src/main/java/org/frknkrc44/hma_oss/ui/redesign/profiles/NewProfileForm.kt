package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryLogic
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameField
import org.frknkrc44.hma_oss.ui.redesign.library.MemberRow
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly

private enum class StartKind { Empty, FromApp, FromDefaults }

/**
 * "New profile" form: name (validated live) and the starting point. Empty profiles are allowed
 * (the service keeps profile bodies), so the profile is saved right away.
 */
@Composable
fun NewProfileForm(
    state: ProfileDetailState.New,
    validate: (String) -> ConfigError?,
    onCreate: (name: String, start: ProfileStart) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    var kind by rememberSaveable { mutableStateOf(StartKind.Empty) }
    var sourcePackage by rememberSaveable { mutableStateOf<String?>(null) }
    var linkSource by rememberSaveable { mutableStateOf(true) }
    var showChooser by rememberSaveable { mutableStateOf(false) }
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current

    val error = validate(name)
    val errorText = LibraryLogic.nameFieldError(error, touched)?.resolve(resources)
    val source = state.sources.firstOrNull { it.packageName == sourcePackage }
    val start: ProfileStart? = when (kind) {
        StartKind.Empty -> ProfileStart.Empty
        StartKind.FromApp -> source?.let { ProfileStart.FromApp(it.packageName, linkSource) }
        StartKind.FromDefaults -> if (state.defaultsAvailable) ProfileStart.FromDefaults else null
    }
    val canCreate = error == null && start != null && !readOnly
    val create = {
        touched = true
        if (canCreate && start != null) onCreate(name.trim(), start)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.profiles_new_intro),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ListNameField(
            value = name,
            onValueChange = {
                name = it
                touched = true
            },
            error = errorText,
        )
        Text(
            stringResource(R.string.profiles_start_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Column(Modifier.selectableGroup()) {
            StartOption(
                title = stringResource(R.string.profiles_start_empty),
                summary = stringResource(R.string.profiles_start_empty_summary),
                selected = kind == StartKind.Empty,
                onSelect = { kind = StartKind.Empty },
            )
            val hasSources = state.sources.isNotEmpty()
            StartOption(
                title = stringResource(R.string.profiles_start_app),
                summary = stringResource(if (hasSources) R.string.profiles_start_app_summary else R.string.profiles_start_app_none),
                selected = kind == StartKind.FromApp,
                enabled = hasSources,
                onSelect = {
                    kind = StartKind.FromApp
                    if (sourcePackage == null) showChooser = true
                },
            )
            if (kind == StartKind.FromApp) {
                Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (source != null) SourceRow(source)
                    OutlinedButton(onClick = { showChooser = true }, enabled = hasSources) {
                        Text(
                            stringResource(
                                if (source == null) R.string.profiles_start_app_choose else R.string.profiles_start_app_change,
                            ),
                        )
                    }
                    if (source != null) {
                        LinkSourceRow(
                            label = source.label,
                            checked = linkSource,
                            onCheckedChange = { linkSource = it },
                        )
                    }
                }
            }
            if (state.defaultsAvailable) {
                StartOption(
                    title = stringResource(R.string.profiles_start_defaults),
                    summary = stringResource(R.string.profiles_start_defaults_summary),
                    selected = kind == StartKind.FromDefaults,
                    onSelect = { kind = StartKind.FromDefaults },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(onClick = create, enabled = canCreate) {
                Icon(painterResource(R.drawable.baseline_add_24), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.profiles_create))
            }
        }
    }

    if (showChooser) {
        SourceChooserDialog(
            sources = state.sources,
            onChoose = {
                showChooser = false
                sourcePackage = it
                kind = StartKind.FromApp
            },
            onDismiss = {
                showChooser = false
                if (sourcePackage == null) kind = StartKind.Empty
            },
        )
    }
}

@Composable
private fun StartOption(
    title: String,
    summary: String,
    selected: Boolean,
    onSelect: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.MinTouchTarget)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            val alpha = if (enabled) 1f else 0.38f
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            Text(
                summary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha),
            )
        }
    }
}

@Composable
private fun SourceRow(row: MemberRow) {
    AppRow(
        label = row.label,
        packageName = row.packageName,
        icon = rememberAppIcon(row.packageName),
        summary = row.profileName?.let { stringResource(R.string.profiles_uses_profile, it) },
        onClick = {},
        enabled = false,
    )
}

@Composable
private fun LinkSourceRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = HmaDimens.MinTouchTarget)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.profiles_link_source, label), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.profiles_link_source_summary),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Searchable single choice among the restricted apps. */
@Composable
private fun SourceChooserDialog(sources: List<MemberRow>, onChoose: (String) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val locale = LocalConfiguration.current.locales[0]
    val visible = remember(sources, query, locale) {
        val needle = query.trim().lowercase(locale)
        if (needle.isEmpty()) {
            sources
        } else {
            sources.filter { it.label.lowercase(locale).contains(needle) || it.packageName.lowercase(locale).contains(needle) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profiles_choose_app_title)) },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.profiles_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (visible.isEmpty()) {
                    Text(
                        stringResource(R.string.profiles_choose_app_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 400.dp)) {
                        items(visible, key = { it.packageName }) { row ->
                            AppRow(
                                label = row.label,
                                packageName = row.packageName,
                                icon = rememberAppIcon(row.packageName),
                                summary = when {
                                    !row.installed -> stringResource(R.string.library_not_installed)
                                    row.profileName != null -> stringResource(R.string.profiles_uses_profile, row.profileName)
                                    else -> null
                                },
                                onClickLabel = stringResource(R.string.profiles_choose_app_description, row.label),
                                onClick = { onChoose(row.packageName) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.profiles_cancel)) } },
    )
}
