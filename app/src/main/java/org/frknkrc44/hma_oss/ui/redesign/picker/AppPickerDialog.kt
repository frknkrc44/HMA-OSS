package org.frknkrc44.hma_oss.ui.redesign.picker

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.service.PrefManager
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import icu.nullptr.hidemyapplist.util.ConfigUtils
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.FilterOption
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.util.AppIconCache
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import java.util.Locale

/**
 * Options of [AppPickerDialog].
 *
 * @param excludePackages packages never listed (e.g. the app being edited). If they are in the
 * initial selection they stay selected.
 * @param hint optional per-row hint, e.g. "Will be restricted"; receives the current checked state.
 * @param disabledReason non-null for rows that cannot be selected; the reason is shown on the row.
 * Such rows are never hidden, and can still be deselected if they are already selected.
 * @param confirmLabel label of the confirm button; defaults to "Done".
 * @param includeManagerApp list this manager app too.
 */
@Stable
class AppPickerOptions(
    val excludePackages: Set<String> = emptySet(),
    val hint: (row: AppRowUi, selected: Boolean) -> String? = { _, _ -> null },
    val disabledReason: (row: AppRowUi) -> String? = { null },
    val confirmLabel: String? = null,
    val includeManagerApp: Boolean = false,
)

/**
 * Full-screen picker for choosing a set of installed apps. Call it from any Compose screen while
 * the picker should be shown; it is not a navigation destination.
 *
 * The app type chips (user / system apps) and the sort order are shared with the Apps tab and the
 * legacy list preferences (`PrefManager.appFilter_*`). Closing with unsaved changes asks for
 * confirmation.
 *
 * @param title purpose of the selection, e.g. "Apps hidden by 'Banking blockers'".
 * @param onDismiss called when the picker closes without confirming.
 * @param onConfirm called with the full selection (may equal [initialSelection]); packages that
 * are not installed or are excluded but were in [initialSelection] are preserved.
 */
@Composable
fun AppPickerDialog(
    title: String,
    initialSelection: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
    options: AppPickerOptions = AppPickerOptions(),
) {
    val repository = AppsRepository.instance
    val rows by remember(repository) { repository.rows }
        .collectAsStateWithLifecycle<List<AppRowUi>?>(initialValue = null)
    val refreshing by remember(repository) { repository.isRefreshing }
        .collectAsStateWithLifecycle(initialValue = false)

    var state by rememberSaveable(stateSaver = AppPickerState.Saver) {
        mutableStateOf(AppPickerState(initialSelection, types = PrefManagerAppTypes.types))
    }
    var sortMethod by rememberSaveable { mutableStateOf(PrefManager.appFilter_sortMethod) }
    var reverseOrder by rememberSaveable { mutableStateOf(PrefManager.appFilter_reverseOrder) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    var ordered by remember { mutableStateOf<List<AppRowUi>?>(null) }
    LaunchedEffect(rows, sortMethod, reverseOrder) {
        val current = rows ?: return@LaunchedEffect
        // Selection is read once here: rows toggled later keep their position.
        val pinned = state.selection
        val comparator = sortComparator(sortMethod, reverseOrder)
        ordered = withContext(Dispatchers.Default) { AppPickerState.order(current, pinned, comparator) }
    }

    val excluded = remember(options.excludePackages, options.includeManagerApp) {
        if (options.includeManagerApp) options.excludePackages
        else options.excludePackages + BuildConfig.APPLICATION_ID
    }
    val locale = remember { ConfigUtils.getLocale() }
    val visible = remember(ordered, state, excluded, locale) {
        state.visibleRows(ordered.orEmpty(), locale, excluded)
    }

    val requestClose: () -> Unit = {
        if (state.isDirty) {
            confirmDiscard = true
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false,
        ),
    ) {
        DialogSystemBarsAppearance()
        AppPickerContent(
            title = title,
            confirmLabel = options.confirmLabel ?: stringResource(R.string.app_picker_done),
            state = state,
            rows = ordered,
            visible = visible,
            refreshing = refreshing,
            sortMethod = sortMethod,
            reverseOrder = reverseOrder,
            icon = { rememberAppIcon(it) },
            hint = options.hint,
            disabledReason = options.disabledReason,
            onUpdate = { update ->
                val next = state.update()
                if (next.types != state.types) PrefManagerAppTypes.types = next.types
                state = next
            },
            onSortChange = { method, reverse ->
                sortMethod = method
                reverseOrder = reverse
                PrefManager.appFilter_sortMethod = method
                PrefManager.appFilter_reverseOrder = reverse
            },
            onRefresh = {
                AppIconCache.clear()
                repository.refresh()
            },
            onClose = requestClose,
            onConfirm = { onConfirm(state.selection) },
            modifier = modifier,
        )
        if (confirmDiscard) {
            ConfirmSheet(
                title = stringResource(R.string.app_picker_discard_title),
                consequence = stringResource(R.string.app_picker_discard_body),
                confirmLabel = stringResource(R.string.app_picker_discard),
                dismissLabel = stringResource(R.string.app_picker_keep_editing),
                onConfirm = {
                    confirmDiscard = false
                    onDismiss()
                },
                onDismissRequest = { confirmDiscard = false },
            )
        }
    }
}

private fun sortComparator(method: SortMethod, reverse: Boolean): Comparator<String> {
    val base = when (method) {
        SortMethod.BY_LABEL -> PackageHelper.Comparators.byLabel
        SortMethod.BY_PACKAGE_NAME -> PackageHelper.Comparators.byPackageName
        SortMethod.BY_INSTALL_TIME -> PackageHelper.Comparators.byInstallTime
        SortMethod.BY_UPDATE_TIME -> PackageHelper.Comparators.byUpdateTime
    }
    return if (reverse) base.reversed() else base
}

/** Matches the dialog window's system bar icons to the picker surface (edge-to-edge). */
@Composable
private fun DialogSystemBarsAppearance() {
    val view = LocalView.current
    val lightBars = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.setDimAmount(0f)
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }
}

/**
 * Stateless picker screen.
 *
 * @param rows ordered rows, or null while loading.
 * @param visible rows after search and filters.
 * @param onUpdate applies a state transformation to the latest state.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppPickerContent(
    title: String,
    confirmLabel: String,
    state: AppPickerState,
    rows: List<AppRowUi>?,
    visible: List<AppRowUi>,
    refreshing: Boolean,
    sortMethod: SortMethod,
    reverseOrder: Boolean,
    icon: @Composable (packageName: String) -> Any?,
    hint: (AppRowUi, Boolean) -> String?,
    disabledReason: (AppRowUi) -> String?,
    onUpdate: (AppPickerState.() -> AppPickerState) -> Unit,
    onSortChange: (SortMethod, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.app_picker_close))
                    }
                },
                actions = {
                    PickerOverflowMenu(sortMethod, reverseOrder, onSortChange, onRefresh)
                    TextButton(onClick = onConfirm) {
                        Text(stringResource(R.string.app_picker_confirm_with_count, confirmLabel, state.selection.size))
                    }
                },
            )
        },
    ) { padding ->
        val layoutDirection = LocalLayoutDirection.current
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = padding.calculateTopPadding(),
                    start = padding.calculateStartPadding(layoutDirection),
                    end = padding.calculateEndPadding(layoutDirection),
                )
                .consumeWindowInsets(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            ) {
                PickerSearchField(state.query) { query -> onUpdate { withQuery(query) } }
                PickerChips(state, onUpdate)
                PickerSelectionActions(state, visible, disabledReason, onUpdate)
                HorizontalDivider()
                PickerList(
                    state = state,
                    rows = rows,
                    visible = visible,
                    refreshing = refreshing,
                    icon = icon,
                    hint = hint,
                    disabledReason = disabledReason,
                    onUpdate = onUpdate,
                    onRefresh = onRefresh,
                    bottomPadding = padding.calculateBottomPadding(),
                )
            }
        }
    }
}

@Composable
private fun PickerOverflowMenu(
    sortMethod: SortMethod,
    reverseOrder: Boolean,
    onSortChange: (SortMethod, Boolean) -> Unit,
    onRefresh: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.more_vert_24px), stringResource(R.string.app_picker_more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            Text(
                text = stringResource(R.string.list_sorting),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            SortMethod.entries.forEach { method ->
                val isSelected = method == sortMethod
                DropdownMenuItem(
                    text = { Text(stringResource(method.labelRes)) },
                    onClick = {
                        onSortChange(method, reverseOrder)
                        expanded = false
                    },
                    trailingIcon = { RadioButton(selected = isSelected, onClick = null) },
                    modifier = Modifier.semantics { selected = isSelected },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.list_reverse_order)) },
                onClick = { onSortChange(sortMethod, !reverseOrder) },
                trailingIcon = { Checkbox(checked = reverseOrder, onCheckedChange = null) },
                modifier = Modifier.semantics { toggleableState = ToggleableState(reverseOrder) },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.refresh)) },
                leadingIcon = { Icon(painterResource(R.drawable.baseline_refresh_24), null) },
                onClick = {
                    expanded = false
                    onRefresh()
                },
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
private fun PickerSearchField(query: String, onQueryChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        label = { Text(stringResource(R.string.app_picker_search_label)) },
        placeholder = { Text(stringResource(R.string.app_picker_search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.app_picker_clear_search))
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
private fun PickerChips(state: AppPickerState, onUpdate: (AppPickerState.() -> AppPickerState) -> Unit) {
    AppFilterChips(
        statusLabel = stringResource(R.string.app_picker_filter_status),
        statusOptions = listOf(
            FilterOption(AppPickerFilter.ALL, stringResource(R.string.app_picker_filter_all)),
            FilterOption(
                AppPickerFilter.SELECTED,
                stringResource(R.string.app_picker_filter_selected, state.selection.size),
            ),
        ),
        status = state.filter,
        onStatusChange = { filter -> if (filter != state.filter) onUpdate { withFilter(filter) } },
        types = state.types,
        onTypesChange = { types -> onUpdate { withTypes(types) } },
    )
}

@Composable
private fun PickerSelectionActions(
    state: AppPickerState,
    visible: List<AppRowUi>,
    disabledReason: (AppRowUi) -> String?,
    onUpdate: (AppPickerState.() -> AppPickerState) -> Unit,
) {
    val isDisabled: (AppRowUi) -> Boolean = { disabledReason(it) != null }
    val canSelect = visible.any { it.packageName !in state.selection && !isDisabled(it) }
    val canDeselect = visible.any { it.packageName in state.selection }
    val selectAllDescription = stringResource(R.string.app_picker_select_all_description)
    val deselectAllDescription = stringResource(R.string.app_picker_deselect_all_description)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = HmaDimens.ScreenPadding, end = 8.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.app_picker_selected_count, state.selection.size, state.selection.size),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                text = pluralStringResource(R.plurals.app_picker_shown_count, visible.size, visible.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(
            onClick = { onUpdate { selectAll(visible, isDisabled) } },
            enabled = canSelect,
            modifier = Modifier.semantics { contentDescription = selectAllDescription },
        ) {
            Text(stringResource(R.string.app_picker_select_all))
        }
        TextButton(
            onClick = { onUpdate { deselectAll(visible) } },
            enabled = canDeselect,
            modifier = Modifier.semantics { contentDescription = deselectAllDescription },
        ) {
            Text(stringResource(R.string.app_picker_deselect_all))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickerList(
    state: AppPickerState,
    rows: List<AppRowUi>?,
    visible: List<AppRowUi>,
    refreshing: Boolean,
    icon: @Composable (packageName: String) -> Any?,
    hint: (AppRowUi, Boolean) -> String?,
    disabledReason: (AppRowUi) -> String?,
    onUpdate: (AppPickerState.() -> AppPickerState) -> Unit,
    onRefresh: () -> Unit,
    bottomPadding: Dp,
) {
    val loading = rows == null || (rows.isEmpty() && refreshing)
    if (loading) {
        val loadingDescription = stringResource(R.string.app_picker_loading)
        Column(Modifier.fillMaxSize()) {
            repeat(8) { index ->
                SkeletonRow(loadingDescription = if (index == 0) loadingDescription else null)
            }
        }
        return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.query, state.filter, state.types) { listState.scrollToItem(0) }

    val selectedText = stringResource(R.string.app_picker_state_selected)
    val notSelectedText = stringResource(R.string.app_picker_state_not_selected)

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(bottom = bottomPadding),
            modifier = Modifier.fillMaxSize(),
        ) {
            when {
                rows.isEmpty() -> item(key = "empty_no_apps") {
                    EmptyState(
                        icon = painterResource(R.drawable.outline_android_24),
                        title = stringResource(R.string.app_picker_empty_no_apps_title),
                        body = stringResource(R.string.app_picker_empty_no_apps_body),
                        actionLabel = stringResource(R.string.refresh),
                        onAction = onRefresh,
                    )
                }
                visible.isEmpty() -> item(key = "empty_no_match") {
                    EmptyState(
                        icon = painterResource(R.drawable.ic_picker_search_24),
                        title = stringResource(R.string.app_picker_empty_no_match_title),
                        body = stringResource(
                            when {
                                !state.types.system -> R.string.app_picker_empty_no_match_system_body
                                !state.types.user -> R.string.app_picker_empty_no_match_user_body
                                else -> R.string.app_picker_empty_no_match_body
                            },
                        ),
                        actionLabel = if (state.hasActiveFilters) stringResource(R.string.app_picker_clear_filters) else null,
                        onAction = { onUpdate { clearFilters() } },
                    )
                }
                else -> items(visible, key = { it.packageName }) { row ->
                    val checked = row.packageName in state.selection
                    val reason = disabledReason(row)
                    val disabled = reason != null
                    AppRow(
                        label = row.label,
                        packageName = row.packageName,
                        icon = icon(row.packageName),
                        summary = reason ?: hint(row, checked),
                        trailing = AppRowTrailing.Checkbox(checked),
                        stateDescription = if (checked) selectedText else notSelectedText,
                        enabled = !disabled || checked,
                        onClick = { onUpdate { toggle(row.packageName, disabled) } },
                        modifier = if (disabled) Modifier.alpha(0.6f) else Modifier,
                    )
                }
            }
        }
    }
}

private val previewRows = listOf(
    previewRow("com.example.bank", "Example Bank"),
    previewRow("com.example.wallet", "Example Wallet"),
    previewRow("com.example.game", "Example Game", restricted = true),
    previewRow("com.android.settings", "Settings", isSystem = true),
)

private fun previewRow(pkg: String, label: String, isSystem: Boolean = false, restricted: Boolean = false) = AppRowUi(
    packageName = pkg, label = label, isSystem = isSystem, restricted = restricted, useWhitelist = false,
    profileName = null, profileOutOfSync = false, listNames = emptyList(), smartListNames = emptyList(),
    settingTemplateNames = emptyList(), settingsPresetNames = emptyList(), alsoHideCount = 0,
    alwaysShowCount = 0, extraSettingCount = 0,
)

@Composable
private fun AppPickerPreviewContent(rows: List<AppRowUi>?, state: AppPickerState) {
    HmaTheme {
        AppPickerContent(
            title = "Apps hidden by \"Banking blockers\"",
            confirmLabel = "Done",
            state = state,
            rows = rows,
            visible = state.visibleRows(rows.orEmpty(), Locale.ROOT),
            refreshing = false,
            sortMethod = SortMethod.BY_LABEL,
            reverseOrder = false,
            icon = { painterResource(R.drawable.outline_android_24) },
            hint = { row, selected -> if (selected && !row.restricted) "Will be restricted" else null },
            disabledReason = { if (it.packageName == "com.example.game") "Uses the allow-list mode" else null },
            onUpdate = {},
            onSortChange = { _, _ -> },
            onRefresh = {},
            onClose = {},
            onConfirm = {},
        )
    }
}

@HmaPreviews
@Composable
private fun AppPickerPreview() {
    AppPickerPreviewContent(previewRows, AppPickerState(setOf("com.example.wallet", "com.example.game")))
}

@Preview(name = "Tablet", widthDp = 1000, heightDp = 700, showBackground = true)
@Composable
private fun AppPickerTabletPreview() {
    AppPickerPreviewContent(previewRows, AppPickerState(setOf("com.example.wallet"), types = AppTypes(user = true, system = true)))
}

@Preview(name = "Loading", showBackground = true)
@Composable
private fun AppPickerLoadingPreview() {
    AppPickerPreviewContent(null, AppPickerState(emptySet()))
}

@Preview(name = "No match", showBackground = true)
@Composable
private fun AppPickerNoMatchPreview() {
    AppPickerPreviewContent(previewRows, AppPickerState(emptySet(), query = "zzz"))
}
