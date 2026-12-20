package org.frknkrc44.hma_oss.ui.redesign.apps

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import icu.nullptr.hidemyapplist.util.WikiUtils
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.FilterOption
import org.frknkrc44.hma_oss.ui.compose.components.SelectionTopBar
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.util.AppIconCache
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailPane
import org.frknkrc44.hma_oss.ui.redesign.picker.AppFilterChips
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import org.frknkrc44.hma_oss.ui.redesign.shell.AdaptiveLayout
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPanePlaceholder
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.ListDetailLayout
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.PaneMode
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmSheet
import org.frknkrc44.hma_oss.ui.redesign.shell.currentWindowWidthDp
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberRiskyConfirmState

/** Content max width of the list in single-pane layouts. */
private val ContentMaxWidth = 840.dp

/** Sheet currently shown by the Apps tab; [arg] is a package or profile name. */
private enum class SheetKind { RISKY, RESTRICT, REMOVE, ADD_LISTS, APPLY_PROFILE, REVIEW_PROFILE, COPY_SOURCE, REVIEW_COPY }

private data class SheetRequest(val kind: SheetKind, val arg: String? = null) {
    companion object {
        val Saver: Saver<SheetRequest?, Any> = listSaver(
            save = { if (it == null) emptyList() else listOf(it.kind.name, it.arg.orEmpty()) },
            restore = { values ->
                if (values.isEmpty()) {
                    null
                } else {
                    SheetRequest(SheetKind.valueOf(values[0]), values[1].ifEmpty { null })
                }
            },
        )
    }
}

/**
 * Apps tab. On wide windows ([PaneMode.ListDetail]) the app detail of the opened app is shown
 * next to the list ([AppsViewModel.openedPackage]); otherwise opening an app navigates to
 * `nav_app_detail`. When the window becomes narrow while an app is open in the pane, that app is
 * opened full screen. Selection mode keeps the pane: the list shows checkboxes and the pane keeps
 * showing the opened app (bulk edits update it live).
 */
@Composable
fun AppsScreen(viewModel: AppsViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val openedPackage by viewModel.openedPackage.collectAsStateWithLifecycle()
    val windowWidthDp = currentWindowWidthDp()
    val paneMode = AdaptiveLayout.paneMode(windowWidthDp)
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val navigator = rememberHmaNavigator()
    var sheet by rememberSaveable(stateSaver = SheetRequest.Saver) { mutableStateOf<SheetRequest?>(null) }
    val riskyConfirm = rememberRiskyConfirmState()

    LaunchedEffect(viewModel, feedback) {
        viewModel.events.collect { edit -> scope.launch { feedback.report(edit, resources) } }
    }

    val twoPane = paneMode == PaneMode.ListDetail
    BackHandler(enabled = twoPane && openedPackage != null && !state.inSelectionMode) { viewModel.openInPane(null) }
    BackHandler(enabled = state.inSelectionMode) { viewModel.clearSelection() }

    val showApp: (String) -> Unit = { pkg ->
        if (twoPane) {
            viewModel.openInPane(pkg)
        } else {
            navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
        }
    }
    LaunchedEffect(windowWidthDp > 0, paneMode, navigator) {
        if (AdaptiveLayout.pendingFullScreen(windowWidthDp, openedPackage) != null && navigator != null) {
            viewModel.takeOpenedForFullScreen()?.let { pkg ->
                navigator.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
            }
        }
    }

    val openApp: (String) -> Unit = { pkg ->
        if (AppsLogic.needsRiskyWarning(pkg, PrefManager.bypassRiskyPackageWarning, Constants.riskyPackages.asList())) {
            sheet = SheetRequest(SheetKind.RISKY, pkg)
        } else {
            showApp(pkg)
        }
    }
    val openLibrary: () -> Unit = { navigator?.navigateToTopLevel(R.id.nav_library) }

    // Hoisted so the scroll position survives switching between one and two panes
    val listState = rememberLazyListState()
    val list: @Composable () -> Unit = {
        AppsScreenContent(
            state = state,
            listState = listState,
            openedPackage = if (twoPane) openedPackage else null,
            snackbarHostState = snackbarHostState,
            icon = { rememberAppIcon(it) },
            onQueryChange = viewModel::setQueryText,
            onFilterChange = viewModel::setFilter,
            onTypesChange = viewModel::setTypes,
            onClearFilters = viewModel::clearFilters,
            onSortChange = viewModel::setSort,
            onRefresh = {
                AppIconCache.clear()
                viewModel.refresh()
            },
            onOpenDefaults = {
                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(editDefaults = true).toBundle())
            },
            onOpenBulkHelp = { navigator?.openUri(WikiUtils.bulkConfigWizardURL) },
            onSetUpTogether = {
                val selected = AppsLogic.selectionInDisplayOrder(state.rows.orEmpty(), state.selection)
                if (selected.isNotEmpty()) {
                    navigator?.navigate(
                        R.id.nav_app_detail,
                        AppDetailFragmentArgs(bulkPackages = selected.toTypedArray()).toBundle(),
                    )
                }
            },
            onOpen = openApp,
            onToggleSelection = viewModel::toggleSelection,
            onClearSelection = viewModel::clearSelection,
            onSelectAll = viewModel::toggleSelectAllVisible,
            onDismissTip = viewModel::dismissSelectionTip,
            onSheet = { kind ->
                // Apps whose setup the action restricts or changes; copy targets are known once the source is picked
                val changed = when (kind) {
                    SheetKind.RESTRICT -> state.selectionInfo.unrestricted
                    SheetKind.ADD_LISTS, SheetKind.APPLY_PROFILE -> state.selection
                    else -> emptySet()
                }
                riskyConfirm.guard(changed) { excluded ->
                    viewModel.deselect(excluded)
                    sheet = SheetRequest(kind)
                }
            },
        )
    }
    if (twoPane) {
        ListDetailLayout(
            list = list,
            detail = {
                val pkg = openedPackage
                if (pkg == null) {
                    DetailPanePlaceholder(
                        icon = painterResource(R.drawable.outline_android_24),
                        title = stringResource(R.string.apps_pane_empty_title),
                        body = stringResource(R.string.apps_pane_empty_body),
                    )
                } else {
                    AppDetailPane(packageName = pkg, onClose = { viewModel.openInPane(null) })
                }
            },
        )
    } else {
        list()
    }
    RiskyConfirmSheet(riskyConfirm)

    val request = sheet ?: return
    val dismiss = { sheet = null }
    val count = state.selectionInfo.count
    when (request.kind) {
        SheetKind.RISKY -> ConfirmSheet(
            title = stringResource(R.string.app_warning_risky_package_title),
            consequence = stringResource(R.string.app_warning_risky_package_desc),
            confirmLabel = stringResource(R.string.apps_risky_open),
            dismissLabel = stringResource(R.string.apps_cancel),
            icon = painterResource(R.drawable.ic_warning_24),
            onConfirm = {
                dismiss()
                val pkg = request.arg ?: return@ConfirmSheet
                showApp(pkg)
            },
            onDismissRequest = dismiss,
        )
        SheetKind.RESTRICT -> {
            val toRestrict = state.selectionInfo.unrestricted.size
            val already = state.selectionInfo.restricted.size
            val body = stringResource(R.string.apps_restrict_body)
            ConfirmSheet(
                title = pluralStringResource(R.plurals.apps_restrict_title, toRestrict, toRestrict),
                consequence = if (already > 0) {
                    stringResource(
                        R.string.apps_two_sentences,
                        body,
                        pluralStringResource(R.plurals.apps_restrict_already, already, already),
                    )
                } else {
                    body
                },
                confirmLabel = stringResource(R.string.apps_restrict_confirm),
                dismissLabel = stringResource(R.string.apps_cancel),
                destructive = false,
                icon = painterResource(HmaIcons.Restricted),
                onConfirm = {
                    dismiss()
                    viewModel.restrictSelected()
                },
                onDismissRequest = dismiss,
            )
        }
        SheetKind.REMOVE -> {
            val toRemove = state.selectionInfo.restricted.size
            ConfirmSheet(
                title = pluralStringResource(R.plurals.apps_remove_title, toRemove, toRemove),
                consequence = pluralStringResource(R.plurals.apps_remove_body, toRemove, toRemove),
                confirmLabel = stringResource(R.string.apps_remove_confirm),
                dismissLabel = stringResource(R.string.apps_cancel),
                icon = painterResource(R.drawable.outline_delete_24),
                onConfirm = {
                    dismiss()
                    viewModel.unrestrictSelected()
                },
                onDismissRequest = dismiss,
            )
        }
        SheetKind.ADD_LISTS -> AddListsSheet(
            lists = state.lists,
            selectionCount = count,
            onConfirm = { names ->
                dismiss()
                viewModel.addListsToSelected(names)
            },
            onOpenLibrary = {
                dismiss()
                openLibrary()
            },
            onDismiss = dismiss,
        )
        SheetKind.APPLY_PROFILE -> ApplyProfileSheet(
            profiles = state.profiles,
            onPick = { name -> sheet = SheetRequest(SheetKind.REVIEW_PROFILE, name) },
            onOpenLibrary = {
                dismiss()
                openLibrary()
            },
            onDismiss = dismiss,
        )
        SheetKind.REVIEW_PROFILE -> {
            val name = request.arg
            if (name == null) {
                LaunchedEffect(Unit) { dismiss() }
            } else {
                ProfileReviewSheet(
                    profileName = name,
                    preview = remember(name, state.selection, state.rows) { viewModel.profilePreview(name) },
                    onConfirm = {
                        dismiss()
                        viewModel.applyProfileToSelected(name)
                    },
                    onDismiss = dismiss,
                )
            }
        }
        SheetKind.COPY_SOURCE -> CopySourceSheet(
            sources = remember(state.rows, state.selection) {
                AppsLogic.copySources(state.rows.orEmpty(), state.selection)
            },
            icon = { rememberAppIcon(it) },
            onPick = { pkg ->
                dismiss()
                riskyConfirm.guard(state.selection - pkg) { excluded ->
                    viewModel.deselect(excluded)
                    sheet = SheetRequest(SheetKind.REVIEW_COPY, pkg)
                }
            },
            onDismiss = dismiss,
        )
        SheetKind.REVIEW_COPY -> {
            val from = request.arg.orEmpty()
            val preview = remember(from, state.selection, state.rows) { viewModel.previewCopy(from) }
            when (preview) {
                is EditResult.Success -> CopyReviewSheet(
                    sourceLabel = state.rows?.firstOrNull { it.packageName == from }?.label ?: from,
                    preview = preview.value,
                    onConfirm = { mode ->
                        dismiss()
                        viewModel.copySetupToSelected(from, mode)
                    },
                    onDismiss = dismiss,
                )
                is EditResult.Failure -> LaunchedEffect(preview) {
                    dismiss()
                    feedback.showError(preview.error)
                }
            }
        }
    }
}

private suspend fun EditFeedback.report(edit: AppsEdit, resources: android.content.res.Resources) {
    val result = edit.result
    val message = edit.message
    if (result is EditResult.Success && !result.changed) {
        if (message != null) {
            snackbarHostState.showSnackbar(message.unchangedText(resources), duration = SnackbarDuration.Short)
        }
        return
    }
    show(result, message?.text(resources).orEmpty())
}

/** Stateless Apps tab: top bar, search, chips and list. */
@Composable
private fun AppsScreenContent(
    state: AppsUiState,
    openedPackage: String?,
    listState: LazyListState,
    snackbarHostState: SnackbarHostState,
    icon: @Composable (String) -> Any?,
    onQueryChange: (String) -> Unit,
    onFilterChange: (AppsFilter) -> Unit,
    onTypesChange: (AppTypes) -> Unit,
    onClearFilters: () -> Unit,
    onSortChange: (SortMethod, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenDefaults: () -> Unit,
    onOpenBulkHelp: () -> Unit,
    onSetUpTogether: () -> Unit,
    onOpen: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onDismissTip: () -> Unit,
    onSheet: (SheetKind) -> Unit,
) {
    val selectionMode = state.inSelectionMode
    HmaScreen(
        title = stringResource(R.string.shell_nav_apps),
        snackbarHostState = snackbarHostState,
        actions = {
            SelectAllButton(allSelected = false, enabled = state.visible.isNotEmpty(), onClick = onSelectAll)
            AppsOverflowMenu(state.sort, onSortChange, onRefresh, onOpenDefaults, onOpenBulkHelp)
        },
        topBar = if (selectionMode) {
            {
                SelectionTopBar(
                    title = pluralStringResource(R.plurals.apps_selected_count, state.selectionInfo.count, state.selectionInfo.count),
                    onClose = onClearSelection,
                    closeContentDescription = stringResource(R.string.apps_exit_selection),
                    actions = {
                        SelectAllButton(allSelected = state.allVisibleSelected, enabled = true, onClick = onSelectAll)
                        SelectionActions(state.selectionInfo, onSheet, onSetUpTogether)
                    },
                )
            }
        } else {
            null
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        Box(
            Modifier
                .fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(layoutDirection),
                    end = padding.calculateEndPadding(layoutDirection),
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth(),
            ) {
                AppsSearchField(state.query.text, onQueryChange)
                AppsChips(state.query, state.restrictedCount, onFilterChange, onTypesChange)
                if (state.showSelectionTip) SelectionTip(onDismiss = onDismissTip)
                PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = onRefresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AppsList(
                        state = state,
                        icon = icon,
                        highlightedPackage = openedPackage,
                        listState = listState,
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
                        onOpen = onOpen,
                        onToggleSelection = onToggleSelection,
                        onRefresh = onRefresh,
                        onClearFilters = onClearFilters,
                        onShowAll = { onFilterChange(AppsFilter.ALL) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionActions(
    info: SelectionInfo,
    onSheet: (SheetKind) -> Unit,
    onSetUpTogether: () -> Unit,
) {
    val readOnly = LocalReadOnly.current
    IconButton(onClick = { onSheet(SheetKind.APPLY_PROFILE) }, enabled = !readOnly) {
        Icon(painterResource(HmaIcons.Profile), stringResource(R.string.apps_selection_apply_profile))
    }
    IconButton(onClick = { onSheet(SheetKind.ADD_LISTS) }, enabled = !readOnly) {
        Icon(painterResource(HmaIcons.Lists), stringResource(R.string.apps_selection_add_lists))
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_24px), stringResource(R.string.apps_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            fun open(kind: SheetKind) {
                expanded = false
                onSheet(kind)
            }
            if (readOnly) {
                Text(
                    text = stringResource(R.string.apps_selection_read_only),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.apps_selection_restrict)) },
                leadingIcon = { Icon(painterResource(HmaIcons.Restricted), null) },
                enabled = !readOnly && info.unrestricted.isNotEmpty(),
                onClick = { open(SheetKind.RESTRICT) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.apps_selection_set_up_together)) },
                leadingIcon = { Icon(painterResource(R.drawable.outline_edit_24), null) },
                enabled = !readOnly,
                onClick = {
                    expanded = false
                    onSetUpTogether()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.apps_selection_copy_setup)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_call_split_24), null) },
                enabled = !readOnly,
                onClick = { open(SheetKind.COPY_SOURCE) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.apps_selection_remove)) },
                leadingIcon = { Icon(painterResource(R.drawable.outline_delete_24), null) },
                enabled = !readOnly && info.restricted.isNotEmpty(),
                onClick = { open(SheetKind.REMOVE) },
            )
        }
    }
}

/** Selects every app shown, or (when they all are) clears the selection. */
@Composable
private fun SelectAllButton(allSelected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val label = stringResource(
        if (allSelected) R.string.apps_selection_clear_all else R.string.apps_selection_select_all,
    )
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            painterResource(if (allSelected) R.drawable.ic_deselect_24 else R.drawable.check_box_24px),
            contentDescription = label,
        )
    }
}

@Composable
private fun SelectionTip(onDismiss: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp),
        ) {
            Icon(painterResource(R.drawable.outline_info_24), contentDescription = null)
            Text(
                text = stringResource(R.string.apps_selection_tip),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            )
            IconButton(onClick = onDismiss) {
                Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.apps_selection_tip_dismiss))
            }
        }
    }
}

@Composable
private fun AppsOverflowMenu(
    sort: AppsSort,
    onSortChange: (SortMethod, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenDefaults: () -> Unit,
    onOpenBulkHelp: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_24px), stringResource(R.string.apps_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.shell_title_defaults)) },
                leadingIcon = { Icon(painterResource(R.drawable.outline_settings_24), null) },
                onClick = {
                    expanded = false
                    onOpenDefaults()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.refresh)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_refresh_24), null) },
                onClick = {
                    expanded = false
                    onRefresh()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.apps_bulk_help)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_help_outline_24), null) },
                onClick = {
                    expanded = false
                    onOpenBulkHelp()
                },
            )
            HorizontalDivider()
            Text(
                text = stringResource(R.string.list_sorting),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            SortMethod.entries.forEach { method ->
                val isSelected = method == sort.method
                DropdownMenuItem(
                    text = { Text(stringResource(method.labelRes)) },
                    onClick = {
                        onSortChange(method, sort.reverse)
                        expanded = false
                    },
                    trailingIcon = { RadioButton(selected = isSelected, onClick = null) },
                    modifier = Modifier.semantics { selected = isSelected },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_reverse_order)) },
                onClick = { onSortChange(sort.method, !sort.reverse) },
                trailingIcon = { Checkbox(checked = sort.reverse, onCheckedChange = null) },
                modifier = Modifier.semantics { toggleableState = ToggleableState(sort.reverse) },
            )
        }
    }
}

private val SortMethod.labelRes: Int
    get() = when (this) {
        SortMethod.BY_LABEL -> R.string.list_sort_by_label
        SortMethod.BY_PACKAGE_NAME -> R.string.list_sort_by_package_name
        SortMethod.BY_INSTALL_TIME -> R.string.list_sort_by_install_time
        SortMethod.BY_UPDATE_TIME -> R.string.list_sort_by_update_time
    }

@Composable
private fun AppsSearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(stringResource(R.string.apps_search_label)) },
        placeholder = { Text(stringResource(R.string.apps_search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.apps_clear_search))
                }
            }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    )
}

@Composable
private fun AppsChips(
    query: AppsQuery,
    restrictedCount: Int,
    onFilterChange: (AppsFilter) -> Unit,
    onTypesChange: (AppTypes) -> Unit,
) {
    AppFilterChips(
        statusLabel = stringResource(R.string.apps_filter_status),
        statusOptions = listOf(
            FilterOption(AppsFilter.ALL, stringResource(R.string.apps_filter_all)),
            FilterOption(AppsFilter.RESTRICTED, stringResource(R.string.apps_filter_restricted, restrictedCount)),
            FilterOption(AppsFilter.NOT_RESTRICTED, stringResource(R.string.apps_filter_not_restricted)),
        ),
        status = query.filter,
        onStatusChange = onFilterChange,
        types = query.types,
        onTypesChange = onTypesChange,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}

/**
 * The app list with its loading and empty states; independent of the screen chrome so a
 * list-detail layout can reuse it.
 */
@Composable
fun AppsList(
    state: AppsUiState,
    icon: @Composable (String) -> Any?,
    onOpen: (String) -> Unit,
    onToggleSelection: (String) -> Unit,
    onRefresh: () -> Unit,
    onClearFilters: () -> Unit,
    onShowAll: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    highlightedPackage: String? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    if (state.loading) {
        val loadingDescription = stringResource(R.string.apps_loading)
        Column(modifier.fillMaxSize()) {
            repeat(8) { index -> SkeletonRow(loadingDescription = if (index == 0) loadingDescription else null) }
        }
        return
    }

    // Back to the top when the query changes; not on first composition, so the position survives
    // switching between one and two panes.
    val queryKey = state.query
    var shownQuery by remember { mutableStateOf<AppsQuery?>(null) }
    LaunchedEffect(queryKey) {
        if (shownQuery != null && shownQuery != queryKey) listState.scrollToItem(0)
        shownQuery = queryKey
    }

    val resources = LocalResources.current
    val summaryText = remember(resources) { ResourceRowSummaryText(resources) }
    val selectionMode = state.inSelectionMode
    val selectedText = stringResource(R.string.apps_state_selected)
    val notSelectedText = stringResource(R.string.apps_state_not_selected)
    val openLabel = stringResource(R.string.apps_action_open)
    val openSettingsLabel = stringResource(R.string.apps_action_open_settings)
    val selectLabel = stringResource(R.string.apps_action_select)
    val deselectLabel = stringResource(R.string.apps_action_deselect)

    LazyColumn(
        state = listState,
        contentPadding = contentPadding,
        modifier = modifier.fillMaxSize(),
    ) {
        when (state.empty) {
            AppsEmpty.NO_PACKAGES -> item(key = "empty_no_packages") {
                EmptyState(
                    icon = painterResource(R.drawable.outline_android_24),
                    title = stringResource(R.string.apps_empty_no_packages_title),
                    body = stringResource(R.string.apps_empty_no_packages_body),
                    actionLabel = stringResource(R.string.refresh),
                    onAction = onRefresh,
                )
            }
            AppsEmpty.NO_RESTRICTED -> item(key = "empty_no_restricted") {
                EmptyState(
                    icon = painterResource(HmaIcons.Restricted),
                    title = stringResource(R.string.apps_empty_no_restricted_title),
                    body = stringResource(R.string.apps_empty_no_restricted_body),
                    actionLabel = stringResource(R.string.apps_empty_show_all),
                    onAction = onShowAll,
                )
            }
            AppsEmpty.NO_MATCH -> item(key = "empty_no_match") {
                EmptyState(
                    icon = painterResource(R.drawable.ic_picker_search_24),
                    title = stringResource(R.string.apps_empty_no_match_title),
                    body = stringResource(
                        when {
                            !state.query.types.system -> R.string.apps_empty_no_match_system_body
                            !state.query.types.user -> R.string.apps_empty_no_match_user_body
                            else -> R.string.apps_empty_no_match_body
                        },
                    ),
                    actionLabel = if (state.query.hasActiveFilters) stringResource(R.string.apps_clear_filters) else null,
                    onAction = onClearFilters,
                )
            }
            null -> items(state.visible, key = { it.packageName }) { row ->
                val pkg = row.packageName
                val selected = pkg in state.selection
                val summary = remember(row, summaryText) { buildRowSummary(row, summaryText) }
                val neededHidden = if (row.restricted) state.dependencyWarnings[pkg] ?: 0 else 0
                AppRow(
                    label = row.label,
                    packageName = pkg,
                    icon = icon(pkg),
                    summary = summary,
                    warning = if (neededHidden > 0) {
                        pluralStringResource(R.plurals.apps_summary_needs_hidden, neededHidden, neededHidden)
                    } else {
                        null
                    },
                    trailing = if (selectionMode) AppRowTrailing.Checkbox(selected) else AppRowTrailing.Chevron,
                    onClick = { if (selectionMode) onToggleSelection(pkg) else onOpen(pkg) },
                    onClickLabel = when {
                        !selectionMode -> openSettingsLabel
                        selected -> deselectLabel
                        else -> selectLabel
                    },
                    selected = !selectionMode && pkg == highlightedPackage,
                    onLongClick = { onToggleSelection(pkg) },
                    onLongClickLabel = if (selected) deselectLabel else selectLabel,
                    stateDescription = when {
                        !selectionMode -> null
                        selected -> selectedText
                        else -> notSelectedText
                    },
                    modifier = Modifier.semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(if (selected) deselectLabel else selectLabel) {
                                onToggleSelection(pkg)
                                true
                            },
                            CustomAccessibilityAction(openLabel) {
                                onOpen(pkg)
                                true
                            },
                        )
                    },
                )
            }
        }
    }
}

private fun previewRow(
    pkg: String,
    label: String,
    restricted: Boolean = false,
    profile: String? = null,
    smartLists: List<String> = emptyList(),
    lists: List<String> = emptyList(),
    useWhitelist: Boolean = false,
    alwaysShow: Int = 0,
) = AppRowUi(
    packageName = pkg, label = label, isSystem = false, restricted = restricted, useWhitelist = useWhitelist,
    profileName = profile, profileOutOfSync = false, listNames = lists, smartListNames = smartLists,
    settingTemplateNames = emptyList(), settingsPresetNames = emptyList(), alsoHideCount = 0,
    alwaysShowCount = alwaysShow, extraSettingCount = 0,
)

private val previewRows = listOf(
    previewRow("com.example.bank", "Example Bank", restricted = true, profile = "Banking"),
    previewRow("com.example.game", "Example Game", restricted = true, useWhitelist = true, alwaysShow = 12),
    previewRow("com.example.wallet", "Example Wallet", restricted = true, smartLists = listOf("root_apps"), lists = listOf("Games", "Banks")),
    previewRow("com.example.notes", "Example Notes"),
)

@Composable
private fun AppsPreviewContent(state: AppsUiState) {
    HmaTheme {
        Surface {
            AppsScreenContent(
                state = state,
                openedPackage = null,
                listState = rememberLazyListState(),
                snackbarHostState = remember { SnackbarHostState() },
                icon = { painterResource(R.drawable.outline_android_24) },
                onQueryChange = {},
                onFilterChange = {},
                onTypesChange = {},
                onClearFilters = {},
                onSortChange = { _, _ -> },
                onRefresh = {},
                onOpenDefaults = {},
                onOpenBulkHelp = {},
                onSetUpTogether = {},
                onOpen = {},
                onToggleSelection = {},
                onClearSelection = {},
                onSelectAll = {},
                onDismissTip = {},
                onSheet = {},
            )
        }
    }
}

@HmaPreviews
@Composable
private fun AppsScreenPreview() {
    AppsPreviewContent(AppsUiState(rows = previewRows, visible = previewRows, restrictedCount = 3))
}

@HmaPreviews
@Composable
private fun AppsSelectionPreview() {
    val selection = setOf("com.example.bank", "com.example.notes")
    AppsPreviewContent(
        AppsUiState(
            rows = previewRows,
            visible = previewRows,
            restrictedCount = 3,
            selection = selection,
            selectionInfo = SelectionInfo(2, setOf("com.example.bank"), setOf("com.example.notes")),
        ),
    )
}

@HmaPreviews
@Composable
private fun AppsEmptyRestrictedPreview() {
    AppsPreviewContent(
        AppsUiState(
            rows = previewRows.map { it.copy(restricted = false) },
            query = AppsQuery(filter = AppsFilter.RESTRICTED),
            empty = AppsEmpty.NO_RESTRICTED,
        ),
    )
}

@HmaPreviews
@Composable
private fun AppsNoMatchSystemOnlyPreview() {
    AppsPreviewContent(
        AppsUiState(
            rows = previewRows,
            query = AppsQuery(filter = AppsFilter.RESTRICTED, types = AppTypes(user = false, system = true)),
            empty = AppsEmpty.NO_MATCH,
        ),
    )
}

@HmaPreviews
@Composable
private fun AppsLoadingPreview() {
    AppsPreviewContent(AppsUiState())
}
