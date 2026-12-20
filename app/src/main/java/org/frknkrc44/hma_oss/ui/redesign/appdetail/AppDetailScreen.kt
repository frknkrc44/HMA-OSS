package org.frknkrc44.hma_oss.ui.redesign.appdetail

import android.content.ClipData
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.ui.util.enabledString
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.CopyChange
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ModeChange
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ExpandableSection
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.StatusBanner
import org.frknkrc44.hma_oss.ui.compose.components.StatusBannerVariant
import org.frknkrc44.hma_oss.ui.compose.components.SummaryChip
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.builtInOverridesDisplayName
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.compose.util.smartListDisplayName
import org.frknkrc44.hma_oss.ui.redesign.apps.CopyReviewSheet
import org.frknkrc44.hma_oss.ui.redesign.library.ListDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.library.SmartListDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.overrides.OverrideSetDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerOptions
import org.frknkrc44.hma_oss.ui.redesign.picker.withRiskyHint
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmSheet
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberRiskyConfirmState
import org.frknkrc44.hma_oss.ui.redesign.shell.undoLastEdit

private val ContentMaxWidth = 840.dp

/** Dialogs and sheets of the screen (one at a time). */
private enum class DetailSheetKind {
    LISTS, PROFILE_CHOOSER, SAVE_PROFILE, SHARED_OVERRIDES, BUILTIN_OVERRIDES, ZYGOTE, PREVIEW,
    ALSO_HIDE, ALWAYS_SHOW, COPY_TO, USED_BY,
}

/**
 * @param onBulkApplied bulk target: called once the draft was applied; the caller reports it
 * (Undo snackbar) and leaves the screen
 */
@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    onBack: () -> Unit,
    onBulkApplied: (EditResult.Success<CopyChange>) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val navigator = rememberHmaNavigator()
    val clipboard = LocalClipboard.current

    var sheet by rememberSaveable { mutableStateOf<DetailSheetKind?>(null) }
    var quickSetup by remember { mutableStateOf<List<String>?>(null) }
    var userChooser by remember { mutableStateOf<DetailEvent.ChooseUser?>(null) }
    var copyTargets by remember { mutableStateOf<Set<String>?>(null) }
    val riskyConfirm = rememberRiskyConfirmState()
    var bulkReview by rememberSaveable { mutableStateOf<List<String>?>(null) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val currentOnBulkApplied by rememberUpdatedState(onBulkApplied)

    LaunchedEffect(viewModel, feedback) {
        viewModel.events.collect { event ->
            when (event) {
                is DetailEvent.Edit -> scope.launch { feedback.report(event, resources) }
                is DetailEvent.QuickSetup -> quickSetup = event.prechecked
                is DetailEvent.ChooseUser -> userChooser = event
                DetailEvent.LaunchFailed -> scope.launch {
                    snackbarHostState.showSnackbar(resources.getString(R.string.app_launch_failed), duration = SnackbarDuration.Long)
                }
                is DetailEvent.BulkApplied -> when (val result = event.result) {
                    is EditResult.Success -> currentOnBulkApplied(result)
                    is EditResult.Failure -> scope.launch { feedback.showError(result.error) }
                }
            }
        }
    }

    val target = state.target
    val title = when (target) {
        is DetailTarget.App -> state.title ?: target.packageName
        DetailTarget.Defaults -> stringResource(R.string.shell_title_defaults)
        is DetailTarget.Profile -> stringResource(R.string.app_detail_title_profile, target.name)
        is DetailTarget.Bulk -> pluralStringResource(R.plurals.app_detail_bulk_title, target.packageNames.size, target.packageNames.size)
    }
    val subtitle = if (target is DetailTarget.Bulk) {
        state.bulkLabels.takeIf { it.isNotEmpty() }?.reduce { a, b -> resources.getString(R.string.app_detail_name_join, a, b) }
    } else {
        null
    }
    val readOnly = LocalReadOnly.current
    val leave: () -> Unit = { if (state.bulkDirty) confirmDiscard = true else onBack() }
    BackHandler(enabled = state.bulkDirty) { confirmDiscard = true }

    val actions = DetailActions(
        viewModel = viewModel,
        openSheet = { sheet = it },
        openList = { option ->
            navigator?.navigate(R.id.nav_list_detail, ListDetailFragmentArgs(option.name, option.isWhitelist).toBundle())
        },
        openSmartList = { name -> navigator?.navigate(R.id.nav_smart_list_detail, SmartListDetailFragmentArgs(name).toBundle()) },
        openProfile = { name -> navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(profileName = name).toBundle()) },
        openApp = { pkg ->
            if (pkg != state.packageName) {
                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
            }
        },
        openOverrides = { overridesTarget ->
            val args = when (overridesTarget) {
                is DetailTarget.App -> OverrideSetDetailFragmentArgs(packageName = overridesTarget.packageName)
                DetailTarget.Defaults -> OverrideSetDetailFragmentArgs(editDefaults = true)
                is DetailTarget.Profile -> OverrideSetDetailFragmentArgs(profileName = overridesTarget.name)
                is DetailTarget.Bulk -> null
            }
            if (args != null) navigator?.navigate(R.id.nav_override_set_detail, args.toBundle())
        },
        copyPackage = { text ->
            scope.launch {
                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(text, text)))
                snackbarHostState.showSnackbar(resources.getString(R.string.app_detail_package_copied))
            }
        },
    )

    val startBulkApply: () -> Unit = {
        val preview = viewModel.previewBulk()
        if (preview != null) {
            riskyConfirm.guard(preview.newApps, hasOtherChanges = preview.alreadyRestricted.isNotEmpty()) { excluded ->
                bulkReview = excluded.toList()
            }
        }
    }

    HmaScreen(
        title = title,
        subtitle = subtitle,
        onBack = leave,
        snackbarHostState = snackbarHostState,
        actions = {
            if (target is DetailTarget.App) {
                AppOverflowMenu(state, onLaunch = viewModel::launch, onCopyTo = { sheet = DetailSheetKind.COPY_TO })
            }
        },
        floatingActionButton = {
            if (target is DetailTarget.Bulk && !readOnly && state.loaded) {
                val count = target.packageNames.size
                ExtendedFloatingActionButton(
                    text = { Text(pluralStringResource(R.plurals.app_detail_bulk_apply, count, count)) },
                    icon = { Icon(painterResource(R.drawable.check_24px), contentDescription = null) },
                    onClick = startBulkApply,
                )
            }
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
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = padding.calculateBottomPadding() + if (target is DetailTarget.Bulk) 96.dp else 16.dp),
            ) {
                DetailContent(state, actions)
            }
        }
    }

    // Sheets and dialogs
    val body = state.body
    val dismiss = { sheet = null }
    when (sheet) {
        DetailSheetKind.LISTS -> if (body != null) {
            ListsSheet(
                useWhitelist = body.useWhitelist,
                items = remember(state.lists, body) { viewModel.listSheetItems() },
                smartLists = state.smartLists,
                appliedSmartLists = body.applyPresets,
                onConfirm = { lists, smart ->
                    dismiss()
                    viewModel.setLists(lists, smart)
                },
                onOpenLibrary = {
                    dismiss()
                    navigator?.navigateToTopLevel(R.id.nav_library)
                },
                onDismiss = dismiss,
            )
        } else {
            LaunchedEffect(Unit) { dismiss() }
        }
        DetailSheetKind.PROFILE_CHOOSER -> ProfileChooserSheet(
            profiles = state.profileNames,
            current = state.profileName,
            showNone = state.profileName != null,
            onPick = { name ->
                dismiss()
                if (name == null) viewModel.detach() else viewModel.linkProfile(name)
            },
            onSaveNew = if (state.enabled) {
                { sheet = DetailSheetKind.SAVE_PROFILE }
            } else {
                null
            },
            onDismiss = dismiss,
        )
        DetailSheetKind.SAVE_PROFILE -> SaveProfileDialog(
            validate = viewModel::validateProfileName,
            onConfirm = { name ->
                dismiss()
                viewModel.saveAsProfile(name)
            },
            onDismiss = dismiss,
        )
        DetailSheetKind.SHARED_OVERRIDES -> MultiSelectSheet(
            title = stringResource(R.string.app_detail_shared_overrides),
            items = state.settingTemplates.map { it to it },
            initial = body?.applySettingTemplates.orEmpty(),
            emptyText = stringResource(R.string.app_detail_no_shared_overrides),
            iconRes = HmaIcons.SharedSettingOverrides,
            onConfirm = { names ->
                dismiss()
                if (names != body?.applySettingTemplates) viewModel.setSettingTemplates(names)
            },
            onDismiss = dismiss,
        )
        DetailSheetKind.BUILTIN_OVERRIDES -> MultiSelectSheet(
            title = stringResource(R.string.app_detail_builtin_overrides),
            items = state.settingsPresets.map { it to builtInOverridesDisplayName(it, resources) }.sortedBy { it.second },
            initial = body?.applySettingsPresets.orEmpty(),
            iconRes = R.drawable.outline_settings_24,
            onConfirm = { names ->
                dismiss()
                if (names != body?.applySettingsPresets) viewModel.setSettingsPresets(names)
            },
            onDismiss = dismiss,
        )
        DetailSheetKind.ZYGOTE -> {
            val gids = state.environment.zygotePermissions
            val initial = remember(body) { DetailLogic.zygoteChecked(gids, body?.restrictedZygotePermissions.orEmpty()) }
            MultiSelectSheet(
                title = stringResource(R.string.app_restrict_zygote_permissions),
                subtitle = stringResource(R.string.app_restrict_zygote_permissions_desc),
                items = gids.keys.map { it to it },
                initial = initial,
                onConfirm = { names ->
                    dismiss()
                    if (names != initial) viewModel.setZygotePermissions(names)
                },
                onDismiss = dismiss,
            )
        }
        DetailSheetKind.PREVIEW -> {
            val preview = state.preview
            if (preview is PreviewState.Ready) {
                PreviewDialog(
                    title = title,
                    preview = preview.result,
                    onDismiss = dismiss,
                    hiddenNeeds = state.dependencies.hiddenNeeds.size,
                )
            } else {
                LaunchedEffect(Unit) { dismiss() }
            }
        }
        DetailSheetKind.ALSO_HIDE, DetailSheetKind.ALWAYS_SHOW -> if (body != null) {
            val alsoHide = sheet == DetailSheetKind.ALSO_HIDE
            ExtraListPicker(state, alsoHide, body.alsoHide, body.alwaysShow, onDismiss = dismiss) { selection ->
                dismiss()
                if (alsoHide) viewModel.setAlsoHide(selection) else viewModel.setAlwaysShow(selection)
            }
        } else {
            LaunchedEffect(Unit) { dismiss() }
        }
        DetailSheetKind.COPY_TO -> AppPickerDialog(
            title = stringResource(R.string.app_detail_copy_to_title, title),
            initialSelection = emptySet(),
            onDismiss = dismiss,
            onConfirm = { selection ->
                dismiss()
                riskyConfirm.guard(selection) { excluded ->
                    val targets = selection - excluded
                    if (targets.isNotEmpty()) copyTargets = targets
                }
            },
            options = AppPickerOptions(
                excludePackages = setOfNotNull(state.packageName),
                confirmLabel = stringResource(R.string.app_detail_next),
            ).withRiskyHint(),
        )
        DetailSheetKind.USED_BY -> {
            val rows = state.dependencies.usedBy.orEmpty()
            if (rows.isNotEmpty()) {
                UsedByDialog(
                    appLabel = title,
                    rows = rows,
                    onOpen = { pkg ->
                        dismiss()
                        actions.openApp(pkg)
                    },
                    onDismiss = dismiss,
                )
            } else {
                LaunchedEffect(Unit) { dismiss() }
            }
        }
        null -> Unit
    }

    copyTargets?.let { targets ->
        when (val preview = remember(targets, state.body) { viewModel.previewCopy(targets) }) {
            is EditResult.Success -> CopyReviewSheet(
                sourceLabel = title,
                preview = preview.value,
                onConfirm = { mode ->
                    copyTargets = null
                    viewModel.copySetup(targets, mode)
                },
                onDismiss = { copyTargets = null },
            )
            is EditResult.Failure -> LaunchedEffect(preview) {
                copyTargets = null
                feedback.showError(preview.error)
            }
        }
    }

    quickSetup?.let { prechecked ->
        MultiSelectSheet(
            title = stringResource(R.string.app_detail_quick_setup_title),
            subtitle = stringResource(R.string.app_detail_quick_setup_body),
            items = state.smartLists.map { it to smartListDisplayName(it, resources) },
            initial = prechecked.toSet(),
            iconRes = HmaIcons.SmartList,
            dismissLabel = stringResource(R.string.app_detail_skip),
            onConfirm = { names ->
                quickSetup = null
                viewModel.applyQuickSetup(names)
            },
            onDismiss = { quickSetup = null },
        )
    }

    userChooser?.let { request ->
        UserChooserDialog(
            userIds = request.userIds,
            onPick = { id ->
                userChooser = null
                viewModel.launchAs(id, request.forceStop)
            },
            onDismiss = { userChooser = null },
        )
    }

    bulkReview?.let { excludedList ->
        val excluded = excludedList.toSet()
        val preview = remember(excluded, state.body) { viewModel.previewBulk(excluded) }
        if (preview == null) {
            LaunchedEffect(Unit) { bulkReview = null }
        } else {
            BulkApplyReviewSheet(
                preview = preview,
                onConfirm = { mode ->
                    bulkReview = null
                    viewModel.applyBulk(mode, excluded)
                },
                onDismiss = { bulkReview = null },
            )
        }
    }

    if (confirmDiscard) {
        ConfirmSheet(
            title = stringResource(R.string.app_detail_bulk_discard_title),
            consequence = stringResource(R.string.app_detail_bulk_discard_body),
            confirmLabel = stringResource(R.string.app_detail_bulk_discard),
            dismissLabel = stringResource(R.string.app_detail_bulk_keep_editing),
            onConfirm = {
                confirmDiscard = false
                viewModel.discardBulkChanges()
                onBack()
            },
            onDismissRequest = { confirmDiscard = false },
        )
    }

    state.pendingMode?.let { change -> ModeConfirmSheet(change, viewModel::confirmMode, viewModel::dismissMode) }
    RiskyConfirmSheet(riskyConfirm)
}

private class DetailActions(
    val viewModel: AppDetailViewModel,
    val openSheet: (DetailSheetKind) -> Unit,
    val openList: (ListOption) -> Unit,
    val openSmartList: (String) -> Unit,
    val openProfile: (String) -> Unit,
    val openApp: (String) -> Unit,
    val openOverrides: (DetailTarget) -> Unit,
    val copyPackage: (String) -> Unit,
)

private suspend fun EditFeedback.report(event: DetailEvent.Edit, resources: Resources) {
    // Bulk draft edits aren't saved, so there is nothing to report or undo
    if (event.undoSteps == 0 && event.result is EditResult.Success) return
    val message = event.message
        .map { it.resolve(resources) }
        .reduceOrNull { a, b -> resources.getString(R.string.app_detail_msg_separator, a, b) }
        .orEmpty()
    if (event.undoSteps > 1) {
        val steps = event.undoSteps
        show(event.result, message) {
            var last: EditResult<Unit> = EditResult.Success(Unit)
            repeat(steps) {
                if (last is EditResult.Success) last = undoLastEdit()
            }
            last
        }
    } else {
        show(event.result, message)
    }
}

@Composable
private fun AppOverflowMenu(state: AppDetailUiState, onLaunch: (Boolean) -> Unit, onCopyTo: () -> Unit) {
    val readOnly = LocalReadOnly.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_24px), stringResource(R.string.app_detail_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val installed = state.installed != false
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_launch)) },
                leadingIcon = { Icon(painterResource(R.drawable.rocket_launch_24px), null) },
                enabled = installed,
                onClick = {
                    expanded = false
                    onLaunch(false)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_force_stop_launch)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_refresh_24), null) },
                enabled = installed,
                onClick = {
                    expanded = false
                    onLaunch(true)
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.app_detail_copy_setup_to)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_call_split_24), null) },
                enabled = state.enabled && !readOnly,
                onClick = {
                    expanded = false
                    onCopyTo()
                },
            )
        }
    }
}

@Composable
private fun DetailContent(state: AppDetailUiState, actions: DetailActions) {
    val target = state.target
    val readOnly = LocalReadOnly.current
    val vm = actions.viewModel

    if (target is DetailTarget.App) {
        AppHeader(state, actions.copyPackage)
        val env = state.environment
        if (DetailLogic.isRisky(target.packageName, env.bypassRiskyWarning, env.riskyPackages)) {
            Banner {
                StatusBanner(
                    title = stringResource(R.string.app_warning_risky_package_title),
                    body = stringResource(R.string.app_warning_risky_package_desc),
                    variant = StatusBannerVariant.Warning,
                )
            }
        }
        if (state.installed == false) {
            Banner {
                StatusBanner(
                    title = stringResource(R.string.app_detail_not_installed_title),
                    body = stringResource(R.string.app_detail_not_installed_body),
                    variant = StatusBannerVariant.Warning,
                    actionLabel = if (state.enabled && !readOnly) stringResource(R.string.app_detail_remove_restriction) else null,
                    onAction = { vm.setEnabled(false) },
                )
            }
        }
    }

    when (target) {
        is DetailTarget.App -> SettingRow(
            title = stringResource(R.string.app_detail_restrict),
            summary = stringResource(if (state.enabled) R.string.app_detail_restrict_on_summary else R.string.app_detail_restrict_off_summary),
            icon = painterResource(HmaIcons.Restricted),
            trailing = SettingRowTrailing.Switch(state.enabled) { vm.setEnabled(it) },
            enabled = !readOnly && state.loaded,
        )
        DetailTarget.Defaults -> SettingRow(
            title = stringResource(R.string.app_detail_defaults_switch),
            summary = if (state.enabled) stringResource(R.string.app_detail_defaults_on_summary) else null,
            icon = painterResource(HmaIcons.Restricted),
            trailing = SettingRowTrailing.Switch(state.enabled) { vm.setEnabled(it) },
            enabled = !readOnly && state.loaded,
        )
        is DetailTarget.Bulk -> {
            BodyText(pluralStringResource(R.plurals.app_detail_bulk_intro, target.packageNames.size, target.packageNames.size))
            if (state.bulkLabels.isNotEmpty()) BodyText(namesSummary(state.bulkLabels))
        }
        is DetailTarget.Profile -> if (state.loaded && !state.enabled) {
            EmptyState(
                icon = painterResource(HmaIcons.Profile),
                title = stringResource(R.string.app_detail_profile_missing_title),
                body = stringResource(R.string.app_detail_profile_missing_body, target.name),
            )
            return
        } else {
            BodyText(stringResource(R.string.app_detail_profile_body_note))
        }
    }

    val body = state.body
    if (body == null) {
        if (target is DetailTarget.App) {
            BodyText(stringResource(R.string.app_detail_unrestricted_body))
            if (state.profileNames.isNotEmpty()) {
                TextButton(
                    onClick = { actions.openSheet(DetailSheetKind.PROFILE_CHOOSER) },
                    enabled = !readOnly,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text(stringResource(R.string.app_detail_restrict_with_profile)) }
            }
            Dependencies(state, actions)
        } else if (target is DetailTarget.Defaults && state.loaded) {
            BodyText(stringResource(R.string.app_detail_defaults_off_body))
        }
        return
    }

    if (target.supportsProfileLink) ProfileSection(state, actions)
    ModeSection(state, vm)
    ListsSection(state, actions)
    ExtraListRows(state, actions)
    if (target is DetailTarget.App) PreviewRow(state) { actions.openSheet(DetailSheetKind.PREVIEW) }
    Dependencies(state, actions)
    AdvancedSection(state, actions)
}

@Composable
private fun Dependencies(state: AppDetailUiState, actions: DetailActions) {
    DependenciesSection(
        state = state,
        onOpenApp = actions.openApp,
        onAlwaysShow = actions.viewModel::alwaysShowHiddenDependencies,
        onOpenUsedBy = { actions.openSheet(DetailSheetKind.USED_BY) },
    )
}

@Composable
private fun Banner(content: @Composable () -> Unit) {
    Box(Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)) { content() }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
    )
}

@Composable
private fun AppHeader(state: AppDetailUiState, onCopyPackage: (String) -> Unit) {
    val pkg = state.packageName ?: return
    val copyLabel = stringResource(R.string.app_detail_copy_package)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = rememberAppIcon(pkg, HmaDimens.AppIconSizeLarge)
        if (icon != null) {
            Image(icon, contentDescription = null, modifier = Modifier.size(HmaDimens.AppIconSizeLarge))
        } else {
            Spacer(Modifier.size(HmaDimens.AppIconSizeLarge))
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = state.label ?: pkg,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = pkg,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier
                    .pointerInput(pkg) { detectTapGestures(onLongPress = { onCopyPackage(pkg) }) }
                    .semantics {
                        onLongClick(label = copyLabel) {
                            onCopyPackage(pkg)
                            true
                        }
                    },
            )
            state.filterCount?.let { count ->
                Text(
                    text = pluralStringResource(R.plurals.app_detail_filtered_count, count, count),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ProfileSection(state: AppDetailUiState, actions: DetailActions) {
    val readOnly = LocalReadOnly.current
    val vm = actions.viewModel
    val isApp = state.target is DetailTarget.App
    val name = state.profileName
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    if (name != null) {
        SettingRow(
            title = stringResource(R.string.app_detail_profile_title, name),
            summary = stringResource(R.string.app_detail_profile_linked_summary),
            icon = painterResource(HmaIcons.Profile),
            trailing = SettingRowTrailing.Chevron,
            onClickLabel = stringResource(R.string.app_detail_profile_edit),
            onClick = { actions.openProfile(name) },
        )
        Row(
            Modifier.padding(horizontal = HmaDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { actions.openProfile(name) }) { Text(stringResource(R.string.app_detail_profile_edit)) }
            TextButton(onClick = { vm.detach() }, enabled = !readOnly) {
                Text(stringResource(if (isApp) R.string.app_detail_profile_customize else R.string.app_detail_profile_unlink))
            }
            TextButton(onClick = { actions.openSheet(DetailSheetKind.PROFILE_CHOOSER) }, enabled = !readOnly) {
                Text(stringResource(R.string.app_detail_profile_change))
            }
        }
        if (state.outOfSync) {
            Banner {
                StatusBanner(
                    title = stringResource(R.string.app_detail_out_of_sync_title, name),
                    body = stringResource(R.string.app_detail_out_of_sync_body),
                    variant = StatusBannerVariant.Warning,
                    actionLabel = if (readOnly) null else stringResource(R.string.app_detail_reapply),
                    onAction = { vm.reapplyProfile() },
                    secondaryActionLabel = if (readOnly) null else stringResource(R.string.app_detail_unlink),
                    onSecondaryAction = { vm.detach() },
                )
            }
        } else {
            Text(
                text = stringResource(
                    if (isApp) R.string.app_detail_profile_linked_note else R.string.app_detail_profile_linked_note_defaults,
                    name,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
            )
        }
    } else {
        SettingRow(
            title = stringResource(R.string.app_detail_profile_none),
            summary = stringResource(R.string.app_detail_profile_none_summary),
            icon = painterResource(HmaIcons.Profile),
        )
        Row(
            Modifier.padding(horizontal = HmaDimens.ScreenPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { actions.openSheet(DetailSheetKind.PROFILE_CHOOSER) }, enabled = !readOnly) {
                Text(stringResource(R.string.app_detail_profile_use))
            }
            TextButton(onClick = { actions.openSheet(DetailSheetKind.SAVE_PROFILE) }, enabled = !readOnly) {
                Text(stringResource(R.string.app_detail_profile_save_new))
            }
        }
    }
}

@Composable
private fun ModeSection(state: AppDetailUiState, vm: AppDetailViewModel) {
    val body = state.body ?: return
    val readOnly = LocalReadOnly.current
    HorizontalDivider(Modifier.padding(top = 8.dp))
    SectionHeader(stringResource(R.string.app_detail_mode))
    SingleChoiceSegmentedButtonRow(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding),
    ) {
        listOf(false, true).forEachIndexed { index, whitelist ->
            SegmentedButton(
                selected = body.useWhitelist == whitelist,
                onClick = { vm.requestMode(whitelist) },
                enabled = !readOnly,
                shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
            ) {
                Text(
                    stringResource(if (whitelist) R.string.app_detail_mode_show_only else R.string.app_detail_mode_hide),
                    maxLines = 2,
                )
            }
        }
    }
    BodyText(
        stringResource(if (body.useWhitelist) R.string.app_detail_mode_show_only_summary else R.string.app_detail_mode_hide_summary),
    )
    if (body.useWhitelist) {
        SettingRow(
            title = stringResource(R.string.app_exclude_system_apps),
            summary = stringResource(R.string.app_exclude_system_apps_summary),
            icon = painterResource(R.drawable.baseline_call_split_24),
            trailing = SettingRowTrailing.Switch(body.excludeSystemApps) { vm.setOption(DetailOption.EXCLUDE_SYSTEM_APPS, it) },
            enabled = !readOnly,
        )
    }
}

@Composable
private fun ListsSection(state: AppDetailUiState, actions: DetailActions) {
    val body = state.body ?: return
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    val vm = actions.viewModel
    HorizontalDivider(Modifier.padding(top = 8.dp))
    SectionHeader(
        title = stringResource(if (body.useWhitelist) R.string.app_detail_visible_to else R.string.app_detail_hidden_from),
        actionLabel = if (readOnly) null else stringResource(R.string.app_detail_add),
        onAction = { actions.openSheet(DetailSheetKind.LISTS) },
    )
    val smartLists = body.applyPresets.toList()
    if (state.appliedLists.isEmpty() && smartLists.isEmpty()) {
        BodyText(stringResource(if (body.useWhitelist) R.string.app_detail_lists_empty_show else R.string.app_detail_lists_empty_hide))
        return
    }
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        state.appliedLists.forEach { list ->
            SummaryChip(
                label = list.name,
                count = list.memberCount.toString(),
                onClick = { actions.openList(list) },
                onRemove = if (readOnly) null else ({ vm.removeList(list.name) }),
                removeLabel = stringResource(R.string.app_detail_remove_item, list.name),
            )
        }
        smartLists.forEach { name ->
            val label = smartListDisplayName(name, resources)
            SummaryChip(
                label = label,
                smart = true,
                onClick = { actions.openSmartList(name) },
                onRemove = if (readOnly) null else ({ vm.removeSmartList(name, label) }),
                removeLabel = stringResource(R.string.app_detail_remove_item, label),
            )
        }
    }
    if (body.useWhitelist && smartLists.isNotEmpty()) {
        Text(
            stringResource(R.string.app_detail_smart_lists_hide_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
        )
    }
}

@Composable
private fun ExtraListRows(state: AppDetailUiState, actions: DetailActions) {
    val body = state.body ?: return
    val readOnly = LocalReadOnly.current
    Spacer(Modifier.height(8.dp))
    SettingRow(
        title = stringResource(R.string.app_detail_also_hide),
        summary = countSummary(body.alsoHide.size, R.string.app_detail_also_hide_summary),
        icon = painterResource(HmaIcons.AlsoHide),
        trailing = SettingRowTrailing.Chevron,
        enabled = !readOnly,
        onClick = { actions.openSheet(DetailSheetKind.ALSO_HIDE) },
    )
    SettingRow(
        title = stringResource(R.string.app_detail_always_show),
        summary = countSummary(body.alwaysShow.size, R.string.app_detail_always_show_summary),
        icon = painterResource(HmaIcons.AlwaysShow),
        trailing = SettingRowTrailing.Chevron,
        enabled = !readOnly,
        onClick = { actions.openSheet(DetailSheetKind.ALWAYS_SHOW) },
    )
}

@Composable
private fun countSummary(count: Int, explanation: Int): String = stringResource(
    R.string.app_detail_msg_separator,
    pluralStringResource(R.plurals.app_detail_app_count, count, count),
    stringResource(explanation),
)

@Composable
private fun ExtraListPicker(
    state: AppDetailUiState,
    alsoHide: Boolean,
    alsoHideSet: Set<String>,
    alwaysShowSet: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
) {
    val target = state.target
    val name = when (target) {
        is DetailTarget.App -> state.title.orEmpty()
        is DetailTarget.Bulk -> stringResource(R.string.app_detail_these_apps)
        else -> stringResource(R.string.app_detail_this_app)
    }
    val inOther = stringResource(if (alsoHide) R.string.app_detail_in_always_show else R.string.app_detail_in_also_hide)
    val initial = if (alsoHide) alsoHideSet else alwaysShowSet
    val other = if (alsoHide) alwaysShowSet else alsoHideSet
    AppPickerDialog(
        title = stringResource(
            if (alsoHide) R.string.app_detail_also_hide_picker_title else R.string.app_detail_always_show_picker_title,
            name,
        ),
        initialSelection = initial,
        onDismiss = onDismiss,
        onConfirm = { selection -> if (selection != initial) onConfirm(selection) else onDismiss() },
        options = remember(other, inOther, target) {
            AppPickerOptions(
                excludePackages = when (target) {
                    is DetailTarget.App -> setOf(target.packageName)
                    is DetailTarget.Bulk -> target.packageNames.toSet()
                    else -> emptySet()
                },
                disabledReason = { row -> if (row.packageName in other) inOther else null },
                // Like the legacy extra-list picker (hideMyself = false)
                includeManagerApp = true,
            )
        },
    )
}

@Composable
private fun PreviewRow(state: AppDetailUiState, onOpen: () -> Unit) {
    val preview = state.preview
    SettingRow(
        title = when (preview) {
            is PreviewState.Ready -> pluralStringResource(
                R.plurals.app_detail_preview_row,
                preview.result.hiddenCount,
                preview.result.hiddenCount,
            )
            else -> stringResource(R.string.app_detail_preview_row_loading)
        },
        summary = state.dependencies.hiddenNeeds.size.let { needed ->
            val base = stringResource(R.string.app_detail_preview_row_summary)
            if (state.enabled && needed > 0) {
                stringResource(
                    R.string.app_detail_msg_separator,
                    base,
                    pluralStringResource(R.plurals.app_detail_needs_preview_line, needed, needed),
                )
            } else {
                base
            }
        },
        icon = painterResource(R.drawable.outline_info_24),
        trailing = SettingRowTrailing.Chevron,
        enabled = preview is PreviewState.Ready,
        onClick = onOpen,
    )
}

@Composable
private fun AdvancedSection(state: AppDetailUiState, actions: DetailActions) {
    val body = state.body ?: return
    val readOnly = LocalReadOnly.current
    val resources = LocalResources.current
    val vm = actions.viewModel
    val env = state.environment
    val isApp = state.target is DetailTarget.App
    val isBulk = state.target is DetailTarget.Bulk
    var expanded by rememberSaveable { mutableStateOf(false) }

    HorizontalDivider(Modifier.padding(top = 8.dp))
    ExpandableSection(
        title = stringResource(R.string.app_detail_advanced),
        summary = stringResource(R.string.app_detail_advanced_summary),
        expanded = expanded,
        onExpandedChange = { expanded = it },
        expandedStateDescription = stringResource(R.string.app_detail_expanded),
        collapsedStateDescription = stringResource(R.string.app_detail_collapsed),
    ) {
        fun option(option: DetailOption): SettingRowTrailing.Switch =
            SettingRowTrailing.Switch(option.get(body)) { vm.setOption(option, it) }

        SubHeader(stringResource(R.string.app_detail_spoofing))
        SettingRow(
            title = stringResource(R.string.app_hide_installation_source),
            summary = stringResource(R.string.app_hide_installation_source_desc),
            icon = painterResource(R.drawable.outline_shop_24),
            trailing = option(DetailOption.HIDE_INSTALLATION_SOURCE),
            enabled = !readOnly,
        )
        SettingRow(
            title = stringResource(R.string.app_hide_installation_source_system),
            summary = stringResource(R.string.app_hide_installation_source_system_desc),
            icon = painterResource(R.drawable.outline_android_24),
            trailing = option(DetailOption.HIDE_SYSTEM_INSTALLATION_SOURCE),
            enabled = !readOnly && body.hideInstallationSource,
        )
        SettingRow(
            title = stringResource(R.string.app_exclude_target_installation_source),
            summary = stringResource(R.string.app_exclude_target_installation_source_desc),
            trailing = option(DetailOption.EXCLUDE_TARGET_INSTALLATION_SOURCE),
            enabled = !readOnly && body.hideInstallationSource,
        )
        if (isApp || isBulk) BodyText(stringResource(R.string.app_force_stop_warning))

        SubHeader(stringResource(R.string.app_detail_setting_overrides_summary))
        // Bulk drafts only carry the overrides they started from; they're edited per app after applying.
        val overrideCount = body.extraSettings.settingsList.size
        SettingRow(
            title = stringResource(R.string.app_detail_setting_overrides_count, overrideCount),
            summary = if (isBulk) stringResource(R.string.app_detail_bulk_overrides_note) else null,
            icon = painterResource(HmaIcons.SettingOverrides),
            trailing = if (isBulk) SettingRowTrailing.None else SettingRowTrailing.Chevron,
            enabled = !isBulk,
            onClick = if (isBulk) null else ({ actions.openOverrides(state.target) }),
        )
        SettingRow(
            title = stringResource(R.string.app_detail_shared_overrides),
            summary = namesSummary(body.applySettingTemplates.sorted()),
            icon = painterResource(HmaIcons.SharedSettingOverrides),
            trailing = SettingRowTrailing.Chevron,
            enabled = !readOnly,
            onClick = { actions.openSheet(DetailSheetKind.SHARED_OVERRIDES) },
        )
        SettingRow(
            title = stringResource(R.string.app_detail_builtin_overrides),
            summary = namesSummary(body.applySettingsPresets.map { builtInOverridesDisplayName(it, resources) }.sorted()),
            icon = painterResource(R.drawable.outline_settings_24),
            trailing = SettingRowTrailing.Chevron,
            enabled = !readOnly,
            onClick = { actions.openSheet(DetailSheetKind.BUILTIN_OVERRIDES) },
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SettingRow(
            title = stringResource(R.string.app_invert_activity_launch_protection),
            summary = stringResource(R.string.app_invert_activity_launch_protection_desc) + "\n\n" +
                stringResource(
                    R.string.app_global_activity_launch_protection_state,
                    env.activityLaunchProtectionGlobal.enabledString(resources),
                ),
            icon = painterResource(R.drawable.outline_android_24),
            trailing = option(DetailOption.INVERT_ACTIVITY_LAUNCH_PROTECTION),
            enabled = !readOnly,
        )
        val restricted = DetailLogic.zygoteChecked(env.zygotePermissions, body.restrictedZygotePermissions).size
        SettingRow(
            title = stringResource(R.string.app_restrict_zygote_permissions),
            summary = if (restricted > 0) {
                stringResource(
                    R.string.app_detail_zygote_summary,
                    stringResource(R.string.app_restrict_zygote_permissions_desc),
                    pluralStringResource(R.plurals.app_detail_zygote_count, restricted, restricted),
                )
            } else {
                stringResource(R.string.app_restrict_zygote_permissions_desc)
            },
            icon = painterResource(R.drawable.syringe_24px),
            trailing = SettingRowTrailing.Chevron,
            enabled = !readOnly,
            onClick = { actions.openSheet(DetailSheetKind.ZYGOTE) },
        )

        // Hidden on Samsung and only effective with the alternative vold isolation, like the legacy screen
        if (!env.samsung) {
            SubHeader(stringResource(R.string.settings_vold_app_data_isolation))
            SettingRow(
                title = stringResource(R.string.app_exclude_vold_isolation),
                summary = if (env.altVoldIsolation) null else stringResource(R.string.app_detail_vold_unavailable),
                icon = painterResource(R.drawable.baseline_call_split_24),
                trailing = option(DetailOption.EXCLUDE_VOLD_ISOLATION),
                enabled = !readOnly && env.altVoldIsolation,
            )
        }
    }
}

@Composable
private fun SubHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = HmaDimens.ScreenPadding, end = HmaDimens.ScreenPadding, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun namesSummary(names: List<String>): String {
    val resources = LocalResources.current
    return if (names.isEmpty()) {
        resources.getString(R.string.app_detail_none)
    } else {
        names.reduce { a, b -> resources.getString(R.string.app_detail_name_join, a, b) }
    }
}

@Composable
private fun ModeConfirmSheet(change: ModeChange, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val sentences = buildList {
        if (change.removedLists.isNotEmpty()) {
            add(
                pluralStringResource(
                    R.plurals.app_detail_mode_confirm_lists,
                    change.removedLists.size,
                    change.removedLists.size,
                    change.removedLists.joinToString(", "),
                ),
            )
        }
        if (change.alsoHideCount > 0 || change.alwaysShowCount > 0) {
            add(stringResource(R.string.app_detail_mode_confirm_extra, change.alsoHideCount, change.alwaysShowCount))
        }
        add(stringResource(R.string.app_detail_mode_confirm_undo))
    }
    ConfirmSheet(
        title = stringResource(
            if (change.useWhitelist) R.string.app_detail_mode_confirm_title_show_only else R.string.app_detail_mode_confirm_title_hide,
        ),
        consequence = sentences.joinToString("\n\n"),
        confirmLabel = stringResource(R.string.app_detail_mode_switch),
        dismissLabel = stringResource(R.string.app_detail_cancel),
        destructive = change.removedLists.isNotEmpty(),
        icon = painterResource(R.drawable.assignment_globe_24),
        onConfirm = onConfirm,
        onDismissRequest = onDismiss,
    )
}
