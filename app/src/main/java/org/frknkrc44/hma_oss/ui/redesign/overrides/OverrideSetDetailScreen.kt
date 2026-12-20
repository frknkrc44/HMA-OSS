package org.frknkrc44.hma_oss.ui.redesign.overrides

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ListRow
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.builtInOverridesDisplayName
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryLogic
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryMenuItem
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryOverflowMenu
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryPlaceholderRow
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameDialog
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameField
import org.frknkrc44.hma_oss.ui.redesign.library.MemberAppRow
import org.frknkrc44.hma_oss.ui.redesign.library.MemberRow
import org.frknkrc44.hma_oss.ui.redesign.library.joinedText
import org.frknkrc44.hma_oss.ui.redesign.library.resolveJoined
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerOptions
import org.frknkrc44.hma_oss.ui.redesign.picker.withRiskyHint
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmSheet
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberRiskyConfirmState

private enum class SetSegment { Items, Users }

/**
 * Setting override set detail: a shared set (rename, items, "Used by", Duplicate/Delete), a new
 * shared set, a read-only built-in set, or the per-app overrides of one app.
 */
@Composable
fun OverrideSetDetailScreen(viewModel: OverrideSetDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val navigator = rememberHmaNavigator()
    val serviceStatus = collectServiceStatus()
    val resources = LocalResources.current

    var showDuplicate by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    var showLastItemConfirm by rememberSaveable { mutableStateOf(false) }
    var showDiscardConfirm by rememberSaveable { mutableStateOf(false) }

    OverrideEventsEffect(viewModel.events, feedback, navigator)

    val newState = state as? OverrideDetailState.New
    val leave: () -> Unit = {
        if (newState != null && newState.items.isNotEmpty()) showDiscardConfirm = true else navigator?.navigateUp()
    }
    BackHandler(enabled = newState != null && newState.items.isNotEmpty()) { showDiscardConfirm = true }

    val shared = state as? OverrideDetailState.Shared
    val (title, subtitle) = when (val s = state) {
        is OverrideDetailState.New -> stringResource(R.string.shell_title_new_override_set) to null
        is OverrideDetailState.Missing -> s.name.ifEmpty { stringResource(R.string.shell_title_override_set_detail) } to null
        is OverrideDetailState.Deleted -> s.name to null
        is OverrideDetailState.Shared -> s.name to stringResource(R.string.overrides_shared_set)
        is OverrideDetailState.BuiltIn -> builtInOverridesDisplayName(s.name) to stringResource(R.string.overrides_builtin)
        is OverrideDetailState.PerApp -> stringResource(R.string.shell_title_override_set_detail) to ownerSubtitle(s.owner, s.label)
        is OverrideDetailState.NotRestricted -> stringResource(R.string.shell_title_override_set_detail) to s.label
        is OverrideDetailState.OwnerUnavailable -> stringResource(R.string.shell_title_override_set_detail) to
            ownerSubtitle(s.owner, (s.owner as? OverrideOwner.Profile)?.name.orEmpty())
    }

    HmaScreen(
        title = title,
        subtitle = subtitle,
        onBack = leave,
        snackbarHostState = snackbarHostState,
        serviceStatus = serviceStatus,
        actions = {
            if (shared != null) {
                LibraryOverflowMenu { close ->
                    LibraryMenuItem(
                        label = stringResource(R.string.library_duplicate),
                        icon = R.drawable.baseline_call_split_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = { showDuplicate = true },
                        close = close,
                    )
                    LibraryMenuItem(
                        label = stringResource(R.string.library_delete),
                        icon = R.drawable.outline_delete_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = { if (shared.usage.isUsed) showDeleteConfirm = true else viewModel.delete() },
                        close = close,
                    )
                }
            }
        },
    ) { padding ->
        when (val s = state) {
            is OverrideDetailState.New -> NewSetContent(s, padding, viewModel)
            is OverrideDetailState.Missing -> EmptyState(
                icon = painterResource(HmaIcons.SharedSettingOverrides),
                title = stringResource(R.string.overrides_missing_title),
                body = stringResource(R.string.library_missing_body),
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is OverrideDetailState.Deleted -> EmptyState(
                icon = painterResource(R.drawable.outline_delete_24),
                title = stringResource(R.string.library_deleted_title, s.name),
                body = stringResource(R.string.library_deleted_body),
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is OverrideDetailState.NotRestricted -> EmptyState(
                icon = painterResource(HmaIcons.SettingOverrides),
                title = stringResource(R.string.overrides_app_not_restricted_title),
                body = stringResource(R.string.overrides_app_not_restricted_body),
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is OverrideDetailState.OwnerUnavailable -> EmptyState(
                icon = painterResource(if (s.owner is OverrideOwner.Profile) HmaIcons.Profile else HmaIcons.SettingOverrides),
                title = stringResource(
                    if (s.owner is OverrideOwner.Profile) R.string.overrides_profile_missing_title else R.string.overrides_defaults_off_title,
                ),
                body = if (s.owner is OverrideOwner.Profile) {
                    stringResource(R.string.library_missing_body)
                } else {
                    stringResource(R.string.overrides_defaults_off_body)
                },
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is OverrideDetailState.Shared -> SharedSetContent(s, padding, navigator, viewModel)
            is OverrideDetailState.BuiltIn -> BuiltInSetContent(s, padding, navigator)
            is OverrideDetailState.PerApp -> PerAppContent(s, padding, navigator, viewModel)
        }
    }

    val request = editor
    val editable = state is OverrideDetailState.New || state is OverrideDetailState.Shared || state is OverrideDetailState.PerApp
    if (request != null && editable) {
        val items = viewModel.currentItems
        OverrideEditorSheet(
            request = request,
            items = items,
            loadSettingNames = viewModel::settingNames,
            onSave = viewModel::saveItem,
            onDelete = { item ->
                // A shared set can't be saved empty: offer deleting the set instead
                if (state is OverrideDetailState.Shared && items.size <= 1) {
                    viewModel.closeEditor()
                    showLastItemConfirm = true
                } else {
                    viewModel.removeItem(item)
                }
            },
            onDismiss = viewModel::closeEditor,
        )
    }

    if (shared != null) {
        if (showDuplicate) {
            val initial = remember(shared.name, shared.allNames) {
                LibraryLogic.copyName(shared.allNames) { n ->
                    if (n == 1) {
                        resources.getString(R.string.library_copy_name, shared.name)
                    } else {
                        resources.getString(R.string.library_copy_name_numbered, shared.name, n)
                    }
                }
            }
            ListNameDialog(
                title = stringResource(R.string.overrides_duplicate_title),
                initialName = initial,
                confirmLabel = stringResource(R.string.library_duplicate),
                validate = { viewModel.validateSetName(it) },
                onConfirm = {
                    showDuplicate = false
                    viewModel.duplicate(it)
                },
                onDismiss = { showDuplicate = false },
            )
        }
        if (showDeleteConfirm) {
            ConfirmSheet(
                title = stringResource(R.string.library_delete_title, shared.name),
                consequence = stringResource(
                    R.string.library_delete_consequence,
                    LibraryLogic.usageParts(shared.usage).resolveJoined(resources),
                ),
                confirmLabel = stringResource(R.string.library_delete),
                dismissLabel = stringResource(R.string.library_cancel),
                icon = painterResource(R.drawable.outline_delete_24),
                onConfirm = {
                    showDeleteConfirm = false
                    viewModel.delete()
                },
                onDismissRequest = { showDeleteConfirm = false },
            )
        }
        if (showLastItemConfirm) {
            ConfirmSheet(
                title = stringResource(R.string.overrides_last_item_title),
                consequence = stringResource(R.string.overrides_last_item_body, shared.name),
                confirmLabel = stringResource(R.string.overrides_delete_set),
                dismissLabel = stringResource(R.string.overrides_keep_set),
                icon = painterResource(R.drawable.outline_delete_24),
                onConfirm = {
                    showLastItemConfirm = false
                    viewModel.delete()
                },
                onDismissRequest = { showLastItemConfirm = false },
            )
        }
    }
    if (showDiscardConfirm) {
        ConfirmSheet(
            title = stringResource(R.string.overrides_discard_title),
            consequence = stringResource(R.string.overrides_discard_body),
            confirmLabel = stringResource(R.string.overrides_discard),
            dismissLabel = stringResource(R.string.overrides_keep_editing),
            onConfirm = {
                showDiscardConfirm = false
                navigator?.navigateUp()
            },
            onDismissRequest = { showDiscardConfirm = false },
        )
    }
}

// region New set

@Composable
private fun NewSetContent(state: OverrideDetailState.New, padding: PaddingValues, viewModel: OverrideSetDetailViewModel) {
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    var name by rememberSaveable { mutableStateOf("") }
    var touched by rememberSaveable { mutableStateOf(false) }
    val nameError = viewModel.validateSetName(name)
    val nameErrorText = LibraryLogic.nameFieldError(nameError, touched)?.resolve(resources)
    val canCreate = nameError == null && state.items.isNotEmpty() && !readOnly
    val create = { if (canCreate) viewModel.create(name) }
    val itemsTitle = stringResource(R.string.overrides_segment_items, state.items.size)
    val emptyText = stringResource(R.string.overrides_new_empty)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "name", contentType = "name") {
            Column(
                Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ListNameField(
                    value = name,
                    onValueChange = {
                        name = it
                        touched = true
                    },
                    error = nameErrorText,
                    onDone = create,
                )
                Text(
                    stringResource(R.string.overrides_new_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsSection(
            prefix = "items",
            title = itemsTitle,
            items = state.items,
            readOnly = readOnly,
            emptyText = emptyText,
            viewModel = viewModel,
        )
        item(key = "create", contentType = "actions") {
            Column(Modifier.padding(HmaDimens.ScreenPadding), horizontalAlignment = Alignment.End) {
                if (state.items.isEmpty() && name.isNotBlank()) {
                    Text(
                        stringResource(R.string.overrides_new_needs_item, name.trim()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    Spacer(Modifier.size(8.dp))
                }
                Button(onClick = create, enabled = canCreate) { Text(stringResource(R.string.library_create)) }
            }
        }
    }
}

// endregion

// region Shared set

@Composable
private fun SharedSetContent(
    state: OverrideDetailState.Shared,
    padding: PaddingValues,
    navigator: HmaNavigator?,
    viewModel: OverrideSetDetailViewModel,
) {
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    var segment by rememberSaveable { mutableIntStateOf(SetSegment.Items.ordinal) }
    var showUsersPicker by rememberSaveable { mutableStateOf(false) }
    val riskyConfirm = rememberRiskyConfirmState()
    val usersEmpty = stringResource(R.string.overrides_users_empty)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            SetNameHeader(
                name = state.name,
                readOnly = readOnly,
                validate = { viewModel.validateSetName(it, currentName = state.name) },
                onRename = viewModel::rename,
            )
        }
        item(key = "segments", contentType = "segments") {
            Segments(
                labels = listOf(
                    stringResource(R.string.overrides_segment_items, state.items.size),
                    stringResource(R.string.library_segment_users, state.users.size),
                ),
                selected = segment,
                onSelect = { segment = it },
            )
        }
        when (SetSegment.entries[segment]) {
            SetSegment.Items -> {
                item(key = "items:intro", contentType = "intro") {
                    IntroRow(stringResource(R.string.overrides_items_explanation)) {
                        AddOverrideButton(enabled = !readOnly, onAdd = { viewModel.openEditor(null, it) })
                    }
                }
                items(state.items, key = { "items:${it.database}:${it.name}" }, contentType = { "override" }) { item ->
                    OverrideItemRow(item, onClick = if (readOnly) null else ({ viewModel.openEditor(item) }))
                }
            }
            SetSegment.Users -> {
                item(key = "users:intro", contentType = "intro") {
                    val description = stringResource(R.string.overrides_edit_users_description)
                    IntroRow(stringResource(R.string.overrides_users_explanation)) {
                        TextButton(
                            onClick = { showUsersPicker = true },
                            enabled = !readOnly,
                            modifier = Modifier
                                .heightIn(min = HmaDimens.MinTouchTarget)
                                .semantics { contentDescription = description },
                        ) {
                            Icon(painterResource(R.drawable.outline_edit_24), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.library_edit))
                        }
                    }
                }
                usersItems("users", state.users, state.usage, usersEmpty, navigator)
            }
        }
    }

    if (showUsersPicker) {
        val currentUsers = state.usage.apps
        val willBeRestricted = stringResource(R.string.library_hint_will_be_restricted)
        val options = remember(currentUsers, resources) {
            AppPickerOptions(
                hint = { row, selected ->
                    when {
                        !row.restricted -> if (selected) willBeRestricted else null
                        row.profileName != null && selected != (row.packageName in currentUsers) ->
                            resources.getString(R.string.library_hint_will_be_unlinked, row.profileName)
                        else -> null
                    }
                },
            )
        }.withRiskyHint()
        AppPickerDialog(
            title = stringResource(R.string.library_picker_users_title, state.name),
            initialSelection = currentUsers,
            onDismiss = { showUsersPicker = false },
            onConfirm = { picked ->
                showUsersPicker = false
                // Only apps that start using the set are restricted or changed
                riskyConfirm.guard(picked - currentUsers, hasOtherChanges = (currentUsers - picked).isNotEmpty()) { excluded ->
                    viewModel.setUsers(picked - excluded)
                }
            },
            options = options,
        )
    }
    RiskyConfirmSheet(riskyConfirm)
}

@Composable
private fun SetNameHeader(
    name: String,
    readOnly: Boolean,
    validate: (String) -> ConfigError?,
    onRename: (String) -> Unit,
) {
    var editing by rememberSaveable(name) { mutableStateOf(false) }
    var draft by rememberSaveable(name) { mutableStateOf(name) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (editing && !readOnly) {
            val error = validate(draft)
            val errorText = LibraryLogic.nameFieldError(error, touched = true)?.resolve(LocalResources.current)
            val save = {
                if (error == null) {
                    editing = false
                    if (draft.trim() != name) onRename(draft.trim())
                }
            }
            ListNameField(value = draft, onValueChange = { draft = it }, error = errorText, onDone = save)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    draft = name
                    editing = false
                }) { Text(stringResource(R.string.library_cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = save, enabled = error == null) { Text(stringResource(R.string.library_save)) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                IconButton(onClick = { editing = true }, enabled = !readOnly) {
                    Icon(
                        painterResource(R.drawable.outline_edit_24),
                        contentDescription = stringResource(R.string.overrides_rename_description),
                    )
                }
            }
        }
    }
}

// endregion

// region Built-in set

@Composable
private fun BuiltInSetContent(state: OverrideDetailState.BuiltIn, padding: PaddingValues, navigator: HmaNavigator?) {
    var segment by rememberSaveable { mutableIntStateOf(SetSegment.Items.ordinal) }
    val usersEmpty = stringResource(R.string.overrides_users_empty)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "explanation", contentType = "intro") {
            OverrideBodyText(stringResource(R.string.overrides_builtin_explanation))
        }
        item(key = "segments", contentType = "segments") {
            Segments(
                labels = listOf(
                    stringResource(R.string.overrides_segment_items, state.items.size),
                    stringResource(R.string.library_segment_users, state.users.size),
                ),
                selected = segment,
                onSelect = { segment = it },
            )
        }
        when (SetSegment.entries[segment]) {
            SetSegment.Items -> {
                item(key = "items:intro", contentType = "intro") {
                    OverrideBodyText(stringResource(R.string.overrides_items_explanation))
                }
                items(state.items, key = { "items:${it.database}:${it.name}" }, contentType = { "override" }) { item ->
                    OverrideItemRow(item, onClick = null, builtIn = true)
                }
            }
            SetSegment.Users -> {
                item(key = "users:intro", contentType = "intro") {
                    OverrideBodyText(stringResource(R.string.overrides_builtin_users_explanation))
                }
                usersItems("users", state.users, state.usage, usersEmpty, navigator)
            }
        }
    }
}

// endregion

// region Per-app overrides

@Composable
private fun ownerSubtitle(owner: OverrideOwner, label: String): String = when (owner) {
    is OverrideOwner.App -> label
    OverrideOwner.Defaults -> stringResource(R.string.shell_title_defaults)
    is OverrideOwner.Profile -> stringResource(R.string.overrides_profile_subtitle, owner.name)
}

@Composable
private fun PerAppContent(
    state: OverrideDetailState.PerApp,
    padding: PaddingValues,
    navigator: HmaNavigator?,
    viewModel: OverrideSetDetailViewModel,
) {
    val readOnly = LocalReadOnly.current
    val owner = state.owner
    val itemsTitle = when (owner) {
        is OverrideOwner.App -> stringResource(R.string.overrides_app_section, state.items.size)
        OverrideOwner.Defaults -> stringResource(R.string.overrides_defaults_section, state.items.size)
        is OverrideOwner.Profile -> stringResource(R.string.overrides_profile_section, state.items.size)
    }
    val emptyText = stringResource(
        when (owner) {
            is OverrideOwner.App -> R.string.overrides_app_empty
            OverrideOwner.Defaults -> R.string.overrides_defaults_empty
            is OverrideOwner.Profile -> R.string.overrides_profile_empty
        },
    )
    val explanation = when (owner) {
        is OverrideOwner.App -> stringResource(R.string.overrides_app_explanation, state.label)
        OverrideOwner.Defaults -> stringResource(R.string.overrides_defaults_explanation)
        is OverrideOwner.Profile -> stringResource(R.string.overrides_profile_explanation, owner.name)
    }
    val linkedNote = when {
        owner is OverrideOwner.Profile && state.linkedApps > 0 ->
            pluralStringResource(R.plurals.overrides_profile_linked_apps, state.linkedApps, state.linkedApps)
        state.profileName == null -> null
        owner is OverrideOwner.App -> stringResource(R.string.overrides_app_linked, state.label, state.profileName)
        else -> stringResource(R.string.overrides_defaults_linked, state.profileName)
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "explanation", contentType = "intro") {
            OverrideBodyText(explanation)
        }
        linkedNote?.let { note ->
            item(key = "linked", contentType = "intro") {
                OverrideBodyText(note)
            }
        }
        itemsSection(
            prefix = "items",
            title = itemsTitle,
            items = state.items,
            readOnly = readOnly,
            emptyText = emptyText,
            viewModel = viewModel,
        )
        item(key = "sets:header", contentType = "header") {
            SectionHeader(title = stringResource(R.string.overrides_app_also_applied))
        }
        if (state.sharedSets.isEmpty() && state.builtInSets.isEmpty() && state.missingShared.isEmpty()) {
            item(key = "sets:none", contentType = "placeholder") {
                LibraryPlaceholderRow(stringResource(R.string.overrides_app_no_sets))
            }
        }
        items(state.sharedSets, key = { "sets:shared:${it.name}" }, contentType = { "set" }) { set ->
            ListRow(
                title = set.name,
                subtitle = OverrideLogic.sharedSubtitle(set).joinedText(),
                icon = painterResource(HmaIcons.SharedSettingOverrides),
                onClickLabel = stringResource(R.string.library_open, set.name),
                onClick = {
                    navigator?.navigate(R.id.nav_override_set_detail, OverrideSetDetailFragmentArgs(name = set.name).toBundle())
                },
            )
        }
        items(state.missingShared, key = { "sets:missing:$it" }, contentType = { "set" }) { name ->
            ListRow(
                title = name,
                subtitle = stringResource(R.string.overrides_set_missing_short),
                icon = painterResource(HmaIcons.SharedSettingOverrides),
                onClick = {},
                showChevron = false,
                enabled = false,
            )
        }
        items(state.builtInSets, key = { "sets:builtin:${it.name}" }, contentType = { "set" }) { set ->
            val title = builtInOverridesDisplayName(set.name)
            ListRow(
                title = title,
                subtitle = OverrideLogic.builtInSubtitle(set).joinedText(),
                icon = painterResource(R.drawable.outline_settings_24),
                smart = true,
                onClickLabel = stringResource(R.string.library_open, title),
                onClick = {
                    navigator?.navigate(
                        R.id.nav_override_set_detail,
                        OverrideSetDetailFragmentArgs(name = set.name, builtIn = true).toBundle(),
                    )
                },
            )
        }
        item(key = "sets:hint", contentType = "intro") {
            OverrideBodyText(
                stringResource(
                    when (owner) {
                        is OverrideOwner.App -> R.string.overrides_app_sets_hint
                        OverrideOwner.Defaults -> R.string.overrides_defaults_sets_hint
                        is OverrideOwner.Profile -> R.string.overrides_profile_sets_hint
                    },
                ),
            )
        }
    }
}

// endregion

// region Shared pieces

/** Header with an "Add" action followed by the editable items of the set. */
private fun LazyListScope.itemsSection(
    prefix: String,
    title: String,
    items: List<ReplacementItem>,
    readOnly: Boolean,
    emptyText: String,
    viewModel: OverrideSetDetailViewModel,
) {
    item(key = "$prefix:header", contentType = "header") {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = HmaDimens.MinTouchTarget)
                .padding(start = HmaDimens.ScreenPadding, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            AddOverrideButton(enabled = !readOnly, onAdd = { viewModel.openEditor(null, it) })
        }
    }
    if (items.isEmpty()) {
        item(key = "$prefix:empty", contentType = "placeholder") { LibraryPlaceholderRow(emptyText) }
    }
    items(items, key = { "$prefix:${it.database}:${it.name}" }, contentType = { "override" }) { item ->
        OverrideItemRow(item, onClick = if (readOnly) null else ({ viewModel.openEditor(item) }))
    }
}

@Composable
private fun Segments(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = selected == index,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
            ) { Text(label, maxLines = 2) }
        }
    }
}

@Composable
private fun IntroRow(text: String, action: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = HmaDimens.ScreenPadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        action()
    }
}

/** Apps using a set, then profiles and "Defaults for new apps" (read-only links). */
private fun LazyListScope.usersItems(
    prefix: String,
    users: List<MemberRow>,
    usage: Usage,
    emptyText: String,
    navigator: HmaNavigator?,
) {
    val openApp: (String) -> Unit = { pkg ->
        navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
    }
    if (users.isEmpty()) {
        item(key = "$prefix:empty", contentType = "placeholder") { LibraryPlaceholderRow(emptyText) }
    }
    items(users, key = { "$prefix:app:${it.packageName}" }, contentType = { "app" }) { row ->
        MemberAppRow(row, openApp)
    }
    if (usage.profiles.isNotEmpty() || usage.defaultConfig) {
        item(key = "$prefix:also", contentType = "header") {
            SectionHeader(title = stringResource(R.string.library_also_used_by))
        }
    }
    items(usage.profiles.sorted(), key = { "$prefix:profile:$it" }, contentType = { "list" }) { profile ->
        ListRow(
            title = profile,
            subtitle = stringResource(R.string.library_profile),
            icon = painterResource(HmaIcons.Profile),
            onClickLabel = stringResource(R.string.library_open, profile),
            onClick = { navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = profile).toBundle()) },
        )
    }
    if (usage.defaultConfig) {
        item(key = "$prefix:defaults", contentType = "list") {
            val title = stringResource(R.string.shell_title_defaults)
            ListRow(
                title = title,
                subtitle = stringResource(R.string.overrides_defaults_use_set),
                icon = painterResource(R.drawable.outline_settings_24),
                onClickLabel = stringResource(R.string.library_open, title),
                onClick = { navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(editDefaults = true).toBundle()) },
            )
        }
    }
}

// endregion
