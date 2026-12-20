package org.frknkrc44.hma_oss.ui.redesign.apps

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.ui.redesign.appdetail.BulkSetupResult
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes

/** What a successful Apps tab edit did, for the Undo snackbar. */
sealed interface AppsMessage {
    data class Restricted(val count: Int) : AppsMessage

    data class Unrestricted(val count: Int) : AppsMessage

    /**
     * @param appCount apps that got at least one list or were newly restricted
     * @param skippedApps apps where some list was skipped because its type doesn't match the app's mode
     */
    data class ListsAdded(val appCount: Int, val listCount: Int, val skippedApps: Int) : AppsMessage

    data class ProfileApplied(val profileName: String, val count: Int) : AppsMessage

    /** @param skippedApps merged apps where some lists of the source were skipped because of mode */
    data class SetupCopied(val sourceLabel: String, val count: Int, val skippedApps: Int) : AppsMessage

    /** One setup applied to several apps from the bulk setup editor. */
    data class SetUpTogether(val count: Int, val skippedApps: Int) : AppsMessage
}

/** Result of an edit; [message] is null for failures. */
data class AppsEdit(val result: EditResult<*>, val message: AppsMessage?)

/**
 * @param rows all installed apps in display order, or null before the first load
 * @param visible rows after search and chips
 */
data class AppsUiState(
    val rows: List<AppRowUi>? = null,
    val visible: List<AppRowUi> = emptyList(),
    val query: AppsQuery = AppsQuery(),
    val sort: AppsSort = AppsSort(),
    val selection: Set<String> = emptySet(),
    val selectionInfo: SelectionInfo = SelectionInfo(),
    val restrictedCount: Int = 0,
    val refreshing: Boolean = false,
    val lists: List<ListChoice> = emptyList(),
    val profiles: List<ProfileChoice> = emptyList(),
    val empty: AppsEmpty? = null,
    val busy: Boolean = false,
    val selectionTipDismissed: Boolean = true,
    /** Restricted apps whose setup hides apps they need → how many. */
    val dependencyWarnings: Map<String, Int> = emptyMap(),
) {
    val loading: Boolean get() = rows == null || (rows.isEmpty() && refreshing)

    val inSelectionMode: Boolean get() = selection.isNotEmpty()

    /** Every app currently shown (after search and chips) is selected. */
    val allVisibleSelected: Boolean
        get() = visible.isNotEmpty() && visible.all { it.packageName in selection }

    /** "Long-press to select" tip: until dismissed or the user has selected something once. */
    val showSelectionTip: Boolean
        get() = !selectionTipDismissed && !inSelectionMode && visible.isNotEmpty()
}

class AppsViewModel(
    private val savedState: SavedStateHandle,
    private val source: AppsSource = DefaultAppsSource,
    private val prefs: AppsPrefs = PrefManagerAppsPrefs,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private data class Extras(
        val sort: AppsSort,
        val refreshing: Boolean,
        val busy: Boolean,
        val tipDismissed: Boolean,
        val dependencyWarnings: Map<String, Int>,
    )

    private val repository: ConfigRepository get() = source.repository
    private val locale = source.locale()

    private val query = MutableStateFlow(
        AppsFilter.restore(prefs.filterName, prefs.types).let { chips ->
            if (chips.migrated) {
                prefs.filterName = chips.filter.name
                prefs.types = chips.types
            }
            AppsQuery(text = savedState[KEY_QUERY] ?: "", filter = chips.filter, types = chips.types)
        },
    )
    private val sort = MutableStateFlow(AppsSort(prefs.sortMethod, prefs.reverseOrder))
    private val selection = MutableStateFlow(savedState.get<ArrayList<String>>(KEY_SELECTION)?.toSet().orEmpty())
    private val busy = MutableStateFlow(false)
    private val tipDismissed = MutableStateFlow(prefs.selectionTipDismissed)

    private val ordered: Flow<List<AppRowUi>> = combine(source.rows, sort) { rows, sort ->
        AppsLogic.order(rows, sort, locale, source::timeOf)
    }.flowOn(computeDispatcher)

    // Dependencies are scanned lazily; rows show without hints until they arrive
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dependencyWarnings: Flow<Map<String, Int>> = combine(
        source.rows,
        repository.config,
        source.dependencies,
    ) { rows, config, dependencies -> Triple(rows, config, dependencies) }
        .mapLatest { (rows, config, dependencies) ->
            AppsLogic.dependencyWarnings(
                config = config,
                dependencies = dependencies,
                rows = rows,
                presetMembers = { source.smartListMembers(it).orEmpty() },
                isSystem = source::isSystem,
            )
        }
        .distinctUntilChanged()
        .catch { emit(emptyMap()) }
        .onStart { emit(emptyMap()) }
        .flowOn(ioDispatcher)

    private val extras = combine(
        sort,
        source.isRefreshing.onStart { emit(false) },
        busy,
        tipDismissed,
        dependencyWarnings,
        ::Extras,
    )

    val state: StateFlow<AppsUiState> = combine(
        ordered,
        query,
        selection,
        repository.config,
        extras,
    ) { rows, query, selected, config, extras ->
        val installed = rows.mapTo(HashSet()) { it.packageName }
        val effective = selected.filterTo(LinkedHashSet()) { it in installed }
        val visible = AppsLogic.visibleRows(rows, query, locale, effective)
        AppsUiState(
            rows = rows,
            visible = visible,
            query = query,
            sort = extras.sort,
            selection = effective,
            selectionInfo = AppsLogic.selectionInfo(effective, config),
            restrictedCount = AppsLogic.restrictedCount(rows, query.types),
            refreshing = extras.refreshing,
            lists = AppsLogic.listChoices(config, locale),
            profiles = AppsLogic.profileChoices(config, locale),
            empty = AppsLogic.emptyKind(rows, visible, query),
            busy = extras.busy,
            selectionTipDismissed = extras.tipDismissed,
            dependencyWarnings = extras.dependencyWarnings,
        )
    }.flowOn(computeDispatcher).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppsUiState(query = query.value, sort = sort.value),
    )

    private val _events = Channel<AppsEdit>(Channel.BUFFERED)
    val events: Flow<AppsEdit> = _events.receiveAsFlow()

    // region Search, chips and sort

    fun setQueryText(text: String) {
        query.update { it.copy(text = text) }
        savedState[KEY_QUERY] = text
    }

    fun setFilter(filter: AppsFilter) {
        prefs.filterName = filter.name
        query.update { it.copy(filter = filter) }
    }

    /** Shown app types; at least one stays on (see [AppTypes]). */
    fun setTypes(types: AppTypes) {
        prefs.types = types
        query.update { it.copy(types = types) }
    }

    /** Search off, all statuses, user apps only. */
    fun clearFilters() {
        val cleared = AppsQuery()
        setQueryText(cleared.text)
        setFilter(cleared.filter)
        setTypes(cleared.types)
    }

    fun setSort(method: SortMethod, reverse: Boolean) {
        prefs.sortMethod = method
        prefs.reverseOrder = reverse
        sort.value = AppsSort(method, reverse)
    }

    fun refresh() = source.refresh()

    // endregion

    // region Selection

    private fun setSelection(next: Set<String>) {
        selection.value = next
        savedState[KEY_SELECTION] = ArrayList(next)
        // Selecting once shows the user found the feature; the tip has done its job
        if (next.isNotEmpty()) dismissSelectionTip()
    }

    fun dismissSelectionTip() {
        if (tipDismissed.value) return
        tipDismissed.value = true
        prefs.selectionTipDismissed = true
    }

    fun toggleSelection(packageName: String) {
        val current = selection.value
        setSelection(if (packageName in current) current - packageName else current + packageName)
    }

    fun selectAllVisible() = setSelection(selection.value + state.value.visible.map { it.packageName })

    /** Select all shown, or clear the selection when everything shown is already selected. */
    fun toggleSelectAllVisible() {
        if (state.value.allVisibleSelected) clearSelection() else selectAllVisible()
    }

    fun clearSelection() = setSelection(emptySet())

    /** Removes [packages] from the selection, e.g. risky apps the user chose to leave out. */
    fun deselect(packages: Set<String>) {
        if (packages.isNotEmpty()) setSelection(selection.value - packages)
    }

    // endregion

    // region Detail pane

    /**
     * App shown in the detail pane of the two-pane layout (wide windows); saved with the screen
     * state so it survives process death and returning to the tab.
     */
    val openedPackage: StateFlow<String?> = savedState.getStateFlow(KEY_OPENED, null)

    fun openInPane(packageName: String?) {
        savedState[KEY_OPENED] = packageName
    }

    /**
     * The window became too narrow for two panes: returns the app shown in the detail pane (to be
     * opened full screen) and clears it, or null if none was shown.
     */
    fun takeOpenedForFullScreen(): String? = openedPackage.value?.also { openInPane(null) }

    // endregion

    // region Edits

    private fun <T> edit(operation: ConfigRepository.() -> EditResult<T>, message: (T) -> AppsMessage) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                val result = withContext(ioDispatcher) { repository.operation() }
                val success = result as? EditResult.Success<T>
                if (success != null) clearSelection()
                _events.send(AppsEdit(result, success?.let { message(it.value) }))
            } finally {
                busy.value = false
            }
        }
    }

    /** Restricts selected apps that aren't restricted yet, starting from "Defaults for new apps". */
    fun restrictSelected() {
        val targets = state.value.selectionInfo.unrestricted
        edit({ restrict(targets) }) { AppsMessage.Restricted(it.changed.size) }
    }

    fun unrestrictSelected() {
        val targets = state.value.selectionInfo.restricted
        edit({ unrestrict(targets) }) { AppsMessage.Unrestricted(it.changed.size) }
    }

    fun addListsToSelected(listNames: Set<String>) {
        val targets = state.value.selection
        edit({ addLists(targets, listNames) }) { change ->
            AppsMessage.ListsAdded(
                appCount = (change.added.keys + change.created).size,
                listCount = listNames.size,
                skippedApps = change.incompatible.size,
            )
        }
    }

    fun applyProfileToSelected(profileName: String) {
        val targets = state.value.selection
        edit({ linkProfile(targets, profileName) }) { AppsMessage.ProfileApplied(profileName, it.linked.size) }
    }

    /** What applying [profileName] does to the selection; reads the current config without IPC. */
    fun profilePreview(profileName: String): ProfilePreview =
        AppsLogic.profilePreview(state.value.selection, profileName, repository.config.value)

    /** Counts for the copy review sheet; reads the current config without IPC. */
    fun previewCopy(from: String): EditResult<CopyPreview> = repository.previewCopySetup(from, state.value.selection)

    /** The bulk setup editor applied its draft: leave selection mode and offer Undo. */
    fun onBulkSetupApplied(result: BulkSetupResult) {
        clearSelection()
        viewModelScope.launch {
            _events.send(
                AppsEdit(
                    EditResult.Success(Unit, result.detachedFromProfile, result.changed),
                    AppsMessage.SetUpTogether(result.appCount, result.skippedApps),
                ),
            )
        }
    }

    fun copySetupToSelected(from: String, mode: CopyMode) {
        val targets = state.value.selection
        val label = state.value.rows?.firstOrNull { it.packageName == from }?.label ?: from
        edit({ copySetup(from, targets, mode) }) { change ->
            AppsMessage.SetupCopied(label, (change.replaced + change.merged).size, change.skippedLists.size)
        }
    }

    // endregion

    private companion object {
        const val KEY_QUERY = "apps_query"
        const val KEY_SELECTION = "apps_selection"
        const val KEY_OPENED = "apps_opened"
    }
}
