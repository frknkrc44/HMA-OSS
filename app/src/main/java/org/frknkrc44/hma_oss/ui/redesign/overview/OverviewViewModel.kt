package org.frknkrc44.hma_oss.ui.redesign.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_OFF
import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_ON
import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_UNKNOWN
import icu.nullptr.hidemyapplist.common.FilterHolder
import icu.nullptr.hidemyapplist.data.UpdateInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/** Modal dialogs of the Overview; at most one at a time. */
sealed interface OverviewDialog {
    /** Legacy first-start question; can only be answered, not dismissed. */
    data object InternetConsent : OverviewDialog

    /** Legacy update dialog; dismissing it skips it for the rest of the process. */
    data class Update(val info: UpdateInfo) : OverviewDialog

    /** Legacy "Migrate data" question for an installed HMA/HMAL build. */
    data class MigrateConfirm(val module: ConflictingModule) : OverviewDialog

    data class MigrateResult(val success: Boolean) : OverviewDialog
}

sealed interface OverviewEvent {
    /** A config edit to report with the Undo snackbar. */
    data class Edit(val result: EditResult<*>, val message: UiText) : OverviewEvent

    /** Ask the system to uninstall [packageName] (legacy migrate flow). */
    data class Uninstall(val packageName: String) : OverviewEvent
}

/**
 * State of the Overview: service status, counts, attention data and the legacy startup dialogs
 * (internet consent, update). Service calls run on [ioDispatcher].
 */
class OverviewViewModel(
    private val source: OverviewSource = ServiceOverviewSource,
    private val prefs: OverviewPrefs = AppOverviewPrefs,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val topFiltered = MutableStateFlow<Pair<String, Int>?>(null)
    private val conflicting = MutableStateFlow<List<ConflictingModule>>(emptyList())
    private val updateAllowed = MutableStateFlow(false)

    private val _dialog = MutableStateFlow<OverviewDialog?>(null)
    val dialog: StateFlow<OverviewDialog?> = _dialog.asStateFlow()

    private val _events = Channel<OverviewEvent>(Channel.BUFFERED)
    val events: Flow<OverviewEvent> = _events.receiveAsFlow()

    private val mostActive: Flow<MostActiveApp?> =
        // Labels need the package cache: assume it is loading until the helper reports otherwise
        combine(topFiltered, source.packagesRefreshing.onStart { emit(true) }) { top, refreshing ->
            top?.let { (pkg, count) -> MostActiveApp(pkg, if (refreshing) pkg else source.appLabel(pkg), count) }
        }.flowOn(ioDispatcher)

    private val update: Flow<UpdateInfo?> = combine(source.latestUpdate, updateAllowed) { info, allowed ->
        if (allowed) OverviewLogic.newerUpdate(info, prefs.appVersionName) else null
    }

    val uiState: StateFlow<OverviewUiState> = combine(
        combine(source.status, source.config, source.uninstalledRestricted.onStart { emit(null) }) { status, config, uninstalled ->
            OverviewUiState(status = status, config = config, uninstalled = uninstalled.orEmpty())
        },
        mostActive,
        conflicting,
        update,
    ) { base, active, modules, newer ->
        base.copy(mostActive = active, conflicting = modules, update = newer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OverviewUiState())

    init {
        viewModelScope.launch {
            source.status
                .map { it.isServiceUp() }
                .distinctUntilChanged()
                .collect { up -> if (up) loadServiceData() else clearServiceData() }
        }
        viewModelScope.launch {
            source.latestUpdate.collect { maybeShowUpdateDialog() }
        }
    }

    private fun ServiceStatus.isServiceUp() = this != ServiceStatus.Loading && this != ServiceStatus.NotRunning

    /** Called on every Fragment start, like the legacy home screen's `onStart`. */
    fun onStart() {
        source.refreshStatus()
        if (source.status.value.isServiceUp()) loadServiceData()
        loadDialogs()
    }

    private fun loadServiceData() {
        viewModelScope.launch(ioDispatcher) {
            val holder = source.detailedFilterStats()?.let { json -> runCatching { FilterHolder.parse(json) }.getOrNull() }
            topFiltered.value = holder?.let(OverviewLogic::mostActive)
            conflicting.value = runCatching { source.installedConflictingModules() }.getOrDefault(emptyList())
        }
    }

    private fun clearServiceData() {
        topFiltered.value = null
        conflicting.value = emptyList()
    }

    // region Startup dialogs (same conditions as the legacy HomeFragment.loadDialogs)

    private fun loadDialogs() {
        if (prefs.enableInternet == ENABLE_INTERNET_UNKNOWN) {
            if (_dialog.value == null) _dialog.value = OverviewDialog.InternetConsent
            return
        }
        loadUpdate()
    }

    fun answerInternetConsent(enable: Boolean) {
        prefs.enableInternet = if (enable) ENABLE_INTERNET_ON else ENABLE_INTERNET_OFF
        if (_dialog.value == OverviewDialog.InternetConsent) _dialog.value = null
        if (enable) loadUpdate()
    }

    private fun loadUpdate() {
        val allowed = prefs.enableInternet == ENABLE_INTERNET_ON && !prefs.disableUpdate && !prefs.isTestBuild
        updateAllowed.value = allowed
        if (!allowed) return
        source.checkForUpdate()
        maybeShowUpdateDialog()
    }

    private fun maybeShowUpdateDialog() {
        if (!updateAllowed.value || prefs.updateDialogSkipped || _dialog.value != null) return
        val info = OverviewLogic.newerUpdate(source.latestUpdate.value, prefs.appVersionName) ?: return
        _dialog.value = OverviewDialog.Update(info)
    }

    /** Re-opens the update details from the attention card. */
    fun showUpdate() {
        val info = OverviewLogic.newerUpdate(source.latestUpdate.value, prefs.appVersionName) ?: return
        if (_dialog.value == null) _dialog.value = OverviewDialog.Update(info)
    }

    /** Closes the current dialog; closing the update dialog skips it for this process. */
    fun dismissDialog() {
        when (_dialog.value) {
            // Required answer: only [answerInternetConsent] closes it
            OverviewDialog.InternetConsent -> return
            is OverviewDialog.Update -> {
                prefs.updateDialogSkipped = true
                _dialog.value = null
            }
            else -> {
                _dialog.value = null
                maybeShowUpdateDialog()
            }
        }
    }

    // endregion

    // region Attention actions

    fun cleanUpUninstalled(packageNames: List<String>) {
        if (packageNames.isEmpty()) return
        viewModelScope.launch {
            val result = withContext(ioDispatcher) { source.unrestrict(packageNames) }
            val count = result.getOrNull()?.changed?.size ?: packageNames.size
            _events.send(OverviewEvent.Edit(result, UiText.Plural(R.plurals.overview_cleanup_done, count, listOf(count))))
        }
    }

    fun requestMigration(module: ConflictingModule) {
        if (_dialog.value == null) _dialog.value = OverviewDialog.MigrateConfirm(module)
    }

    /** Legacy `FixIssueAdapter.migrateOrUninstallOnly`. */
    fun migrate(module: ConflictingModule, migrateData: Boolean) {
        _dialog.value = null
        viewModelScope.launch {
            if (migrateData && !withContext(ioDispatcher) { source.migrateData(module.packageName) }) {
                _dialog.value = OverviewDialog.MigrateResult(success = false)
                return@launch
            }
            _events.send(OverviewEvent.Uninstall(module.packageName))
            _dialog.value = OverviewDialog.MigrateResult(success = true)
        }
    }

    // endregion
}
