package org.frknkrc44.hma_oss.ui.redesign.overview

import android.content.Intent
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.widget.Chronometer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.util.WikiUtils
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.BuildConfig
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SkeletonRow
import org.frknkrc44.hma_oss.ui.compose.components.StatusBanner
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.HmaPreviews
import org.frknkrc44.hma_oss.ui.compose.theme.HmaTheme
import org.frknkrc44.hma_oss.ui.redesign.appdetail.AppDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.library.ListDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileDetailFragmentArgs
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileSuggestionCard
import org.frknkrc44.hma_oss.ui.redesign.profiles.ProfileSuggestionSession
import org.frknkrc44.hma_oss.ui.redesign.shell.EditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.asString
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberHmaNavigator
import java.text.NumberFormat

/** Release page offered when app and module versions differ. */
private const val LATEST_RELEASE_URL = "https://github.com/frknkrc44/HMA-OSS/releases/latest"

/** Callbacks of [OverviewContent]. */
class OverviewActions(
    val onStatusAction: (StatusAction) -> Unit = {},
    val onOpenApps: () -> Unit = {},
    val onOpenApp: (String) -> Unit = {},
    val onNewList: () -> Unit = {},
    val onNewProfile: () -> Unit = {},
    val onOpenProfile: (String) -> Unit = {},
    val onCleanUp: (List<String>) -> Unit = {},
    val onMigrate: (ConflictingModule) -> Unit = {},
    val onViewUpdate: () -> Unit = {},
    val onStatusLongPress: () -> Unit = {},
)

@Composable
fun OverviewScreen(viewModel: OverviewViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val navigator = rememberHmaNavigator()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val context = LocalContext.current
    val resources = LocalResources.current
    var showHowToUse by rememberSaveable { mutableStateOf(false) }
    var showCountdown by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel, feedback) {
        viewModel.events.collect { event ->
            when (event) {
                is OverviewEvent.Edit -> launch { feedback.show(event.result, event.message.resolve(resources)) }
                // Same intent as the legacy FixIssueAdapter
                is OverviewEvent.Uninstall -> context.startActivity(
                    Intent(Intent.ACTION_DELETE).apply { data = "package:${event.packageName}".toUri() },
                )
            }
        }
    }

    val actions = remember(navigator, viewModel) {
        OverviewActions(
            onStatusAction = { action ->
                when (action) {
                    StatusAction.HowToActivate -> navigator?.openUri(WikiUtils.mainPageURL)
                    StatusAction.FixIssues -> navigator?.navigate(R.id.nav_fix_issue)
                    StatusAction.ViewLogs -> navigator?.navigateToTopLevel(R.id.nav_activity)
                    StatusAction.UpdateModule, StatusAction.GetLatestRelease -> navigator?.openUri(LATEST_RELEASE_URL.toUri())
                }
            },
            onOpenApps = { navigator?.navigateToTopLevel(R.id.nav_apps) },
            onOpenApp = { pkg ->
                navigator?.navigate(R.id.nav_app_detail, AppDetailFragmentArgs(packageName = pkg).toBundle())
            },
            onNewList = { navigator?.navigate(R.id.nav_list_detail, ListDetailFragmentArgs(name = null).toBundle()) },
            onNewProfile = {
                navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = null).toBundle())
            },
            onOpenProfile = { name ->
                navigator?.navigate(R.id.nav_profile_detail, ProfileDetailFragmentArgs(name = name).toBundle())
            },
            onCleanUp = viewModel::cleanUpUninstalled,
            onMigrate = viewModel::requestMigration,
            onViewUpdate = viewModel::showUpdate,
            onStatusLongPress = { showCountdown = true },
        )
    }

    HmaScreen(
        title = stringResource(R.string.app_name),
        snackbarHostState = snackbarHostState,
        // The status card below explains every read-only state with its own action
        showReadOnlyBanner = false,
        serviceStatus = state.status,
        actions = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        painterResource(R.drawable.baseline_help_outline_24),
                        contentDescription = stringResource(R.string.overview_help),
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.overview_how_to_use)) },
                        onClick = {
                            menuOpen = false
                            showHowToUse = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.overview_open_wiki)) },
                        onClick = {
                            menuOpen = false
                            navigator?.openUri(WikiUtils.mainPageURL)
                        },
                    )
                }
            }
        },
    ) { padding ->
        OverviewContent(
            state = state,
            dismissedSuggestions = ProfileSuggestionSession.dismissed,
            actions = actions,
            feedback = feedback,
            contentPadding = padding,
        )
    }

    when (val current = dialog) {
        OverviewDialog.InternetConsent -> InternetConsentDialog(onAnswer = viewModel::answerInternetConsent)
        is OverviewDialog.Update -> UpdateDialog(
            versionName = current.info.versionName,
            content = current.info.content,
            onUpdate = {
                navigator?.openUri(current.info.downloadUrl.toUri())
                viewModel.dismissDialog()
            },
            onCancel = viewModel::dismissDialog,
        )
        is OverviewDialog.MigrateConfirm -> MigrateConfirmDialog(
            onMigrate = { viewModel.migrate(current.module, migrateData = true) },
            onUninstallOnly = { viewModel.migrate(current.module, migrateData = false) },
            onDismiss = viewModel::dismissDialog,
        )
        is OverviewDialog.MigrateResult -> MessageDialog(
            title = stringResource(R.string.home_migrate_data),
            message = stringResource(
                if (current.success) R.string.home_migrate_data_completed else R.string.home_migrate_data_failed,
            ),
            onDismiss = viewModel::dismissDialog,
        )
        null -> Unit
    }
    if (showHowToUse) {
        MessageDialog(
            title = stringResource(R.string.about_how_to_use_title),
            message = listOf(
                R.string.about_how_to_use_description_1,
                R.string.about_how_to_use_description_2,
                R.string.about_how_to_use_description_3,
            ).joinToString("\n\n") { resources.getString(it) },
            onDismiss = { showHowToUse = false },
        )
    }
    if (showCountdown) FinalCountdownDialog(onDismiss = { showCountdown = false })
}

@Composable
fun OverviewContent(
    state: OverviewUiState,
    dismissedSuggestions: Set<Set<String>>,
    actions: OverviewActions,
    feedback: EditFeedback?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val statusCard = remember(state.status) { OverviewLogic.statusCard(state.status) }
    val attention = remember(state, dismissedSuggestions) {
        OverviewLogic.attentionCards(state, BuildConfig.VERSION_NAME, dismissedSuggestions)
    }
    val showsCounts = OverviewLogic.showsCounts(state.status)
    val firstRun = OverviewLogic.isFirstRun(state.status, state.config)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
    ) {
        item(key = "status", contentType = "status") {
            StatusCard(
                spec = statusCard,
                onAction = actions.onStatusAction,
                onLongPress = actions.onStatusLongPress,
                modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
            )
        }
        if (showsCounts) {
            item(key = "counts", contentType = "counts") {
                CountsCard(
                    restricted = state.config.scope.size,
                    filterCount = OverviewLogic.filterCount(state.status),
                    mostActive = state.mostActive,
                    onOpenApps = actions.onOpenApps,
                    onOpenApp = actions.onOpenApp,
                )
            }
        }
        if (firstRun) {
            item(key = "first_run", contentType = "first_run") {
                FirstRunCard(onStart = actions.onOpenApps)
            }
        }
        item(key = "quick_header", contentType = "header") {
            SectionHeader(title = stringResource(R.string.overview_quick_actions), modifier = Modifier.semantics { heading() })
        }
        item(key = "quick_actions", contentType = "quick_actions") {
            QuickActions(actions)
        }
        if (attention.isNotEmpty()) {
            item(key = "attention_header", contentType = "header") {
                SectionHeader(title = stringResource(R.string.overview_attention), modifier = Modifier.semantics { heading() })
            }
            items(attention, key = { it.key }, contentType = { it::class.simpleName }) { card ->
                AttentionItem(card, state.config, actions, feedback)
            }
        }
        item(key = "bottom_space", contentType = "spacer") { Spacer(Modifier.size(16.dp)) }
    }
}

@Composable
private fun StatusCard(
    spec: StatusCardSpec,
    onAction: (StatusAction) -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (spec) {
        StatusCardSpec.Loading -> Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            SkeletonRow(loadingDescription = stringResource(R.string.overview_loading))
        }
        is StatusCardSpec.Shown -> StatusBanner(
            title = spec.title.asString(),
            body = spec.body.map { it.asString() }.joinToString("\n"),
            variant = spec.variant,
            icon = painterResource(spec.icon),
            actionLabel = spec.action?.let { stringResource(it.label) },
            onAction = spec.action?.let { action -> { onAction(action) } },
            // Hidden gesture kept from the legacy home toolbar
            modifier = modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { onLongPress() }) },
        )
    }
}

@Composable
private fun CountsCard(
    restricted: Int,
    filterCount: Int?,
    mostActive: MostActiveApp?,
    onOpenApps: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { NumberFormat.getIntegerInstance(locale) }
    val itemColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        val openAppsLabel = stringResource(R.string.overview_open_apps)
        ListItem(
            trailingContent = { Text(format.format(restricted), style = MaterialTheme.typography.titleMedium) },
            colors = itemColors,
            modifier = Modifier.clickableRow(openAppsLabel, onOpenApps),
        ) { Text(stringResource(R.string.overview_count_restricted)) }
        if (filterCount != null) {
            HorizontalDivider()
            ListItem(
                trailingContent = { Text(format.format(filterCount), style = MaterialTheme.typography.titleMedium) },
                colors = itemColors,
            ) { Text(stringResource(R.string.overview_count_filtered)) }
        }
        if (mostActive != null) {
            HorizontalDivider()
            val openLabel = stringResource(R.string.overview_open_app, mostActive.label)
            ListItem(
                supportingContent = {
                    Text(
                        pluralStringResource(
                            R.plurals.overview_count_most_active_queries,
                            mostActive.count,
                            format.format(mostActive.count),
                        ),
                    )
                },
                trailingContent = {
                    Icon(painterResource(R.drawable.ic_chevron_right_24), contentDescription = null)
                },
                colors = itemColors,
                modifier = Modifier.clickableRow(openLabel) { onOpenApp(mostActive.packageName) },
            ) { Text(stringResource(R.string.overview_count_most_active, mostActive.label)) }
        }
    }
}

@Composable
private fun FirstRunCard(onStart: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                painterResource(HmaIcons.Restrict),
                contentDescription = null,
                modifier = Modifier.size(HmaDimens.EmptyStateIconSize),
            )
            Text(
                stringResource(R.string.overview_first_run_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.overview_first_run_body), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onStart, enabled = !LocalReadOnly.current, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.overview_first_run_action))
            }
        }
    }
}

@Composable
private fun QuickActions(actions: OverviewActions) {
    val enabled = !LocalReadOnly.current
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        QuickAction(HmaIcons.Restrict, stringResource(R.string.overview_quick_restrict), enabled, actions.onOpenApps)
        QuickAction(R.drawable.baseline_add_24, stringResource(R.string.overview_quick_new_list), enabled, actions.onNewList)
        QuickAction(HmaIcons.Profile, stringResource(R.string.overview_quick_new_profile), enabled, actions.onNewProfile)
    }
}

@Composable
private fun QuickAction(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, enabled = enabled, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(label)
    }
}

@Composable
private fun AttentionItem(card: AttentionCard, config: JsonConfig, actions: OverviewActions, feedback: EditFeedback?) {
    val readOnly = LocalReadOnly.current
    when (card) {
        is AttentionCard.Conflict -> AttentionCardView(
            icon = R.drawable.ic_warning_24,
            title = stringResource(R.string.overview_attention_conflict_title, card.module.label),
            body = stringResource(R.string.overview_attention_conflict_body),
            actionLabel = stringResource(R.string.home_migrate_data),
            onAction = { actions.onMigrate(card.module) },
        )
        is AttentionCard.UpdateAvailable -> AttentionCardView(
            icon = R.drawable.outline_info_24,
            title = stringResource(R.string.overview_attention_update_title, card.versionName),
            body = stringResource(R.string.overview_attention_update_body, card.currentVersionName),
            actionLabel = stringResource(R.string.overview_attention_view),
            onAction = actions.onViewUpdate,
        )
        is AttentionCard.UninstalledApps -> {
            val count = card.packageNames.size
            AttentionCardView(
                icon = R.drawable.outline_delete_24,
                title = pluralStringResource(R.plurals.overview_attention_uninstalled_title, count, count),
                body = pluralStringResource(R.plurals.overview_attention_uninstalled_body, count),
                actionLabel = stringResource(R.string.overview_attention_clean_up),
                actionEnabled = !readOnly,
                onAction = { actions.onCleanUp(card.packageNames) },
            )
        }
        is AttentionCard.ProfileOutOfSync -> AttentionCardView(
            icon = HmaIcons.Profile,
            title = pluralStringResource(
                R.plurals.overview_attention_out_of_sync_title,
                card.appCount,
                card.appCount,
                card.profileName,
            ),
            body = stringResource(R.string.overview_attention_out_of_sync_body),
            actionLabel = stringResource(R.string.overview_attention_open_profile),
            onAction = { actions.onOpenProfile(card.profileName) },
        )
        is AttentionCard.IdenticalSetups -> if (feedback != null) {
            ProfileSuggestionCard(group = card.group, config = config, feedback = feedback)
        }
    }
}

@Composable
private fun AttentionCardView(
    icon: Int,
    title: String,
    body: String,
    actionLabel: String,
    onAction: () -> Unit,
    actionEnabled: Boolean = true,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onAction, enabled = actionEnabled) { Text(actionLabel) }
            }
        }
    }
}

private fun Modifier.clickableRow(label: String, onClick: () -> Unit): Modifier =
    clickable(onClickLabel = label, role = Role.Button, onClick = onClick)

// region Dialogs

private val RequiredDialog = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)

/** Legacy first-start question; must be answered (not cancelable). */
@Composable
private fun InternetConsentDialog(onAnswer: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = RequiredDialog,
        title = { Text(stringResource(R.string.settings_enable_internet)) },
        text = { Text(stringResource(R.string.settings_enable_internet_summary)) },
        confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(stringResource(R.string.yes)) } },
        dismissButton = { TextButton(onClick = { onAnswer(false) }) { Text(stringResource(R.string.no)) } },
    )
}

/** Legacy update dialog (not cancelable; both buttons close it). */
@Composable
private fun UpdateDialog(versionName: String, content: String, onUpdate: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        properties = RequiredDialog,
        title = { Text(stringResource(R.string.home_new_update, versionName)) },
        text = { Text(content, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onUpdate) { Text(stringResource(R.string.home_update, versionName)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) } },
    )
}

@Composable
internal fun MigrateConfirmDialog(onMigrate: () -> Unit, onUninstallOnly: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_migrate_data)) },
        text = {
            Text(
                stringResource(R.string.sick_mode_notice) + "\n\n" + stringResource(R.string.home_migrate_data_summary),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { TextButton(onClick = onMigrate) { Text(stringResource(R.string.yes)) } },
        dismissButton = {
            Row {
                TextButton(onClick = onUninstallOnly) { Text(stringResource(R.string.home_migrate_uninstall_only)) }
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            }
        },
    )
}

@Composable
internal fun MessageDialog(title: String, message: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message, modifier = Modifier.verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

/** Legacy toolbar easter egg: a 3 s countdown, then the platform's "final countdown". */
@Composable
private fun FinalCountdownDialog(onDismiss: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismiss)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_name)) },
        text = {
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { context ->
                    Chronometer(context).apply {
                        base = SystemClock.elapsedRealtime() + 3000
                        textSize = 24f
                        gravity = Gravity.CENTER
                        typeface = Typeface.SERIF
                        isCountDown = true
                        setOnChronometerTickListener { chronometer ->
                            if (SystemClock.elapsedRealtime() >= chronometer.base) {
                                chronometer.stop()
                                dismiss()
                                chronometer.isTheFinalCountDown
                            }
                        }
                        start()
                    }
                },
                onRelease = { it.stop() },
            )
        },
        confirmButton = {},
    )
}

// endregion

@HmaPreviews
@Composable
private fun OverviewActivePreview() {
    HmaTheme {
        Surface {
            OverviewContent(
                state = OverviewUiState(
                    status = ServiceStatus.Active(
                        serviceVersion = 123,
                        serviceVersionName = "1.2.3",
                        filterCount = 1284,
                        restrictedCount = 6,
                        hooksLoading = false,
                    ),
                    config = JsonConfig(),
                    mostActive = MostActiveApp("com.example.bank", "Bank", 312),
                    uninstalled = listOf("com.example.gone", "com.example.old"),
                ),
                dismissedSuggestions = emptySet(),
                actions = OverviewActions(),
                feedback = null,
                contentPadding = PaddingValues(),
            )
        }
    }
}

@HmaPreviews
@Composable
private fun OverviewNotRunningPreview() {
    HmaTheme {
        Surface {
            OverviewContent(
                state = OverviewUiState(status = ServiceStatus.NotRunning),
                dismissedSuggestions = emptySet(),
                actions = OverviewActions(),
                feedback = null,
                contentPadding = PaddingValues(),
            )
        }
    }
}
