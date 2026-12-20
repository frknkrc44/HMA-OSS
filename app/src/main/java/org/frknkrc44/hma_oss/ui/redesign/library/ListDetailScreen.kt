package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ListRow
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerOptions
import org.frknkrc44.hma_oss.ui.redesign.picker.withRiskyHint
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmSheet
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberRiskyConfirmState

private enum class ListSegment { Members, Users }

/** List detail: name, type, "Apps in this list" and "Used by", plus Duplicate/Compare/Delete. */
@Composable
fun ListDetailScreen(viewModel: ListDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val comparison by viewModel.comparison.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val navigator = rememberHmaNavigator()
    val serviceStatus = collectServiceStatus()
    val resources = LocalResources.current

    var showDuplicate by rememberSaveable { mutableStateOf(false) }
    var showCompareChooser by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }

    LibraryEventsEffect(viewModel.events, feedback, navigator)

    val loaded = state as? ListDetailState.Loaded
    val title = when (val s = state) {
        ListDetailState.New -> stringResource(R.string.shell_title_new_list)
        is ListDetailState.Missing -> s.name
        is ListDetailState.Deleted -> s.name
        is ListDetailState.Loaded -> s.name
    }

    HmaScreen(
        title = title,
        subtitle = loaded?.let { LibraryLogic.typeLabel(it.isWhitelist).resolve(resources) },
        onBack = { navigator?.navigateUp() },
        snackbarHostState = snackbarHostState,
        serviceStatus = serviceStatus,
        actions = {
            LibraryHelpAction()
            if (loaded != null) {
                LibraryOverflowMenu { close ->
                    LibraryMenuItem(
                        label = stringResource(R.string.library_duplicate),
                        icon = R.drawable.baseline_call_split_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = { showDuplicate = true },
                        close = close,
                    )
                    LibraryMenuItem(
                        label = stringResource(R.string.library_compare),
                        icon = R.drawable.unfold_more_24px,
                        onClick = { showCompareChooser = true },
                        close = close,
                    )
                    LibraryMenuItem(
                        label = stringResource(R.string.library_delete),
                        icon = R.drawable.outline_delete_24,
                        enabled = !serviceStatus.isReadOnly,
                        onClick = {
                            if (loaded.usage.isUsed) showDeleteConfirm = true else viewModel.delete()
                        },
                        close = close,
                    )
                }
            }
        },
    ) { padding ->
        when (val s = state) {
            ListDetailState.New -> Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(HmaDimens.ScreenPadding),
            ) {
                NewListEditor(
                    initialIsWhitelist = viewModel.newListIsWhitelist,
                    validate = viewModel::validateListName,
                    onCreate = viewModel::createList,
                )
            }
            is ListDetailState.Missing -> EmptyState(
                icon = painterResource(R.drawable.inbox_text_24),
                title = stringResource(R.string.library_missing_title),
                body = stringResource(R.string.library_missing_body),
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is ListDetailState.Deleted -> EmptyState(
                icon = painterResource(R.drawable.outline_delete_24),
                title = stringResource(R.string.library_deleted_title, s.name),
                body = stringResource(R.string.library_deleted_body),
                actionLabel = stringResource(R.string.library_go_back),
                onAction = { navigator?.navigateUp() },
                modifier = Modifier.padding(padding),
            )
            is ListDetailState.Loaded -> ListDetailContent(
                state = s,
                padding = padding,
                navigator = navigator,
                viewModel = viewModel,
            )
        }
    }

    if (loaded != null) {
        if (showDuplicate) {
            val existing = remember(loaded) { loaded.otherLists.map { it.name }.toSet() + loaded.name }
            val initial = remember(loaded.name, existing) {
                LibraryLogic.copyName(existing) { n ->
                    if (n == 1) {
                        resources.getString(R.string.library_copy_name, loaded.name)
                    } else {
                        resources.getString(R.string.library_copy_name_numbered, loaded.name, n)
                    }
                }
            }
            ListNameDialog(
                title = stringResource(R.string.library_duplicate_title),
                initialName = initial,
                confirmLabel = stringResource(R.string.library_duplicate),
                validate = { viewModel.validateListName(it) },
                onConfirm = {
                    showDuplicate = false
                    viewModel.duplicate(it)
                },
                onDismiss = { showDuplicate = false },
            )
        }
        if (showCompareChooser) {
            CompareChooserDialog(
                listName = loaded.name,
                others = loaded.otherLists,
                onChoose = {
                    showCompareChooser = false
                    viewModel.compareWith(it)
                },
                onDismiss = { showCompareChooser = false },
            )
        }
        if (showDeleteConfirm) {
            ConfirmSheet(
                title = stringResource(R.string.library_delete_title, loaded.name),
                consequence = stringResource(
                    R.string.library_delete_consequence,
                    LibraryLogic.usageParts(loaded.usage).resolveJoined(resources),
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
        comparison?.let { result ->
            ComparisonSheet(
                listName = loaded.name,
                comparison = result,
                onDismiss = { viewModel.compareWith(null) },
            )
        }
    }
}

@Composable
private fun ListDetailContent(
    state: ListDetailState.Loaded,
    padding: PaddingValues,
    navigator: HmaNavigator?,
    viewModel: ListDetailViewModel,
) {
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    var segment by rememberSaveable { mutableIntStateOf(ListSegment.Members.ordinal) }
    var showMembersPicker by rememberSaveable { mutableStateOf(false) }
    var showUsersPicker by rememberSaveable { mutableStateOf(false) }
    val riskyConfirm = rememberRiskyConfirmState()
    var showEmptyMembersConfirm by rememberSaveable { mutableStateOf(false) }

    val openApp: (String) -> Unit = { pkg ->
        navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "header", contentType = "header") {
            ListHeader(
                name = state.name,
                isWhitelist = state.isWhitelist,
                readOnly = readOnly,
                validate = { viewModel.validateListName(it, currentName = state.name) },
                onRename = viewModel::rename,
            )
        }
        item(key = "segments", contentType = "segments") {
            SingleChoiceSegmentedButtonRow(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
            ) {
                val labels = listOf(
                    stringResource(R.string.library_segment_members, state.members.size),
                    stringResource(R.string.library_segment_users, state.users.size),
                )
                labels.forEachIndexed { index, label ->
                    SegmentedButton(
                        selected = segment == index,
                        onClick = { segment = index },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = labels.size),
                    ) { Text(label, maxLines = 2) }
                }
            }
        }
        when (ListSegment.entries[segment]) {
            ListSegment.Members -> {
                item(key = "members:intro", contentType = "intro") {
                    SegmentIntro(
                        text = stringResource(
                            if (state.isWhitelist) R.string.library_members_allow_explanation else R.string.library_members_hide_explanation,
                        ),
                        editDescription = stringResource(R.string.library_edit_members_description),
                        enabled = !readOnly,
                        onEdit = { showMembersPicker = true },
                    )
                }
                memberItems("members", state.members, openApp)
            }
            ListSegment.Users -> {
                item(key = "users:intro", contentType = "intro") {
                    SegmentIntro(
                        text = stringResource(
                            if (state.isWhitelist) R.string.library_users_allow_explanation else R.string.library_users_hide_explanation,
                        ),
                        editDescription = stringResource(R.string.library_edit_users_description),
                        enabled = !readOnly,
                        onEdit = { showUsersPicker = true },
                    )
                }
                if (state.users.isEmpty()) {
                    item(key = "users:empty", contentType = "placeholder") {
                        LibraryPlaceholderRow(stringResource(R.string.library_users_empty))
                    }
                }
                memberItems("users", state.users, openApp)
                if (state.usage.profiles.isNotEmpty() || state.usage.defaultConfig) {
                    item(key = "users:profiles-header", contentType = "header") {
                        SectionHeader(title = stringResource(R.string.library_also_used_by))
                    }
                }
                items(state.usage.profiles.sorted(), key = { "users:profile:$it" }, contentType = { "list" }) { profile ->
                    ListRow(
                        title = profile,
                        subtitle = stringResource(R.string.library_profile),
                        icon = painterResource(HmaIcons.Profile),
                        onClickLabel = stringResource(R.string.library_open, profile),
                        onClick = {
                            navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = profile).toBundle())
                        },
                    )
                }
                if (state.usage.defaultConfig) {
                    item(key = "users:defaults", contentType = "list") {
                        val title = stringResource(R.string.shell_title_defaults)
                        ListRow(
                            title = title,
                            subtitle = stringResource(R.string.library_defaults_use_list),
                            icon = painterResource(R.drawable.outline_settings_24),
                            onClickLabel = stringResource(R.string.library_open, title),
                            onClick = {
                                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(editDefaults = true).toBundle())
                            },
                        )
                    }
                }
            }
        }
    }

    if (showMembersPicker) {
        AppPickerDialog(
            title = stringResource(R.string.library_picker_members_title, state.name),
            initialSelection = state.memberPackages,
            onDismiss = { showMembersPicker = false },
            onConfirm = { picked ->
                showMembersPicker = false
                if (picked.isEmpty()) showEmptyMembersConfirm = true else viewModel.setMembers(picked)
            },
            // Like the legacy member picker (hideMyself = false), the manager app can be a member
            options = remember { AppPickerOptions(includeManagerApp = true) },
        )
    }
    if (showUsersPicker) {
        val currentUsers = state.usage.apps
        val willBeRestricted = stringResource(R.string.library_hint_will_be_restricted)
        val otherMode = stringResource(
            if (state.isWhitelist) R.string.library_disabled_other_mode_allow else R.string.library_disabled_other_mode_hide,
        )
        val options = remember(state.isWhitelist, currentUsers, resources) {
            AppPickerOptions(
                hint = { row, selected ->
                    when {
                        !row.restricted -> if (selected) willBeRestricted else null
                        row.profileName != null && row.useWhitelist == state.isWhitelist &&
                            selected != (row.packageName in currentUsers) ->
                            resources.getString(R.string.library_hint_will_be_unlinked, row.profileName)
                        else -> null
                    }
                },
                disabledReason = { row ->
                    if (row.restricted && row.useWhitelist != state.isWhitelist) otherMode else null
                },
            )
        }.withRiskyHint()
        AppPickerDialog(
            title = stringResource(R.string.library_picker_users_title, state.name),
            initialSelection = currentUsers,
            onDismiss = { showUsersPicker = false },
            onConfirm = { picked ->
                showUsersPicker = false
                // Only apps that start using the list are restricted or changed
                riskyConfirm.guard(picked - currentUsers, hasOtherChanges = (currentUsers - picked).isNotEmpty()) { excluded ->
                    viewModel.setUsers(picked - excluded)
                }
            },
            options = options,
        )
    }
    if (showEmptyMembersConfirm) {
        ConfirmSheet(
            title = stringResource(R.string.library_empty_members_title),
            consequence = stringResource(R.string.library_empty_members_body, state.name),
            confirmLabel = stringResource(R.string.library_delete_list),
            dismissLabel = stringResource(R.string.library_keep_list),
            icon = painterResource(R.drawable.outline_delete_24),
            onConfirm = {
                showEmptyMembersConfirm = false
                viewModel.delete()
            },
            onDismissRequest = { showEmptyMembersConfirm = false },
        )
    }
    RiskyConfirmSheet(riskyConfirm)
}

private fun LazyListScope.memberItems(prefix: String, rows: List<MemberRow>, onOpen: (String) -> Unit) {
    items(rows, key = { "$prefix:${it.packageName}" }, contentType = { "app" }) { row ->
        MemberAppRow(row, onOpen)
    }
}

@Composable
internal fun MemberAppRow(row: MemberRow, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    AppRow(
        label = row.label,
        packageName = row.packageName,
        icon = rememberAppIcon(row.packageName),
        summary = if (row.installed) null else stringResource(R.string.library_not_installed),
        trailing = if (row.installed) AppRowTrailing.Chevron else AppRowTrailing.None,
        onClickLabel = stringResource(R.string.library_open_app, row.label),
        enabled = row.installed,
        onClick = { onOpen(row.packageName) },
        modifier = modifier,
    )
}

@Composable
private fun ListHeader(
    name: String,
    isWhitelist: Boolean,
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
                        contentDescription = stringResource(R.string.library_rename_description),
                    )
                }
            }
        }
        TypeBadge(isWhitelist)
    }
}

@Composable
private fun TypeBadge(isWhitelist: Boolean) {
    val resources = LocalResources.current
    val type = LibraryLogic.typeLabel(isWhitelist).resolve(resources)
    val fixed = stringResource(R.string.library_type_fixed)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$type. $fixed" },
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Icon(listTypeIcon(isWhitelist), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(type, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            fixed,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SegmentIntro(text: String, editDescription: String, enabled: Boolean, onEdit: () -> Unit) {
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
        TextButton(
            onClick = onEdit,
            enabled = enabled,
            modifier = Modifier
                .heightIn(min = HmaDimens.MinTouchTarget)
                .semantics { contentDescription = editDescription },
        ) {
            Icon(painterResource(R.drawable.outline_edit_24), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.library_edit))
        }
    }
}

@Composable
private fun CompareChooserDialog(
    listName: String,
    others: List<ListSummary>,
    onChoose: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.library_compare_choose, listName)) },
        text = {
            if (others.isEmpty()) {
                Text(stringResource(R.string.library_compare_no_lists))
            } else {
                LazyColumn(Modifier.heightIn(max = 400.dp)) {
                    items(others, key = { it.name }) { other ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = HmaDimens.MinTouchTarget)
                                .clickable(role = Role.Button) { onChoose(other.name) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(listTypeIcon(other.isWhitelist), contentDescription = null)
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(other.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    LibraryLogic.listSubtitle(other).joinedText(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.library_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComparisonSheet(listName: String, comparison: ListComparison, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(Modifier.navigationBarsPadding()) {
            item(key = "title") {
                Text(
                    stringResource(R.string.library_compare_title, listName, comparison.otherName),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)
                        .semantics { heading() },
                )
            }
            compareSection(
                "this",
                UiText.Res(R.string.library_compare_only_in, listOf(listName, comparison.onlyInThis.size)),
                comparison.onlyInThis,
            )
            compareSection(
                "other",
                UiText.Res(R.string.library_compare_only_in, listOf(comparison.otherName, comparison.onlyInOther.size)),
                comparison.onlyInOther,
            )
            compareSection(
                "both",
                UiText.Res(R.string.library_compare_in_both, listOf(comparison.inBoth.size)),
                comparison.inBoth,
            )
        }
    }
}

private fun LazyListScope.compareSection(prefix: String, title: UiText, rows: List<MemberRow>) {
    item(key = "$prefix:header", contentType = "header") {
        SectionHeader(title = title.resolve(LocalResources.current))
    }
    if (rows.isEmpty()) {
        item(key = "$prefix:none", contentType = "placeholder") {
            LibraryPlaceholderRow(stringResource(R.string.library_compare_none))
        }
    }
    items(rows, key = { "$prefix:${it.packageName}" }, contentType = { "app" }) { row ->
        AppRow(
            label = row.label,
            packageName = row.packageName,
            icon = rememberAppIcon(row.packageName),
            summary = if (row.installed) null else stringResource(R.string.library_not_installed),
            onClick = {},
            enabled = false,
        )
    }
}
