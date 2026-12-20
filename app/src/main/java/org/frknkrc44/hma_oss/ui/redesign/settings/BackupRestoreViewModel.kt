package org.frknkrc44.hma_oss.ui.redesign.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.MyApp.Companion.hmaApp
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.service.ConfigManager
import icu.nullptr.hidemyapplist.util.PackageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.StatusRepository
import kotlin.coroutines.resume

/** A backup file that was read and waits for confirmation. */
data class RestorePreview(
    val summary: BackupSummary,
    val selection: BackupSelection,
    val options: RestoreOptions,
    val trimUninstalled: Boolean = false,
    /** Set when the backup was made by a newer app version. */
    val newer: BackupCompatibility.Newer? = null,
)

/** Item picker of one category, for the backup ([forRestore] false) or the restore preview. */
data class CategoryChooser(
    val category: BackupCategory,
    val forRestore: Boolean,
    val options: List<ChoiceOption<String>>,
    val selected: Set<String>,
)

data class BackupUiState(
    val totals: Map<BackupCategory, Int> = emptyMap(),
    val selection: BackupSelection = BackupSelection(emptyMap()),
    val includeSettings: Boolean = true,
    val trimUninstalled: Boolean = false,
    val restore: RestorePreview? = null,
    val chooser: CategoryChooser? = null,
    val working: Boolean = false,
    /** Stack trace of the last failed import, shown on request. */
    val importFailure: String? = null,
    /** The opened backup is older than `MIN_BACKUP_VERSION` and was refused. */
    val tooOld: BackupCompatibility.TooOld? = null,
)

sealed interface BackupEvent {
    data class Message(val resId: Int) : BackupEvent
    data class Error(val error: ConfigError) : BackupEvent

    /** The restore was applied; [snapshot] is the config before it, for Undo. */
    data class Restored(val snapshot: String) : BackupEvent
}

/**
 * Backup & restore: reads the current config, writes backups through SAF and applies
 * restores through `ConfigManager.importConfig` like the legacy screen, with Undo.
 * JSON transformations live in [BackupTransformer].
 */
class BackupRestoreViewModel : ViewModel() {

    private val _state = MutableStateFlow(BackupUiState())
    val state: StateFlow<BackupUiState> = _state.asStateFlow()

    private val _events = Channel<BackupEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var backup: JsonConfig? = null

    /** The user picked backup items by hand; later config changes keep their selection. */
    private var selectionCustomized = false

    init {
        viewModelScope.launch(Dispatchers.IO) { ConfigRepository.instance.refresh() }
        viewModelScope.launch {
            ConfigRepository.instance.config.collect { current ->
                _state.update {
                    it.copy(
                        totals = BackupCategory.entries.associateWith { c -> BackupTransformer.keysOf(current, c).size },
                        selection = if (selectionCustomized) it.selection else BackupSelection.all(current),
                    )
                }
            }
        }
    }

    private val isReadOnly get() = StatusRepository.instance.isReadOnly.value

    private fun send(event: BackupEvent) {
        _events.trySend(event)
    }

    private fun working(block: suspend () -> Unit) {
        if (_state.value.working) return
        _state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(working = false) }
            }
        }
    }

    // region Backup

    fun setIncludeSettings(value: Boolean) = _state.update { it.copy(includeSettings = value) }

    fun setTrimUninstalled(value: Boolean) = _state.update { it.copy(trimUninstalled = value) }

    fun export(uri: Uri) = working {
        val state = _state.value
        var message = R.string.backup_v2_saved
        val saved = withContext(Dispatchers.IO) {
            val installed = if (state.trimUninstalled) refreshInstalledApps() else null
            if (state.trimUninstalled && installed == null) message = R.string.backup_v2_kept_uninstalled
            val json = BackupTransformer.createBackup(
                current = ConfigManager.getRawConfig(deepCopy = true),
                selection = state.selection,
                includeSettings = state.includeSettings,
                isInstalled = installed?.let { set -> { it in set } },
            ).toString()
            runCatching {
                val output = hmaApp.contentResolver.openOutputStream(uri, "wt") ?: return@runCatching false
                output.use { it.write(json.toByteArray()) }
                true
            }.getOrDefault(false)
        }
        send(BackupEvent.Message(if (saved) message else R.string.home_export_failed))
    }

    // endregion

    // region Restore

    fun open(uri: Uri) = working {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val content = hmaApp.contentResolver.openInputStream(uri)!!.reader().use { it.readText() }
                BackupTransformer.parse(content)
            }
        }
        result.onSuccess { parsed ->
            val compatibility = BackupTransformer.compatibility(parsed)
            if (compatibility is BackupCompatibility.TooOld) {
                _state.update { it.copy(tooOld = compatibility) }
                return@working
            }
            backup = parsed
            val installed = withContext(Dispatchers.IO) { installedApps() }
            val summary = BackupTransformer.summarize(parsed, installed)
            _state.update {
                it.copy(
                    restore = RestorePreview(
                        summary = summary,
                        selection = BackupSelection.all(parsed),
                        options = RestoreOptions(includeSettings = summary.hasSettings),
                        newer = compatibility as? BackupCompatibility.Newer,
                    ),
                )
            }
        }.onFailure { cause ->
            cause.printStackTrace()
            _state.update { it.copy(importFailure = cause.stackTraceToString()) }
        }
    }

    fun dismissImportFailure() = _state.update { it.copy(importFailure = null) }

    fun dismissTooOld() = _state.update { it.copy(tooOld = null) }

    fun cancelRestore() {
        backup = null
        _state.update { it.copy(restore = null) }
    }

    private fun updatePreview(transform: (RestorePreview) -> RestorePreview) =
        _state.update { state -> state.copy(restore = state.restore?.let(transform)) }

    fun setRestoreOverwrite(category: BackupCategory, overwrite: Boolean) =
        updatePreview { it.copy(options = it.options.withOverwrite(category, overwrite)) }

    fun setRestoreSettings(value: Boolean) =
        updatePreview { it.copy(options = it.options.copy(includeSettings = value && it.summary.hasSettings)) }

    fun setRestoreTrim(value: Boolean) = updatePreview { it.copy(trimUninstalled = value) }

    fun restore() {
        val preview = _state.value.restore ?: return
        val source = backup ?: return
        // The sheet is gone after confirming, whatever the outcome
        backup = null
        _state.update { it.copy(restore = null) }
        if (isReadOnly) return send(BackupEvent.Error(ConfigError.ReadOnly))
        working {
            val snapshot = withContext(Dispatchers.IO) {
                val installed = if (preview.trimUninstalled) refreshInstalledApps() else null
                if (preview.trimUninstalled && installed == null) {
                    send(BackupEvent.Message(R.string.settings_v2_installed_apps_unavailable))
                    return@withContext null
                }
                val current = ConfigManager.getRawConfig(deepCopy = true)
                val result = BackupTransformer.prepareRestore(
                    current = current,
                    backup = source,
                    selection = preview.selection,
                    options = preview.options,
                    isInstalled = installed?.let { set -> { it in set } },
                )
                ConfigManager.importConfig(result.toString())
                ConfigRepository.instance.refresh()
                current.toString()
            } ?: return@working
            send(BackupEvent.Restored(snapshot))
        }
    }

    /** Puts back the config saved before the restore. */
    suspend fun undoRestore(snapshot: String): EditResult<Unit> {
        if (isReadOnly) return EditResult.Failure(ConfigError.ReadOnly)
        withContext(Dispatchers.IO) {
            ConfigManager.importConfig(snapshot)
            ConfigRepository.instance.refresh()
        }
        return EditResult.Success(Unit)
    }

    // endregion

    // region Item choosers

    fun openChooser(category: BackupCategory, forRestore: Boolean) {
        viewModelScope.launch {
            val state = _state.value
            val source = if (forRestore) backup else ConfigRepository.instance.config.value
            source ?: return@launch
            val selected = if (forRestore) state.restore?.selection?.get(category).orEmpty() else state.selection[category]
            val options = withContext(Dispatchers.IO) {
                BackupTransformer.keysOf(source, category).map { key ->
                    val label = if (category == BackupCategory.APPS) {
                        val appLabel = PackageHelper.loadAppLabel(key)
                        if (appLabel == key) key else "$appLabel ($key)"
                    } else {
                        key
                    }
                    ChoiceOption(key, label)
                }.sortedBy { it.label.lowercase() }
            }
            _state.update { it.copy(chooser = CategoryChooser(category, forRestore, options, selected)) }
        }
    }

    fun closeChooser() = _state.update { it.copy(chooser = null) }

    fun applyChooser(selected: Set<String>) {
        val chooser = _state.value.chooser ?: return
        _state.update { state ->
            if (chooser.forRestore) {
                state.copy(restore = state.restore?.let { it.copy(selection = it.selection.with(chooser.category, selected)) })
            } else {
                selectionCustomized = true
                state.copy(selection = state.selection.with(chooser.category, selected))
            }
        }
    }

    // endregion

    /** Installed apps from the current package cache; null when unknown. */
    private suspend fun installedApps(): Set<String>? =
        withTimeoutOrNull(INSTALLED_APPS_TIMEOUT_MS) { PackageHelper.appList.first() }
            ?.toHashSet()
            ?.takeIf { it.isNotEmpty() }

    /** Re-reads installed apps like the legacy trim did; null when they couldn't be read. */
    private suspend fun refreshInstalledApps(): Set<String>? {
        val error = suspendCancellableCoroutine { cont -> PackageHelper.invalidateCache { cont.resume(it) } }
        return if (error == null) installedApps() else null
    }

    private companion object {
        const val INSTALLED_APPS_TIMEOUT_MS = 10_000L
    }
}
