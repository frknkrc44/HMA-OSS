package org.frknkrc44.hma_oss.ui.redesign.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** @param modules null while the installed conflicting modules are being loaded */
data class FixIssueUiState(val modules: List<ConflictingModule>? = null)

/** Modal dialogs of the Fix issues screen; at most one at a time. */
sealed interface FixIssueDialog {
    /** "Migrate data" question: migrate and uninstall, uninstall only, or cancel. */
    data class MigrateConfirm(val module: ConflictingModule) : FixIssueDialog

    data class MigrateResult(val success: Boolean) : FixIssueDialog
}

/**
 * Fix issues: lists the installed HMA/HMAL builds that make the module run without hooks and
 * migrates their data and/or uninstalls them (legacy `FixIssueFragment` + `FixIssueAdapter`).
 * Service calls run on [ioDispatcher].
 */
class FixIssueViewModel(
    private val source: ConflictingModuleSource = ServiceOverviewSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(FixIssueUiState())
    val uiState: StateFlow<FixIssueUiState> = _uiState.asStateFlow()

    private val _dialog = MutableStateFlow<FixIssueDialog?>(null)
    val dialog: StateFlow<FixIssueDialog?> = _dialog.asStateFlow()

    private val _uninstallRequests = Channel<String>(Channel.BUFFERED)

    /** Packages to hand to the system uninstaller. */
    val uninstallRequests: Flow<String> = _uninstallRequests.receiveAsFlow()

    /** Reloads the list; called on every start so modules uninstalled meanwhile disappear. */
    fun refresh() {
        viewModelScope.launch {
            val modules = withContext(ioDispatcher) {
                runCatching { source.installedConflictingModules() }.getOrDefault(emptyList())
            }
            _uiState.value = FixIssueUiState(modules)
        }
    }

    fun requestMigration(module: ConflictingModule) {
        if (_dialog.value == null) _dialog.value = FixIssueDialog.MigrateConfirm(module)
    }

    /** Legacy `FixIssueAdapter.migrateOrUninstallOnly`: the uninstall is requested only if migrating worked. */
    fun migrate(module: ConflictingModule, migrateData: Boolean) {
        _dialog.value = null
        viewModelScope.launch {
            if (migrateData && !withContext(ioDispatcher) { source.migrateData(module.packageName) }) {
                _dialog.value = FixIssueDialog.MigrateResult(success = false)
                return@launch
            }
            _uninstallRequests.send(module.packageName)
            _dialog.value = FixIssueDialog.MigrateResult(success = true)
        }
    }

    fun dismissDialog() {
        _dialog.value = null
    }
}
