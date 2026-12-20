package org.frknkrc44.hma_oss.ui.redesign.library

import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.ListRow
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.util.smartListDisplayName
import org.frknkrc44.hma_oss.ui.redesign.picker.AppPickerDialog
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.shell.AdaptiveLayout
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPane
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPaneHost
import org.frknkrc44.hma_oss.ui.redesign.shell.DetailPanePlaceholder
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaNavigator
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.ListDetailLayout
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.PaneMode
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.currentWindowWidthDp
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator

/**
 * Library tab: Profiles · Your lists · Smart lists · Setting overrides.
 *
 * On wide windows ([PaneMode.ListDetail]) the opened item ([LibraryDetail]) is shown next to the
 * list: navigations to its destination are intercepted, inside the pane too (opening a list from
 * a profile replaces the pane). When the window becomes narrow the item opens full screen.
 */
@Composable
fun LibraryScreen(viewModel: LibraryViewModel) {
    val windowWidthDp = currentWindowWidthDp()
    val paneMode = AdaptiveLayout.paneMode(windowWidthDp)
    val twoPane = paneMode == PaneMode.ListDetail
    var paneDetail by rememberSaveable(stateSaver = LibraryDetail.Saver) { mutableStateOf<LibraryDetail?>(null) }
    val routeToPane: (Int, Bundle?) -> Boolean = { id, args ->
        val detail = if (twoPane) LibraryDetail.fromNavigation(id, args) else null
        if (detail != null) paneDetail = detail
        detail != null
    }
    val baseNavigator = rememberHmaNavigator()
    LaunchedEffect(windowWidthDp > 0, paneMode, baseNavigator) {
        val pending = AdaptiveLayout.pendingFullScreen(windowWidthDp, paneDetail)
        if (pending != null && baseNavigator != null) {
            paneDetail = null
            val (id, args) = pending.destination()
            baseNavigator.navigate(id, args)
        }
    }
    BackHandler(enabled = twoPane && paneDetail != null) { paneDetail = null }

    val navigator = if (twoPane) {
        remember(baseNavigator) { baseNavigator?.intercepting { id, args -> routeToPane(id, args) } }
    } else {
        baseNavigator
    }
    // Hoisted so the scroll position survives switching between one and two panes
    val listState = rememberLazyListState()
    val list: @Composable () -> Unit = { LibraryListPane(viewModel, navigator, if (twoPane) paneDetail else null, listState) }
    if (!twoPane) {
        list()
        return
    }
    ListDetailLayout(
        list = list,
        detail = {
            val detail = paneDetail
            if (detail == null) {
                DetailPanePlaceholder(
                    icon = painterResource(HmaIcons.Profile),
                    title = stringResource(R.string.library_pane_empty_title),
                    body = stringResource(R.string.library_pane_empty_body),
                )
            } else {
                val host = remember {
                    DetailPaneHost(onClose = { paneDetail = null }, intercept = { id, args -> routeToPane(id, args) })
                }
                DetailPane(key = detail, host = host) { LibraryDetailContent(detail) }
            }
        },
    )
}

@Composable
private fun LibraryListPane(
    viewModel: LibraryViewModel,
    navigator: HmaNavigator?,
    selected: LibraryDetail?,
    listState: LazyListState,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val refreshingDetection by viewModel.refreshingDetection.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val serviceStatus = collectServiceStatus()
    val detectionAvailable = serviceStatus != ServiceStatus.Loading && serviceStatus != ServiceStatus.NotRunning

    var showNewList by rememberSaveable { mutableStateOf(false) }
    var showNeverInclude by rememberSaveable { mutableStateOf(false) }

    LibraryEventsEffect(viewModel.events, feedback, navigator)

    HmaScreen(
        title = stringResource(R.string.shell_nav_library),
        snackbarHostState = snackbarHostState,
        serviceStatus = serviceStatus,
        actions = {
            val readOnly = serviceStatus.isReadOnly
            LibraryHelpAction()
            LibraryOverflowMenu { close ->
                LibraryMenuItem(
                    label = stringResource(R.string.library_refresh_detection),
                    icon = R.drawable.baseline_refresh_24,
                    enabled = detectionAvailable && !refreshingDetection,
                    onClick = viewModel::refreshDetection,
                    close = close,
                )
                LibraryMenuItem(
                    label = stringResource(R.string.library_never_include),
                    icon = R.drawable.outline_android_24,
                    enabled = !readOnly,
                    onClick = { showNeverInclude = true },
                    close = close,
                )
            }
        },
        floatingActionButton = {
            if (!serviceStatus.isReadOnly) {
                LibraryFab(
                    onNewList = { showNewList = true },
                    onNewProfile = {
                        navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = null).toBundle())
                    },
                )
            }
        },
    ) { padding ->
        LibraryContent(
            state = state,
            padding = padding,
            navigator = navigator,
            selected = selected,
            listState = listState,
            context = remember(state.config, navigator, feedback, selected) {
                LibrarySectionContext(state.config, navigator, feedback, selected)
            },
            onNewList = { showNewList = true },
        )
    }

    if (showNewList) {
        NewListSheet(
            validate = viewModel::validateListName,
            onCreate = viewModel::createList,
            onDismiss = { showNewList = false },
        )
    }
    if (showNeverInclude) {
        AppPickerDialog(
            title = stringResource(R.string.library_never_include_title),
            initialSelection = state.neverInclude,
            onDismiss = { showNeverInclude = false },
            onConfirm = {
                showNeverInclude = false
                viewModel.setNeverInclude(it)
            },
        )
    }
    if (refreshingDetection) LibraryProgressDialog(stringResource(R.string.library_refresh_detection_running))
}

@Composable
private fun LibraryContent(
    state: LibraryUiState,
    padding: PaddingValues,
    navigator: HmaNavigator?,
    selected: LibraryDetail?,
    listState: LazyListState,
    context: LibrarySectionContext,
    onNewList: () -> Unit,
) {
    val resources = LocalResources.current
    val readOnly = LocalReadOnly.current
    val smartLists = remember(state.smartLists, resources) {
        state.smartLists.sortedBy { smartListDisplayName(it.name, resources).lowercase() }
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
        libraryProfilesSection(context)

        item(key = "lists:header", contentType = "header") {
            SectionHeader(title = stringResource(R.string.library_section_lists))
        }
        if (state.lists.isEmpty()) {
            item(key = "lists:empty", contentType = "empty") {
                EmptyState(
                    icon = listTypeIcon(isWhitelist = false),
                    title = stringResource(R.string.library_lists_empty_title),
                    body = stringResource(R.string.library_lists_empty_body),
                    actionLabel = if (readOnly) null else stringResource(R.string.library_new_list),
                    onAction = if (readOnly) null else onNewList,
                )
            }
        } else {
            items(state.lists, key = { "lists:${it.name}" }, contentType = { "list" }) { list ->
                ListRow(
                    title = list.name,
                    subtitle = LibraryLogic.listSubtitle(list).joinedText(),
                    icon = listTypeIcon(list.isWhitelist),
                    selected = (selected as? LibraryDetail.List)?.name == list.name,
                    onClickLabel = stringResource(R.string.library_open, list.name),
                    onClick = {
                        navigator?.navigate(
                            R.id.nav_list_detail,
                            ListDetailFragmentArgs(name = list.name, isWhitelist = list.isWhitelist).toBundle(),
                        )
                    },
                )
            }
        }

        item(key = "smart:header", contentType = "header") {
            SectionHeader(title = stringResource(R.string.library_section_smart_lists))
        }
        items(smartLists, key = { "smart:${it.name}" }, contentType = { "list" }) { smart ->
            val displayName = smartListDisplayName(smart.name)
            val subtitle = when {
                smart.detected != null -> resources.getQuantityString(
                    R.plurals.library_smart_detected,
                    smart.detected,
                    smart.detected,
                )
                state.smartListsLoaded -> stringResource(R.string.library_smart_unavailable_short)
                else -> stringResource(R.string.library_smart_auto)
            }
            ListRow(
                title = displayName,
                subtitle = subtitle,
                icon = smartListIcon(),
                smart = true,
                selected = (selected as? LibraryDetail.SmartList)?.name == smart.name,
                onClickLabel = stringResource(R.string.library_open, displayName),
                onClick = {
                    navigator?.navigate(R.id.nav_smart_list_detail, SmartListDetailFragmentArgs(smart.name).toBundle())
                },
            )
        }

        libraryOverridesSection(context)

        // Keeps the last rows reachable above the FAB
        item(key = "fab-spacer", contentType = "spacer") { Spacer(Modifier.height(88.dp)) }
    }
}

@Composable
private fun LibraryFab(onNewList: () -> Unit, onNewProfile: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.library_new_description)
    Box {
        ExtendedFloatingActionButton(
            onClick = { open = true },
            icon = { Icon(painterResource(R.drawable.baseline_add_24), contentDescription = null) },
            text = { Text(stringResource(R.string.library_new)) },
            modifier = Modifier.semantics { contentDescription = description },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.library_new_list)) },
                leadingIcon = { Icon(listTypeIcon(isWhitelist = false), contentDescription = null) },
                onClick = {
                    open = false
                    onNewList()
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.library_new_profile)) },
                leadingIcon = { Icon(painterResource(HmaIcons.Profile), contentDescription = null) },
                onClick = {
                    open = false
                    onNewProfile()
                },
            )
        }
    }
}
