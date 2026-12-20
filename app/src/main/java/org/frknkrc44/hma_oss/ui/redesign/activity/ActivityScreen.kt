package org.frknkrc44.hma_oss.ui.redesign.activity

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.util.WikiUtils
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.ui.compose.components.AppRow
import org.frknkrc44.hma_oss.ui.compose.components.AppRowTrailing
import org.frknkrc44.hma_oss.ui.compose.components.ConfirmSheet
import org.frknkrc44.hma_oss.ui.compose.components.EmptyState
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors
import org.frknkrc44.hma_oss.ui.compose.util.rememberAppIcon
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import java.text.NumberFormat

enum class ActivitySegment { Statistics, Logs }

/** Activity tab: per-app statistics and module logs. */
@Composable
fun ActivityScreen(viewModel: ActivityViewModel) {
    val navigator = rememberHmaNavigator()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var segment by rememberSaveable { mutableStateOf(ActivitySegment.Statistics) }
    var confirmResetStats by rememberSaveable { mutableStateOf(false) }
    var confirmClearLogs by rememberSaveable { mutableStateOf(false) }

    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val statsRefreshing by viewModel.statsRefreshing.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val logsRefreshing by viewModel.logsRefreshing.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val expanded by viewModel.expanded.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.messages.collect { message ->
            val isError = message in ErrorMessages
            snackbarHostState.showSnackbar(
                message = resources.getString(message.textRes),
                withDismissAction = isError,
                duration = if (isError) SnackbarDuration.Long else SnackbarDuration.Short,
            )
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/x-log"),
    ) { uri ->
        if (uri != null) viewModel.exportLogs { context.contentResolver.openOutputStream(uri) }
    }

    fun showMessage(message: ActivityMessage) {
        scope.launch {
            snackbarHostState.showSnackbar(
                message = resources.getString(message.textRes),
                withDismissAction = message in ErrorMessages,
            )
        }
    }

    fun exportLogs() {
        if (!viewModel.hasLogsToExport()) {
            viewModel.notifyNothingToExport()
            return
        }
        try {
            exportLauncher.launch(logExportFileName())
        } catch (_: ActivityNotFoundException) {
            showMessage(ActivityMessage.ExportFailed)
        }
    }

    HmaScreen(
        title = stringResource(R.string.shell_nav_activity),
        snackbarHostState = snackbarHostState,
        actions = {
            IconButton(
                onClick = {
                    when (segment) {
                        ActivitySegment.Statistics -> viewModel.refreshStats()
                        ActivitySegment.Logs -> viewModel.refreshLogs()
                    }
                },
            ) {
                Icon(
                    painter = painterResource(R.drawable.baseline_refresh_24),
                    contentDescription = stringResource(R.string.activity_refresh),
                )
            }
            OverflowMenu(
                segment = segment,
                canResetStats = stats is StatsState.Loaded,
                canExportLogs = (logs as? LogsState.Loaded)?.canExport == true,
                canClearLogs = logs is LogsState.Loaded,
                onOpenHelp = { navigator?.openUri(WikiUtils.filterCategoriesURL) },
                onResetStats = { confirmResetStats = true },
                onExportLogs = ::exportLogs,
                onClearLogs = { confirmClearLogs = true },
            )
        },
    ) { padding ->
        ActivityContent(
            segment = segment,
            onSegmentChange = { segment = it },
            stats = stats,
            statsRefreshing = statsRefreshing,
            logs = logs,
            logsRefreshing = logsRefreshing,
            filter = filter,
            expanded = expanded,
            contentPadding = padding,
            onOpenApp = { packageName ->
                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = packageName).toBundle())
            },
            onRefreshStats = viewModel::refreshStats,
            onRefreshLogs = viewModel::refreshLogs,
            onQueryChange = viewModel::setQuery,
            onMinLevelChange = viewModel::setMinLevel,
            onOldestFirstChange = viewModel::setOldestFirst,
            onShowAllLogs = viewModel::showAllLogs,
            onToggleExpanded = viewModel::toggleExpanded,
            onCopied = {
                // Android 13+ confirms copies itself.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    scope.launch {
                        snackbarHostState.showSnackbar(resources.getString(R.string.activity_logs_copied))
                    }
                }
            },
        )
    }

    if (confirmResetStats) {
        ConfirmSheet(
            title = stringResource(R.string.activity_stats_reset_title),
            consequence = stringResource(R.string.activity_stats_reset_consequence),
            confirmLabel = stringResource(R.string.activity_stats_reset_confirm),
            dismissLabel = stringResource(R.string.activity_cancel),
            onConfirm = {
                confirmResetStats = false
                viewModel.resetStats()
            },
            onDismissRequest = { confirmResetStats = false },
            icon = painterResource(R.drawable.outline_delete_24),
        )
    }
    if (confirmClearLogs) {
        ConfirmSheet(
            title = stringResource(R.string.activity_logs_clear_title),
            consequence = stringResource(R.string.activity_logs_clear_consequence),
            confirmLabel = stringResource(R.string.activity_logs_clear_confirm),
            dismissLabel = stringResource(R.string.activity_cancel),
            onConfirm = {
                confirmClearLogs = false
                viewModel.clearLogs()
            },
            onDismissRequest = { confirmClearLogs = false },
            icon = painterResource(R.drawable.outline_delete_24),
        )
    }
}

private val ErrorMessages = setOf(
    ActivityMessage.StatsReadFailed,
    ActivityMessage.ExportFailed,
    ActivityMessage.NothingToExport,
)

private val ActivityMessage.textRes: Int
    get() = when (this) {
        ActivityMessage.StatsReset -> R.string.activity_stats_reset_done
        ActivityMessage.StatsReadFailed -> R.string.activity_stats_read_failed
        ActivityMessage.LogsCleared -> R.string.activity_logs_cleared
        ActivityMessage.LogsExported -> R.string.activity_logs_exported
        ActivityMessage.ExportFailed -> R.string.activity_logs_export_failed
        ActivityMessage.NothingToExport -> R.string.activity_logs_nothing_to_export
    }

@Composable
private fun OverflowMenu(
    segment: ActivitySegment,
    canResetStats: Boolean,
    canExportLogs: Boolean,
    canClearLogs: Boolean,
    onOpenHelp: () -> Unit,
    onResetStats: () -> Unit,
    onExportLogs: () -> Unit,
    onClearLogs: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painter = painterResource(R.drawable.more_vert_24px),
                contentDescription = stringResource(R.string.activity_more_options),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            @Composable
            fun item(label: Int, icon: Int, enabled: Boolean = true, onClick: () -> Unit) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
                    enabled = enabled,
                    onClick = {
                        open = false
                        onClick()
                    },
                )
            }
            when (segment) {
                ActivitySegment.Statistics -> {
                    item(R.string.activity_stats_help, R.drawable.baseline_help_outline_24, onClick = onOpenHelp)
                    item(R.string.activity_stats_reset, R.drawable.outline_delete_24, canResetStats, onResetStats)
                }
                ActivitySegment.Logs -> {
                    item(R.string.activity_logs_export, R.drawable.outline_save_24, canExportLogs, onExportLogs)
                    item(R.string.activity_logs_clear, R.drawable.outline_delete_24, canClearLogs, onClearLogs)
                }
            }
        }
    }
}

@Composable
internal fun ActivityContent(
    segment: ActivitySegment,
    onSegmentChange: (ActivitySegment) -> Unit,
    stats: StatsState,
    statsRefreshing: Boolean,
    logs: LogsState,
    logsRefreshing: Boolean,
    filter: LogFilter,
    expanded: Set<Int>,
    contentPadding: PaddingValues,
    onOpenApp: (String) -> Unit,
    onRefreshStats: () -> Unit,
    onRefreshLogs: () -> Unit,
    onQueryChange: (String) -> Unit,
    onMinLevelChange: (MinLogLevel) -> Unit,
    onOldestFirstChange: (Boolean) -> Unit,
    onShowAllLogs: () -> Unit,
    onToggleExpanded: (Int) -> Unit,
    onCopied: () -> Unit,
) {
    val layoutDirection = LocalLayoutDirection.current
    Column(
        Modifier
            .fillMaxSize()
            .padding(
                start = contentPadding.calculateStartPadding(layoutDirection),
                end = contentPadding.calculateEndPadding(layoutDirection),
            ),
    ) {
        SegmentRow(
            segment = segment,
            onSegmentChange = onSegmentChange,
            modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        )
        val refreshing = when (segment) {
            ActivitySegment.Statistics -> statsRefreshing && stats !is StatsState.Loading
            ActivitySegment.Logs -> logsRefreshing && logs !is LogsState.Loading
        }
        RefreshIndicator(refreshing)
        val listPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)
        when (segment) {
            ActivitySegment.Statistics -> StatisticsPane(
                state = stats,
                contentPadding = listPadding,
                onOpenApp = onOpenApp,
                onRefresh = onRefreshStats,
            )
            ActivitySegment.Logs -> LogsPane(
                state = logs,
                filter = filter,
                expanded = expanded,
                contentPadding = listPadding,
                onRefresh = onRefreshLogs,
                onQueryChange = onQueryChange,
                onMinLevelChange = onMinLevelChange,
                onOldestFirstChange = onOldestFirstChange,
                onShowAll = onShowAllLogs,
                onToggleExpanded = onToggleExpanded,
                onCopied = onCopied,
            )
        }
    }
}

@Composable
private fun SegmentRow(
    segment: ActivitySegment,
    onSegmentChange: (ActivitySegment) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = mapOf(
        ActivitySegment.Statistics to stringResource(R.string.activity_segment_statistics),
        ActivitySegment.Logs to stringResource(R.string.activity_segment_logs),
    )
    val segments = ActivitySegment.entries
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        segments.forEachIndexed { index, item ->
            SegmentedButton(
                selected = segment == item,
                onClick = { onSegmentChange(item) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = segments.size),
                ) {
                Text(labels.getValue(item))
            }
        }
    }
}

@Composable
private fun RefreshIndicator(visible: Boolean) {
    Box(Modifier.fillMaxWidth().height(4.dp)) {
        if (visible) {
            val description = stringResource(R.string.activity_refreshing)
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
private fun LoadingRows(showSummary: Boolean) {
    val description = stringResource(R.string.activity_loading)
    Column(Modifier.fillMaxWidth()) {
        repeat(6) { index ->
            SkeletonRow(
                loadingDescription = if (index == 0) description else null,
                showSummary = showSummary,
            )
        }
    }
}

// region Statistics

@Composable
private fun StatisticsPane(
    state: StatsState,
    contentPadding: PaddingValues,
    onOpenApp: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    when (state) {
        StatsState.Loading -> LoadingRows(showSummary = true)
        StatsState.Unavailable -> EmptyState(
            icon = painterResource(R.drawable.outline_info_24),
            title = stringResource(R.string.activity_stats_unavailable_title),
            body = stringResource(R.string.activity_stats_unavailable_body),
            actionLabel = stringResource(R.string.activity_refresh),
            onAction = onRefresh,
            modifier = Modifier.fillMaxWidth(),
        )
        is StatsState.Loaded -> if (state.rows.isEmpty()) {
            EmptyState(
                icon = painterResource(R.drawable.inbox_text_24),
                title = stringResource(R.string.activity_stats_empty_title),
                body = stringResource(R.string.activity_stats_empty_body),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val numbers = remember { NumberFormat.getIntegerInstance() }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                item(key = "total", contentType = "total") {
                    StatsTotal(total = state.total, apps = state.rows.size, numbers = numbers)
                }
                items(state.rows, key = { it.packageName }, contentType = { "app" }) { row ->
                    AppRow(
                        label = row.label,
                        packageName = row.packageName,
                        icon = rememberAppIcon(row.packageName, retryKey = row.label),
                        onClick = { onOpenApp(row.packageName) },
                        summary = statSummary(row, numbers),
                        trailing = AppRowTrailing.Chevron,
                        onClickLabel = stringResource(R.string.activity_stats_open_app, row.label),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsTotal(total: Int, apps: Int, numbers: NumberFormat) {
    Column(
        Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(R.string.activity_stats_total_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = numbers.format(total),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = pluralStringResource(R.plurals.activity_stats_total_apps, apps, apps),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun statSummary(row: StatRow, numbers: NumberFormat): String {
    val counts = row.counts
    val parts = listOf(
        R.string.activity_stats_category_apps to counts.packageManagerCount,
        R.string.activity_stats_category_launches to counts.activityLaunchCount,
        R.string.activity_stats_category_settings to counts.settingsCount,
        R.string.activity_stats_category_installer to counts.installerCount,
        R.string.activity_stats_category_other to counts.othersCount,
    ).filter { it.second > 0 }.map { (res, count) -> stringResource(res, numbers.format(count)) }
    val total = pluralStringResource(R.plurals.activity_stats_app_total, row.total, numbers.format(row.total))
    return if (parts.isEmpty()) total else total + "\n" + parts.joinToString(" · ")
}

// endregion

// region Logs

@Composable
private fun LogsPane(
    state: LogsState,
    filter: LogFilter,
    expanded: Set<Int>,
    contentPadding: PaddingValues,
    onRefresh: () -> Unit,
    onQueryChange: (String) -> Unit,
    onMinLevelChange: (MinLogLevel) -> Unit,
    onOldestFirstChange: (Boolean) -> Unit,
    onShowAll: () -> Unit,
    onToggleExpanded: (Int) -> Unit,
    onCopied: () -> Unit,
) {
    when (state) {
        LogsState.Loading -> LoadingRows(showSummary = true)
        LogsState.Unavailable -> EmptyState(
            icon = painterResource(R.drawable.outline_info_24),
            title = stringResource(R.string.activity_logs_unavailable_title),
            body = stringResource(R.string.activity_logs_unavailable_body),
            actionLabel = stringResource(R.string.activity_refresh),
            onAction = onRefresh,
            modifier = Modifier.fillMaxWidth(),
        )
        is LogsState.Loaded -> Column(Modifier.fillMaxSize()) {
            LogSearchField(
                query = filter.query,
                onQueryChange = onQueryChange,
                modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
            )
            LogFilterRow(
                filter = filter,
                onMinLevelChange = onMinLevelChange,
                onOldestFirstChange = onOldestFirstChange,
            )
            when {
                state.totalCount == 0 -> EmptyState(
                    icon = painterResource(R.drawable.inbox_text_24),
                    title = stringResource(R.string.activity_logs_empty_title),
                    body = stringResource(R.string.activity_logs_empty_body),
                    modifier = Modifier.fillMaxWidth(),
                )
                state.entries.isEmpty() -> EmptyState(
                    icon = painterResource(R.drawable.ic_picker_search_24),
                    title = stringResource(R.string.activity_logs_no_match_title),
                    body = stringResource(R.string.activity_logs_no_match_body),
                    actionLabel = stringResource(R.string.activity_logs_show_all),
                    onAction = onShowAll,
                    modifier = Modifier.fillMaxWidth(),
                )
                else -> {
                    Text(
                        text = stringResource(R.string.activity_logs_shown_count, state.entries.size, state.totalCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
                        items(state.entries, key = { it.id }, contentType = { "log" }) { entry ->
                            LogRow(
                                entry = entry,
                                expanded = entry.id in expanded,
                                onToggleExpanded = { onToggleExpanded(entry.id) },
                                onCopied = onCopied,
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(stringResource(R.string.activity_logs_search_label)) },
        placeholder = { Text(stringResource(R.string.activity_logs_search_placeholder)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_picker_search_24), contentDescription = null) },
        trailingIcon = if (query.isEmpty()) null else {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close_24),
                        contentDescription = stringResource(R.string.activity_logs_clear_search),
                    )
                }
            }
        },
    )
}

@Composable
private fun LogFilterRow(
    filter: LogFilter,
    onMinLevelChange: (MinLogLevel) -> Unit,
    onOldestFirstChange: (Boolean) -> Unit,
) {
    val minLevelLabel = stringResource(R.string.activity_logs_min_level)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = HmaDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = minLevelLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MinLogLevel.entries.forEach { level ->
                val selected = filter.minLevel == level
                FilterChip(
                    selected = selected,
                    onClick = { onMinLevelChange(level) },
                    label = { Text(stringResource(level.labelRes)) },
                    leadingIcon = if (selected) {
                        { SelectedCheck() }
                    } else {
                        null
                    },
                )
            }
        }
        VerticalDivider(Modifier.height(32.dp))
        FilterChip(
            selected = filter.oldestFirst,
            onClick = { onOldestFirstChange(!filter.oldestFirst) },
            label = { Text(stringResource(R.string.activity_logs_oldest_first)) },
            leadingIcon = if (filter.oldestFirst) {
                { SelectedCheck() }
            } else {
                null
            },
        )
    }
}

@Composable
private fun SelectedCheck() {
    Icon(
        painter = painterResource(R.drawable.check_24px),
        contentDescription = null,
        modifier = Modifier.size(FilterChipDefaults.IconSize),
    )
}

private val MinLogLevel.labelRes: Int
    get() = when (this) {
        MinLogLevel.DEBUG -> R.string.activity_log_level_debug
        MinLogLevel.INFO -> R.string.activity_log_level_info
        MinLogLevel.WARN -> R.string.activity_log_level_warn
        MinLogLevel.ERROR -> R.string.activity_log_level_error
    }

private data class LevelStyle(val icon: Painter, val label: String, val tint: Color)

@Composable
private fun levelStyle(entry: LogEntry): LevelStyle = when (entry.level) {
    LogLevel.VERBOSE -> LevelStyle(
        painterResource(R.drawable.outline_bug_report_24),
        stringResource(R.string.activity_log_level_verbose),
        MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LogLevel.DEBUG -> LevelStyle(
        painterResource(R.drawable.outline_bug_report_24),
        stringResource(R.string.activity_log_level_debug),
        MaterialTheme.colorScheme.onSurfaceVariant,
    )
    LogLevel.INFO -> LevelStyle(
        painterResource(R.drawable.outline_info_24),
        stringResource(R.string.activity_log_level_info),
        MaterialTheme.colorScheme.primary,
    )
    LogLevel.WARN -> LevelStyle(
        painterResource(R.drawable.ic_warning_24),
        stringResource(R.string.activity_log_level_warn),
        MaterialTheme.hmaColors.warning,
    )
    LogLevel.ERROR -> LevelStyle(
        painterResource(R.drawable.ic_error_24),
        stringResource(R.string.activity_log_level_error),
        MaterialTheme.colorScheme.error,
    )
    LogLevel.UNKNOWN -> LevelStyle(
        painterResource(R.drawable.baseline_help_outline_24),
        stringResource(R.string.activity_log_level_unknown, entry.rawLevel.trim()),
        MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private const val COLLAPSED_MESSAGE_LINES = 6

@Composable
private fun LogRow(
    entry: LogEntry,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onCopied: () -> Unit,
) {
    val style = levelStyle(entry)
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var overflows by remember(entry.id) { mutableStateOf(false) }
    val copyDescription = stringResource(R.string.activity_logs_copy_description)

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = HmaDimens.ScreenPadding, end = 8.dp, top = 8.dp),
    ) {
        Row(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = style.icon,
                contentDescription = null,
                tint = style.tint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = style.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = entry.date,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SelectionContainer {
            Column {
                Text(
                    text = entry.tag,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = entry.message.trimEnd(),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_MESSAGE_LINES,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (expanded || overflows) {
                TextButton(onClick = onToggleExpanded) {
                    Text(
                        stringResource(
                            if (expanded) R.string.activity_logs_show_less else R.string.activity_logs_show_more,
                        ),
                    )
                }
            }
            TextButton(
                onClick = {
                    scope.launch {
                        clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(entry.tag, entry.toLogLine())))
                        onCopied()
                    }
                },
                modifier = Modifier.semantics { contentDescription = copyDescription },
            ) {
                Text(stringResource(R.string.activity_logs_copy))
            }
        }
    }
}

// endregion

@HmaPreviews
@Composable
private fun ActivityStatisticsPreview() {
    HmaTheme {
        Surface {
            ActivityContent(
                segment = ActivitySegment.Statistics,
                onSegmentChange = {},
                stats = StatsState.Loaded(
                    rows = listOf(
                        StatRow("com.example.bank", "Bank", FilterHolder.FilterCount(200, 50, 2, 60, 0)),
                        StatRow("org.games.chess", "Chess", FilterHolder.FilterCount(12, 0, 0, 0, 1)),
                    ),
                    total = 325,
                ),
                statsRefreshing = false,
                logs = LogsState.Loading,
                logsRefreshing = false,
                filter = LogFilter(),
                expanded = emptySet(),
                contentPadding = PaddingValues(),
                onOpenApp = {},
                onRefreshStats = {},
                onRefreshLogs = {},
                onQueryChange = {},
                onMinLevelChange = {},
                onOldestFirstChange = {},
                onShowAllLogs = {},
                onToggleExpanded = {},
                onCopied = {},
            )
        }
    }
}

@HmaPreviews
@Composable
private fun ActivityLogsPreview() {
    val entries = LogParser.parse(
        """
        [ INFO] <12-20 10:00:01> (HMA-Service) Service started
        [ WARN] <12-20 10:00:02> (HMA-Hook) Hook took long
        [ERROR] <12-20 10:00:03> (HMA-Hook) Something failed
        java.lang.IllegalStateException: boom
            at a.b.c(Unknown Source)
        """.trimIndent(),
    )
    HmaTheme {
        Surface {
            ActivityContent(
                segment = ActivitySegment.Logs,
                onSegmentChange = {},
                stats = StatsState.Loading,
                statsRefreshing = false,
                logs = LogsState.Loaded(LogFilter().apply(entries), entries.size, canExport = true),
                logsRefreshing = true,
                filter = LogFilter(),
                expanded = emptySet(),
                contentPadding = PaddingValues(),
                onOpenApp = {},
                onRefreshStats = {},
                onRefreshLogs = {},
                onQueryChange = {},
                onMinLevelChange = {},
                onOldestFirstChange = {},
                onShowAllLogs = {},
                onToggleExpanded = {},
                onCopied = {},
            )
        }
    }
}
