package org.frknkrc44.hma_oss.ui.redesign.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.compose.components.ReviewSheet
import org.frknkrc44.hma_oss.ui.compose.components.SectionHeader
import org.frknkrc44.hma_oss.ui.compose.components.SettingRow
import org.frknkrc44.hma_oss.ui.compose.components.SettingRowTrailing
import org.frknkrc44.hma_oss.ui.compose.theme.HmaDimens
import org.frknkrc44.hma_oss.ui.compose.theme.HmaIcons
import org.frknkrc44.hma_oss.ui.compose.theme.hmaColors
import org.frknkrc44.hma_oss.ui.redesign.shell.HmaScreen
import org.frknkrc44.hma_oss.ui.redesign.shell.LocalReadOnly
import org.frknkrc44.hma_oss.ui.redesign.shell.collectServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.rememberEditFeedback
import org.frknkrc44.hma_oss.ui.redesign.shell.showError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BACKUP_MIME_TYPES = arrayOf("application/json", "text/plain", "application/octet-stream")

@Composable
fun BackupRestoreRoute(viewModel: BackupRestoreViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val feedback = rememberEditFeedback(snackbarHostState)
    val resources = LocalResources.current
    val restoredMessage = stringResource(R.string.backup_v2_restored)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is BackupEvent.Message -> snackbarHostState.showSnackbar(resources.getString(event.resId))
                is BackupEvent.Error -> snackbarHostState.showError(event.error, resources)
                // Launched so later events are not held back while the Undo snackbar is visible
                is BackupEvent.Restored -> launch {
                    feedback.show(EditResult.Success(Unit), restoredMessage) { viewModel.undoRestore(event.snapshot) }
                }
            }
        }
    }

    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.export(uri)
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.open(uri)
    }

    HmaScreen(
        title = stringResource(R.string.shell_title_backup_restore),
        onBack = onBack,
        snackbarHostState = snackbarHostState,
    ) { padding ->
        BackupRestoreContent(
            state = state,
            padding = padding,
            viewModel = viewModel,
            onBackUp = {
                val date = SimpleDateFormat("yyyy-MM-dd_HH.mm.ss", Locale.getDefault()).format(Date())
                createDocument.launch("HMA-OSS_config_$date.json")
            },
            onRestore = { openDocument.launch(BACKUP_MIME_TYPES) },
        )
    }

    state.restore?.let { preview -> RestorePreviewSheet(preview, viewModel) }
    state.chooser?.let { chooser ->
        MultiChoiceDialog(
            title = categoryTitle(chooser.category),
            options = chooser.options,
            initial = chooser.selected,
            onConfirm = viewModel::applyChooser,
            onDismissRequest = viewModel::closeChooser,
            showSelectAll = true,
        )
    }
    state.importFailure?.let { trace -> ImportFailedDialog(trace, viewModel::dismissImportFailure) }
    state.tooOld?.let { tooOld -> BackupTooOldDialog(tooOld, viewModel::dismissTooOld) }
    if (state.working) ProgressDialog(stringResource(R.string.settings_v2_working))
}

@Composable
private fun BackupRestoreContent(
    state: BackupUiState,
    padding: PaddingValues,
    viewModel: BackupRestoreViewModel,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
) {
    val readOnly = LocalReadOnly.current
    // Without the service the config isn't loaded, so a backup would be empty
    val status = collectServiceStatus()
    val configLoaded = status != ServiceStatus.Loading && status != ServiceStatus.NotRunning
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(padding),
    ) {
        SectionHeader(stringResource(R.string.backup_v2_backup_title))
        BodyText(stringResource(R.string.backup_v2_backup_body))
        BackupCategory.entries.forEach { category ->
            CategoryRow(
                category = category,
                selected = state.selection[category].size,
                total = state.totals[category] ?: 0,
                onChoose = { viewModel.openChooser(category, forRestore = false) },
            )
        }
        SettingRow(
            title = stringResource(R.string.backup_v2_category_settings),
            summary = stringResource(R.string.backup_v2_category_settings_summary),
            icon = painterResource(R.drawable.outline_settings_24),
            trailing = SettingRowTrailing.Switch(state.includeSettings, viewModel::setIncludeSettings),
        )
        SettingRow(
            title = stringResource(R.string.backup_v2_trim),
            summary = stringResource(R.string.backup_v2_trim_summary),
            icon = painterResource(R.drawable.outline_delete_24),
            trailing = SettingRowTrailing.Switch(state.trimUninstalled, viewModel::setTrimUninstalled),
        )
        Button(
            onClick = onBackUp,
            enabled = configLoaded && !state.working,
            modifier = Modifier
                .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)
                .heightIn(min = HmaDimens.MinTouchTarget),
        ) { Text(stringResource(R.string.backup_v2_backup_action)) }

        SectionHeader(stringResource(R.string.backup_v2_restore_title), modifier = Modifier.padding(top = 16.dp))
        BodyText(stringResource(R.string.backup_v2_restore_body))
        Button(
            onClick = onRestore,
            enabled = !readOnly && !state.working,
            modifier = Modifier
                .padding(horizontal = HmaDimens.ScreenPadding, vertical = 8.dp)
                .heightIn(min = HmaDimens.MinTouchTarget),
        ) { Text(stringResource(R.string.backup_v2_restore_action)) }
    }
}

@Composable
private fun BodyText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = HmaDimens.ScreenPadding, vertical = 4.dp),
    )
}

@Composable
private fun categoryTitle(category: BackupCategory) = stringResource(
    when (category) {
        BackupCategory.APPS -> R.string.backup_v2_category_apps
        BackupCategory.LISTS -> R.string.backup_v2_category_lists
        BackupCategory.SETTING_OVERRIDES -> R.string.backup_v2_category_setting_overrides
        BackupCategory.PROFILES -> R.string.backup_v2_category_profiles
    },
)

private fun categoryIcon(category: BackupCategory) = when (category) {
    BackupCategory.APPS -> R.drawable.outline_android_24
    BackupCategory.LISTS -> HmaIcons.Lists
    BackupCategory.SETTING_OVERRIDES -> HmaIcons.SharedSettingOverrides
    BackupCategory.PROFILES -> HmaIcons.Profile
}

@Composable
private fun CategoryRow(category: BackupCategory, selected: Int, total: Int, onChoose: () -> Unit) {
    val title = categoryTitle(category)
    SettingRow(
        title = title,
        summary = pluralStringResource(R.plurals.backup_v2_selected_of, total, selected, total),
        icon = painterResource(categoryIcon(category)),
        trailing = SettingRowTrailing.Chevron,
        enabled = total > 0,
        onClickLabel = stringResource(R.string.backup_v2_choose_description, title),
        onClick = onChoose,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestorePreviewSheet(preview: RestorePreview, viewModel: BackupRestoreViewModel) {
    val summary = preview.summary
    val separator = stringResource(R.string.backup_v2_summary_separator)
    val counts = listOf(
        pluralStringResource(R.plurals.backup_v2_count_apps, summary.apps, summary.apps),
        pluralStringResource(R.plurals.backup_v2_count_lists, summary.lists, summary.lists),
        pluralStringResource(R.plurals.backup_v2_count_setting_overrides, summary.settingOverrides, summary.settingOverrides),
        pluralStringResource(R.plurals.backup_v2_count_profiles, summary.profiles, summary.profiles),
    ).joinToString(separator)
    val notInstalled = summary.notInstalled?.takeIf { it > 0 }?.let {
        pluralStringResource(R.plurals.backup_v2_count_not_installed, it, it)
    }

    ReviewSheet<Unit>(
        title = stringResource(R.string.backup_v2_preview_title),
        summary = listOfNotNull(counts, notInstalled).joinToString("\n"),
        confirmLabel = stringResource(R.string.backup_v2_restore_confirm),
        dismissLabel = stringResource(android.R.string.cancel),
        onConfirm = viewModel::restore,
        onDismissRequest = viewModel::cancelRestore,
    ) {
        preview.newer?.let { newer ->
            Text(
                stringResource(R.string.backup_v2_newer_warning, newer.backupVersion, newer.appVersion),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.hmaColors.warning,
            )
        }
        BackupCategory.entries.filter { summary.count(it) > 0 }.forEach { category ->
            RestoreCategory(
                category = category,
                selected = preview.selection[category].size,
                total = summary.count(category),
                overwrite = preview.options.overwrites(category),
                onChoose = { viewModel.openChooser(category, forRestore = true) },
                onOverwriteChange = { viewModel.setRestoreOverwrite(category, it) },
            )
        }
        Text(
            stringResource(R.string.backup_v2_mode_replace_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SheetSwitch(
            title = stringResource(R.string.backup_v2_restore_settings),
            summary = stringResource(
                if (summary.hasSettings) R.string.backup_v2_restore_settings_summary else R.string.backup_v2_category_settings_missing,
            ),
            checked = preview.options.includeSettings,
            enabled = summary.hasSettings,
            onCheckedChange = viewModel::setRestoreSettings,
        )
        SheetSwitch(
            title = stringResource(R.string.backup_v2_trim),
            summary = stringResource(R.string.backup_v2_trim_summary),
            checked = preview.trimUninstalled,
            enabled = true,
            onCheckedChange = viewModel::setRestoreTrim,
        )
    }
}

@Composable
private fun SheetSwitch(title: String, summary: String, checked: Boolean, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SettingRow(
        title = title,
        summary = summary,
        enabled = enabled,
        trailing = SettingRowTrailing.Switch(checked, onCheckedChange),
    )
}

@Composable
private fun RestoreCategory(
    category: BackupCategory,
    selected: Int,
    total: Int,
    overwrite: Boolean,
    onChoose: () -> Unit,
    onOverwriteChange: (Boolean) -> Unit,
) {
    val title = categoryTitle(category)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                Text(
                    pluralStringResource(R.plurals.backup_v2_selected_of, total, selected, total),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val chooseDescription = stringResource(R.string.backup_v2_choose_description, title)
            OutlinedButton(onClick = onChoose, modifier = Modifier.semantics { contentDescription = chooseDescription }) {
                Text(stringResource(R.string.backup_v2_choose))
            }
        }
        val modeDescription = stringResource(R.string.backup_v2_mode_description, title)
        SingleChoiceSegmentedButtonRow(
            Modifier
                .fillMaxWidth()
                .semantics { contentDescription = modeDescription },
        ) {
            SegmentedButton(
                selected = overwrite,
                onClick = { onOverwriteChange(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) { Text(stringResource(R.string.backup_v2_mode_replace)) }
            SegmentedButton(
                selected = !overwrite,
                onClick = { onOverwriteChange(false) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) { Text(stringResource(R.string.backup_v2_mode_add)) }
        }
    }
}

/** Restoring a backup older than `MIN_BACKUP_VERSION` is refused, like upstream did. */
@Composable
private fun BackupTooOldDialog(tooOld: BackupCompatibility.TooOld, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_v2_too_old_title)) },
        text = { Text(stringResource(R.string.backup_v2_too_old_body, tooOld.backupVersion, tooOld.minVersion)) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
    )
}

/** Legacy failure dialog: damaged file message, with the stack trace on request. */
@Composable
private fun ImportFailedDialog(trace: String, onDismiss: () -> Unit) {
    var showTrace by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_import_failed)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.home_import_file_damaged))
                if (showTrace) {
                    Text(
                        trace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.ok)) } },
        dismissButton = if (showTrace) {
            null
        } else {
            { TextButton(onClick = { showTrace = true }) { Text(stringResource(R.string.show_crash_log)) } }
        },
    )
}
