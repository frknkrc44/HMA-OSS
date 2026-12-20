package org.frknkrc44.hma_oss.ui.redesign.profiles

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryLogic
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryMenuItem
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryOverflowMenu
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryPlaceholderRow
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameDialog
import org.frknkrc44.hma_oss.ui.redesign.library.ListNameField
import org.frknkrc44.hma_oss.ui.redesign.library.MemberAppRow
import org.frknkrc44.hma_oss.ui.redesign.library.MemberRow
import org.frknkrc44.hma_oss.ui.redesign.library.resolveJoined
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerOptions
import org.frknkrc44.hma_oss.ui.redesign.picker.withRiskyHint
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmSheet
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberRiskyConfirmState

/**
 * Profile detail: name, what the profile does, "Edit settings" (App detail in profile mode),
 * "Used by", "Use for new apps", out-of-sync apps, plus Duplicate/Delete. Without a name it
 * shows the "New profile" form and turns into the created profile's detail.
 */
@Composable
fun ProfileDetailScreen(viewModel: ProfileDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val navigator = rememberHmaNavigator()
    val serviceStatus = collectServiceStatus()
    val resources = LocalResources.current

    var showDuplicate by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    ProfileEventsEffect(viewModel.events, feedback, navigator)

    val loaded = state as? ProfileDetailState.Loaded
    val title = when (val s = state) {
        is ProfileDetailState.New -> stringResource(R.string.shell_title_new_profile)
        is ProfileDetailState.Missing -> s.name
        is ProfileDetailState.Deleted -> s.name
        is ProfileDetailState.Loaded -> s.name
    }

    HmaScreen(
        title = title,
        subtitle = if (loaded != null) stringResource(R.string.profiles_subtitle) else null,
        onBack = { navigator?.navigateUp() },
        snackbarHostState = snackbarHostState,
        serviceStatus = serviceStatus,
        actions = {
            if (loaded != null) {
                LibraryOverflowMenu { close ->
                    LibraryMenuItem(
                        label = stringResource(R.string.profiles_duplicate),
                        icon = R.drawable.baseline_call_split_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = { showDuplicate = true },
                        close = close,
                    )
                    LibraryMenuItem(
                        label = stringResource(R.string.profiles_delete),
                        icon = R.drawable.outline_delete_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = { showDeleteConfirm = true },
                        close = close,
                    )
                }
            }
        },
    ) { padding ->
        when (val s = state) {
            is ProfileDetailState.New -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(HmaDimens.ScreenPadding),
            ) {
                NewProfileForm(
                    state = s,
                    validate = { viewModel.validateProfileName(it) },
                    onCreate = viewModel::create,
                )
            }
            is ProfileDetailState.Missing -> EmptyState(
                icon = painterResource(HmaIcons.Profile),
                title = stringResource(R.string.profiles_missing_title),
                body = stringResource(R.string.profiles_missing_body),
                actionLabel = stringResource(R.string.profiles_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is ProfileDetailState.Deleted -> EmptyState(
                icon = painterResource(R.drawable.outline_delete_24),
                title = stringResource(R.string.profiles_deleted_title, s.name),
                body = stringResource(R.string.profiles_deleted_body),
                actionLabel = stringResource(R.string.profiles_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is ProfileDetailState.Loaded -> ProfileDetailContent(s, padding, navigator, viewModel)
        }
    }

    if (loaded != null) {
        if (showDuplicate) {
            val initial = remember(loaded.name) {
                LibraryLogic.copyName(viewModel.profileNames) { n ->
                    if (n == 1) {
                        resources.getString(R.string.profiles_copy_name, loaded.name)
                    } else {
                        resources.getString(R.string.profiles_copy_name_numbered, loaded.name, n)
                    }
                }
            }
            ListNameDialog(
                title = stringResource(R.string.profiles_duplicate_title),
                initialName = initial,
                confirmLabel = stringResource(R.string.profiles_duplicate),
                validate = { viewModel.validateProfileName(it) },
                onConfirm = {
                    showDuplicate = false
                    viewModel.duplicate(it)
                },
                onDismiss = { showDuplicate = false },
            )
        }
        if (showDeleteConfirm) {
            ConfirmSheet(
                title = stringResource(R.string.profiles_delete_title, loaded.name),
                consequence = ProfilesLogic.deleteConsequence(loaded.usage).joinToString(" ") { it.resolve(resources) },
                confirmLabel = stringResource(R.string.profiles_delete),
                dismissLabel = stringResource(R.string.profiles_cancel),
                icon = painterResource(R.drawable.outline_delete_24),
                onConfirm = {
                    showDeleteConfirm = false
                    viewModel.delete()
                },
                onDismissRequest = { showDeleteConfirm = false },
            )
        }
    }
}

@Composable
private fun ProfileDetailContent(
    state: ProfileDetailState.Loaded,
    padding: PaddingValues,
    navigator: HmaNavigator?,
    viewModel: ProfileDetailViewModel,
) {
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    var showUsersPicker by rememberSaveable { mutableStateOf(false) }
    val riskyConfirm = rememberRiskyConfirmState()
    var pendingUsers by rememberSaveable { mutableStateOf<List<String>?>(null) }

    val openApp: (String) -> Unit = { pkg ->
        navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
    }
    val editSettings = {
        navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(profileName = state.name).toBundle())
        Unit
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            ProfileHeader(
                name = state.name,
                readOnly = readOnly,
                validate = { viewModel.validateProfileName(it, currentName = state.name) },
                onRename = viewModel::rename,
            )
        }
        item(key = "summary", contentType = "summary") {
            SummaryCard(state, onEditSettings = editSettings)
        }

        item(key = "users:header", contentType = "header") {
            SectionHeader(
                title = stringResource(R.string.profiles_section_used_by, state.users.size),
                actionLabel = if (readOnly) null else stringResource(R.string.profiles_edit),
                onAction = if (readOnly) null else ({ showUsersPicker = true }),
            )
        }
        item(key = "users:intro", contentType = "intro") {
            BodyText(stringResource(R.string.profiles_users_explanation))
        }
        if (state.users.isEmpty()) {
            item(key = "users:empty", contentType = "placeholder") {
                LibraryPlaceholderRow(stringResource(R.string.profiles_users_empty))
            }
        }
        items(state.users, key = { "users:${it.packageName}" }, contentType = { "app" }) { row ->
            MemberAppRow(row, openApp)
        }

        item(key = "defaults", contentType = "setting") {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            val linked = state.defaultsProfile == state.name
            SettingRow(
                title = stringResource(R.string.profiles_defaults_title),
                summary = when {
                    linked -> stringResource(R.string.profiles_defaults_on)
                    state.defaultsProfile != null -> stringResource(R.string.profiles_defaults_off_other, state.defaultsProfile)
                    state.defaultsExist -> stringResource(R.string.profiles_defaults_off_none)
                    else -> stringResource(R.string.profiles_defaults_off_missing)
                },
                icon = painterResource(R.drawable.outline_settings_24),
                trailing = SettingRowTrailing.Switch(linked) { viewModel.setDefaultsUseProfile(it) },
                enabled = !readOnly,
            )
        }

        if (state.outOfSync.isNotEmpty()) {
            item(key = "sync:header", contentType = "header") {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SectionHeader(
                    title = stringResource(R.string.profiles_section_out_of_sync, state.outOfSync.size),
                    actionLabel = if (readOnly) null else stringResource(R.string.profiles_reapply_all),
                    onAction = if (readOnly) null else viewModel::reapplyAll,
                )
            }
            item(key = "sync:intro", contentType = "intro") {
                BodyText(stringResource(R.string.profiles_out_of_sync_explanation))
            }
            items(state.outOfSync, key = { "sync:${it.packageName}" }, contentType = { "sync" }) { row ->
                OutOfSyncRow(
                    row = row,
                    profileName = state.name,
                    readOnly = readOnly,
                    onOpen = openApp,
                    onReapply = { viewModel.reapply(row.packageName) },
                    onDetach = { viewModel.detach(row.packageName) },
                )
            }
        }
        item(key = "bottom", contentType = "spacer") { Spacer(Modifier.heightIn(min = 24.dp)) }
    }

    if (showUsersPicker) {
        val currentUsers = state.usage.apps
        val willBeRestricted = stringResource(R.string.profiles_hint_will_be_restricted)
        val willBeReplaced = stringResource(R.string.profiles_hint_will_be_replaced)
        val willBeUnlinked = stringResource(R.string.profiles_hint_will_be_unlinked)
        val options = remember(state.name, currentUsers, resources) {
            AppPickerOptions(
                hint = { row, selected ->
                    val linkedHere = row.packageName in currentUsers
                    when {
                        !row.restricted -> if (selected) willBeRestricted else null
                        linkedHere -> if (!selected) willBeUnlinked else null
                        !selected -> null
                        row.profileName != null -> resources.getString(R.string.profiles_hint_switches_profile, row.profileName)
                        else -> willBeReplaced
                    }
                },
            )
        }.withRiskyHint()
        AppPickerDialog(
            title = stringResource(R.string.profiles_picker_users_title, state.name),
            initialSelection = currentUsers,
            onDismiss = { showUsersPicker = false },
            onConfirm = { picked ->
                showUsersPicker = false
                // Only apps that get linked are restricted or changed
                riskyConfirm.guard(picked - currentUsers, hasOtherChanges = (currentUsers - picked).isNotEmpty()) { excluded ->
                    val users = picked - excluded
                    if (users != currentUsers) {
                        if (viewModel.replacedSetups(users).isEmpty()) viewModel.setUsers(users) else pendingUsers = ArrayList(users)
                    }
                }
            },
            options = options,
        )
    }
    pendingUsers?.let { picked ->
        val replaced = remember(picked) { viewModel.replacedSetups(picked.toSet()).size }
        ConfirmSheet(
            title = stringResource(R.string.profiles_replace_title),
            consequence = resources.getQuantityString(R.plurals.profiles_replace_body, replaced, replaced, state.name),
            confirmLabel = stringResource(R.string.profiles_replace_confirm),
            dismissLabel = stringResource(R.string.profiles_cancel),
            destructive = false,
            icon = painterResource(HmaIcons.Profile),
            onConfirm = {
                pendingUsers = null
                viewModel.setUsers(picked.toSet())
            },
            onDismissRequest = { pendingUsers = null },
        )
    }
    RiskyConfirmSheet(riskyConfirm)
}

@Composable
private fun BodyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
    )
}

@Composable
private fun ProfileHeader(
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
                }) { Text(stringResource(R.string.profiles_cancel)) }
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
                        contentDescription = stringResource(R.string.profiles_rename_description),
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(state: ProfileDetailState.Loaded, onEditSettings: () -> Unit) {
    val resources = LocalResources.current
    val lines = remember(state.summary, resources) { ProfilesLogic.summaryLines(state.summary).map { it.resolve(resources) } }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.profiles_what_it_does),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            // One text node so TalkBack reads the summary in one go
            Text(
                lines.joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (state.justCreated && state.summary.choosesNothing) {
                Text(
                    stringResource(R.string.profiles_created_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.size(4.dp))
            // Stays enabled while read-only: App detail then shows the profile with disabled controls
            val emphasize = state.summary.choosesNothing
            val content: @Composable () -> Unit = {
                Icon(painterResource(R.drawable.outline_edit_24), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.profiles_edit_settings))
            }
            if (emphasize) {
                Button(onClick = onEditSettings, modifier = Modifier.heightIn(min = HmaDimens.MinTouchTarget)) { content() }
            } else {
                OutlinedButton(onClick = onEditSettings, modifier = Modifier.heightIn(min = HmaDimens.MinTouchTarget)) { content() }
            }
        }
    }
}

@Composable
private fun OutOfSyncRow(
    row: MemberRow,
    profileName: String,
    readOnly: Boolean,
    onOpen: (String) -> Unit,
    onReapply: () -> Unit,
    onDetach: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        AppRow(
            label = row.label,
            packageName = row.packageName,
            icon = rememberAppIcon(row.packageName),
            summary = if (row.installed) null else stringResource(R.string.library_not_installed),
            onClickLabel = stringResource(R.string.library_open_app, row.label),
            enabled = row.installed,
            onClick = { onOpen(row.packageName) },
        )
        val reapplyDescription = stringResource(R.string.profiles_reapply_description, profileName, row.label)
        val detachDescription = stringResource(R.string.profiles_detach_description, row.label, profileName)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = HmaDimens.ScreenPadding),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(
                onClick = onDetach,
                enabled = !readOnly,
                modifier = Modifier.semantics { contentDescription = detachDescription },
            ) { Text(stringResource(R.string.profiles_detach)) }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onReapply,
                enabled = !readOnly,
                modifier = Modifier.semantics { contentDescription = reapplyDescription },
            ) { Text(stringResource(R.string.profiles_reapply)) }
        }
    }
}

/** "Used by" parts of a row: "Used by 4 apps · Defaults for new apps". */
@Composable
internal fun profileUsageText(item: ProfileItem): String =
    ProfilesLogic.usageText(item.users, item.usedByDefaults).resolveJoined(LocalResources.current)
