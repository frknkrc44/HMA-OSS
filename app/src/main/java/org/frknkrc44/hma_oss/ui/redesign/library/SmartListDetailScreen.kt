package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.FilterChipRow
import org.frknkrc44.hma_oss.ui.compose.components.FilterOption
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.util.AppListSort
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.compose.util.smartListDisplayName
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator

/**
 * Smart list detail: detected apps (installed first, uninstalled in their own section) with a
 * switch per app for "Never include in smart lists" (which applies to every smart list), a search
 * field, a System filter chip and the shared app list sort.
 *
 * Installed rows open the app; uninstalled rows toggle their switch instead.
 */
@Composable
fun SmartListDetailScreen(viewModel: SmartListDetailViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val navigator = rememberHmaNavigator()
    val resources = LocalResources.current

    LibraryEventsEffect(viewModel.events, feedback, navigator)
    val locale = LocalConfiguration.current.locales[0]
    LaunchedEffect(locale) { viewModel.setLocale(locale) }

    val subtitle = when (val s = state) {
        is SmartListDetailState.Loaded ->
            resources.getQuantityString(R.plurals.library_smart_detected, s.includedCount, s.includedCount)
        else -> stringResource(R.string.library_smart_list)
    }

    HmaScreen(
        title = smartListDisplayName(viewModel.name),
        subtitle = subtitle,
        onBack = { navigator?.navigateUp() },
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = viewModel::refreshDetection,
                enabled = state !is SmartListDetailState.Unavailable && !refreshing,
            ) {
                Icon(
                    painterResource(R.drawable.baseline_refresh_24),
                    contentDescription = stringResource(R.string.library_refresh_detection),
                )
            }
            if (state is SmartListDetailState.Loaded) {
                LibraryOverflowMenu { close -> SmartListSortItems(query.sort, viewModel::setSort, close) }
            }
        },
    ) { padding ->
        when (val s = state) {
            SmartListDetailState.Loading -> LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
                items(6) { index ->
                    SkeletonRow(loadingDescription = if (index == 0) stringResource(R.string.library_smart_loading) else null)
                }
            }
            SmartListDetailState.Unavailable -> EmptyState(
                icon = painterResource(R.drawable.plug_connect_24px),
                title = stringResource(R.string.library_smart_unavailable_title),
                body = stringResource(R.string.library_smart_unavailable_body),
                modifier = Modifier.padding(padding),
            )
            is SmartListDetailState.Loaded -> SmartListMembers(s, query, padding, viewModel) { pkg ->
                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
            }
        }
    }

    if (refreshing) LibraryProgressDialog(stringResource(R.string.library_refresh_detection_running))
}

@Composable
private fun SmartListSortItems(sort: AppListSort, onSortChange: (AppListSort) -> Unit, close: () -> Unit) {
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
                close()
                onSortChange(sort.copy(method = method))
            },
            trailingIcon = { RadioButton(selected = isSelected, onClick = null) },
            modifier = Modifier.semantics { selected = isSelected },
        )
    }
    HorizontalDivider()
    DropdownMenuItem(
        text = { Text(stringResource(R.string.list_reverse_order)) },
        onClick = { onSortChange(sort.copy(reverse = !sort.reverse)) },
        trailingIcon = { Checkbox(checked = sort.reverse, onCheckedChange = null) },
        modifier = Modifier.semantics { toggleableState = ToggleableState(sort.reverse) },
    )
}

private val SortMethod.labelRes: Int
    get() = when (this) {
        SortMethod.BY_LABEL -> R.string.list_sort_by_label
        SortMethod.BY_PACKAGE_NAME -> R.string.list_sort_by_package_name
        SortMethod.BY_INSTALL_TIME -> R.string.list_sort_by_install_time
        SortMethod.BY_UPDATE_TIME -> R.string.list_sort_by_update_time
    }

@Composable
private fun SmartListMembers(
    state: SmartListDetailState.Loaded,
    query: SmartListQuery,
    padding: PaddingValues,
    viewModel: SmartListDetailViewModel,
    onOpen: (String) -> Unit,
) {
    val resources = LocalResources.current
    val sections = state.sections
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item(key = "intro", contentType = "intro") {
            Text(
                stringResource(R.string.library_smart_explanation),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
            )
        }
        if (state.rows.isEmpty()) {
            item(key = "empty", contentType = "empty") {
                EmptyState(
                    icon = smartListIcon(),
                    title = stringResource(R.string.library_smart_empty_title),
                    body = stringResource(R.string.library_smart_empty_body),
                )
            }
            return@LazyColumn
        }
        item(key = "search", contentType = "search") {
            SmartListSearchField(query.text, viewModel::setQueryText)
        }
        item(key = "chips", contentType = "chips") {
            FilterChipRow(
                options = listOf(FilterOption(SYSTEM_CHIP, stringResource(R.string.library_filter_system))),
                selected = if (query.showSystem) setOf(SYSTEM_CHIP) else emptySet(),
                multiSelect = true,
                onSelectionChange = { viewModel.setShowSystem(SYSTEM_CHIP in it) },
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (sections.isEmpty) {
            item(key = "no-match", contentType = "empty") {
                EmptyState(
                    icon = painterResource(R.drawable.ic_picker_search_24),
                    title = stringResource(R.string.library_smart_no_match_title),
                    body = stringResource(
                        if (sections.hiddenSystemCount > 0) {
                            R.string.library_smart_no_match_system_body
                        } else {
                            R.string.library_smart_no_match_body
                        },
                    ),
                )
            }
        }
        items(sections.installed, key = { it.member.packageName }, contentType = { "app" }) { row ->
            SmartMemberItem(row, viewModel, onOpen)
        }
        if (sections.hiddenSystemCount > 0 && !sections.isEmpty) {
            item(key = "hidden-system", contentType = "note") {
                Text(
                    resources.getQuantityString(
                        R.plurals.library_smart_system_hidden,
                        sections.hiddenSystemCount,
                        sections.hiddenSystemCount,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 12.dp),
                )
            }
        }
        if (sections.uninstalled.isNotEmpty()) {
            item(key = "uninstalled-header", contentType = "header") {
                SectionHeader(stringResource(R.string.library_smart_not_installed_section, sections.uninstalled.size))
            }
            items(sections.uninstalled, key = { it.member.packageName }, contentType = { "app" }) { row ->
                SmartMemberItem(row, viewModel, onOpen)
            }
        }
    }
}

private const val SYSTEM_CHIP = "system"

@Composable
private fun SmartListSearchField(text: String, onTextChange: (String) -> Unit) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = text,
        onValueChange = onTextChange,
        label = { Text(stringResource(R.string.library_search_label)) },
        placeholder = { Text(stringResource(R.string.library_search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), null) },
        trailingIcon = if (text.isNotEmpty()) {
            {
                IconButton(onClick = { onTextChange("") }) {
                    Icon(painterResource(R.drawable.ic_close_24), stringResource(R.string.library_clear_search))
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
private fun SmartMemberItem(row: SmartMemberRow, viewModel: SmartListDetailViewModel, onOpen: (String) -> Unit) {
    val readOnly = LocalReadOnly.current
    val member = row.member
    val toggle = { included: Boolean -> viewModel.setIncluded(member.packageName, member.label, included) }
    val status = stringResource(
        if (row.included) R.string.library_smart_included else R.string.library_smart_never_included,
    )
    val summary = if (member.installed) status else stringResource(R.string.library_not_installed_with, status)
    AppRow(
        label = member.label,
        packageName = member.packageName,
        icon = rememberAppIcon(member.packageName),
        summary = summary,
        trailing = if (readOnly) {
            AppRowTrailing.None
        } else {
            AppRowTrailing.Switch(
                checked = row.included,
                onCheckedChange = toggle,
                contentDescription = stringResource(R.string.library_smart_include_description, member.label),
            )
        },
        onClickLabel = if (member.installed) {
            stringResource(R.string.library_open_app, member.label)
        } else {
            stringResource(R.string.library_smart_include_description, member.label)
        },
        enabled = member.installed || !readOnly,
        onClick = { if (member.installed) onOpen(member.packageName) else toggle(!row.included) },
    )
}
