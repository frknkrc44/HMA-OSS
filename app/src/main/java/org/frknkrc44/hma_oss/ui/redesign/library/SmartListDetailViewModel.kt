package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.lifecycle.SavedStateHandle
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.ui.compose.util.AppListPrefs
import org.frknkrc44.hma_oss.ui.compose.util.AppListSort
import org.frknkrc44.hma_oss.ui.compose.util.AppListSorting
import org.frknkrc44.hma_oss.ui.compose.util.PrefManagerAppListPrefs
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import java.util.Locale

sealed interface SmartListDetailState {
    data object Loading : SmartListDetailState

    /** The service is not running, so detection can't be read. */
    data object Unavailable : SmartListDetailState

    /**
     * @param rows every detected app, installed first
     * @param includedCount detected apps not in "Never include"
     * @param sections the rows matching the current [SmartListQuery]
     */
    data class Loaded(
        val rows: List<SmartMemberRow>,
        val includedCount: Int,
        val sections: SmartListSections,
    ) : SmartListDetailState
}

/**
 * Read-only members of one smart list, with a per-app "Never include" switch, search, sort and
 * system filter. The sort and system toggle are the preferences shared by every app list.
 */
class SmartListDetailViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ConfigRepository = ConfigRepository.instance,
    private val source: SmartListSource = ServiceSmartListSource,
    appRows: Flow<List<AppRowUi>> = AppsRepository.instance.rows,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val order: Comparator<String> = LibraryLogic.defaultCollator(),
    private val prefs: AppListPrefs = PrefManagerAppListPrefs,
    private val timeOf: (packageName: String, method: SortMethod) -> Long? = AppListSorting::installedPackageTime,
    initialLocale: Locale = Locale.getDefault(),
) : ViewModel() {

    val name: String = checkNotNull(savedStateHandle.get<String>(KEY_NAME))

    private sealed interface Members {
        data object Loading : Members
        data class Loaded(val packages: List<String>?) : Members
    }

    private val members = MutableStateFlow<Members>(Members.Loading)

    private val rows: StateFlow<Map<String, AppRowUi>?> = appRows
        .map<List<AppRowUi>, Map<String, AppRowUi>?> { list -> list.associateBy { it.packageName } }
        .onStart { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _query = MutableStateFlow(
        SmartListQuery(savedStateHandle.get<String>(KEY_QUERY).orEmpty(), prefs.showSystem, prefs.sort),
    )
    val query: StateFlow<SmartListQuery> = _query.asStateFlow()

    private val locale = MutableStateFlow(initialLocale)

    val state: StateFlow<SmartListDetailState> = combine(members, repository.config, rows, _query, locale) { members, config, rows, query, locale ->
        when (members) {
            Members.Loading -> SmartListDetailState.Loading
            is Members.Loaded -> {
                val packages = members.packages ?: return@combine SmartListDetailState.Unavailable
                val memberRows = LibraryLogic.smartMemberRows(packages, config.ignoredPackagesForPresets, rows, order)
                SmartListDetailState.Loaded(
                    rows = memberRows,
                    includedCount = memberRows.count { it.included },
                    sections = SmartListFilter.sections(memberRows, query, locale, timeOf),
                )
            }
        }
    }.flowOn(ioDispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, SmartListDetailState.Loading)

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events: Flow<LibraryEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            source.availability.collect { availability ->
                when (availability) {
                    DetectionAvailability.Up -> load()
                    DetectionAvailability.Down -> members.value = Members.Loaded(null)
                    DetectionAvailability.Connecting -> Unit
                }
            }
        }
    }

    private suspend fun load() {
        members.value = Members.Loaded(withContext(ioDispatcher) { source.members(name) })
    }

    fun refreshDetection() {
        if (_refreshing.value) return
        _refreshing.value = true
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { source.refreshDetection() }
                load()
                _events.send(LibraryEvent.Message(UiText.Res(R.string.library_refresh_detection_done)))
            } finally {
                _refreshing.value = false
            }
        }
    }

    fun setQueryText(text: String) {
        savedStateHandle[KEY_QUERY] = text
        _query.update { it.copy(text = text) }
    }

    fun setShowSystem(show: Boolean) {
        prefs.showSystem = show
        _query.update { it.copy(showSystem = show) }
    }

    fun setSort(sort: AppListSort) {
        prefs.sort = sort
        _query.update { it.copy(sort = sort) }
    }

    /** The locale used to search and sort labels (from the UI configuration). */
    fun setLocale(locale: Locale) {
        this.locale.value = locale
    }

    /** Adds [packageName] to "Never include" (when [included] is false) or removes it. */
    fun setIncluded(packageName: String, label: String, included: Boolean) {
        val current = repository.config.value.ignoredPackagesForPresets
        if ((packageName !in current) == included) return
        val updated = if (included) current - packageName else current + packageName
        viewModelScope.launch {
            val result = withContext(ioDispatcher) { repository.setIgnoredPackagesForPresets(updated) }
            val message = if (included) R.string.library_smart_include_saved else R.string.library_smart_exclude_saved
            _events.send(LibraryEvent.Edit(result, listOf(UiText.Res(message, listOf(label)))))
        }
    }

    companion object {
        const val KEY_NAME = "name"
        private const val KEY_QUERY = "query"
    }
}
