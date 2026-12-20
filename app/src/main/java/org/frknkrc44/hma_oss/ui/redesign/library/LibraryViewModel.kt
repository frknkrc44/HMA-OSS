package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.JsonConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

/**
 * @param config the snapshot the sections were built from (handed to the Profiles and
 * Setting overrides sections)
 * @param smartListsLoaded whether detection was queried; a smart list's `detected` is then
 * null only when the service could not answer
 */
data class LibraryUiState(
    val config: JsonConfig,
    val lists: List<ListSummary>,
    val smartLists: List<SmartListSummary>,
    val smartListsLoaded: Boolean,
    val neverInclude: Set<String>,
)

/** Library tab: lists, smart lists and "Never include in smart lists". */
class LibraryViewModel(
    private val repository: ConfigRepository = ConfigRepository.instance,
    private val smartListSource: SmartListSource = ServiceSmartListSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val order: Comparator<String> = LibraryLogic.defaultCollator(),
) : ViewModel() {

    /** Detected packages per smart list; empty until loaded, values null while unavailable. */
    private val smartMembers = MutableStateFlow<Map<String, List<String>?>>(emptyMap())

    private val _refreshingDetection = MutableStateFlow(false)
    val refreshingDetection: StateFlow<Boolean> = _refreshingDetection.asStateFlow()

    val state: StateFlow<LibraryUiState> = combine(repository.config, smartMembers, ::buildState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, buildState(repository.config.value, smartMembers.value))

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events: Flow<LibraryEvent> = _events.receiveAsFlow()

    init {
        viewModelScope.launch {
            smartListSource.availability.collect { availability ->
                when (availability) {
                    DetectionAvailability.Up -> loadSmartLists()
                    DetectionAvailability.Down -> smartMembers.value = smartListSource.names.associateWith { null }
                    DetectionAvailability.Connecting -> Unit
                }
            }
        }
    }

    private fun buildState(config: JsonConfig, members: Map<String, List<String>?>) = LibraryUiState(
        config = config,
        lists = LibraryLogic.listSummaries(config, order),
        smartLists = LibraryLogic.smartListSummaries(smartListSource.names, members, config.ignoredPackagesForPresets),
        smartListsLoaded = members.isNotEmpty(),
        neverInclude = config.ignoredPackagesForPresets.toSet(),
    )

    private suspend fun loadSmartLists() {
        smartMembers.value = withContext(ioDispatcher) {
            smartListSource.names.associateWith { smartListSource.members(it) }
        }
    }

    /** Re-scans installed apps for smart lists, then reloads the counts. */
    fun refreshDetection() {
        if (_refreshingDetection.value) return
        _refreshingDetection.value = true
        viewModelScope.launch {
            try {
                withContext(ioDispatcher) { smartListSource.refreshDetection() }
                loadSmartLists()
                _events.send(LibraryEvent.Message(UiText.Res(R.string.library_refresh_detection_done)))
            } finally {
                _refreshingDetection.value = false
            }
        }
    }

    /** Inline validation for the "New list" form (reads the in-memory config only). */
    fun validateListName(name: String): ConfigError? = repository.validateListName(name)

    /**
     * Saves a new list; on success the list detail is opened ([LibraryEvent.OpenList]) and shows
     * the Undo snackbar.
     */
    fun createList(name: String, isWhitelist: Boolean, members: Set<String>) {
        viewModelScope.launch {
            when (val result = withContext(ioDispatcher) { repository.createList(name, isWhitelist, members) }) {
                is EditResult.Success -> {
                    LibraryHandoff.offer(
                        LibraryHandoff.Pending(
                            listName = result.value,
                            result = result,
                            message = listOf(UiText.Res(R.string.library_list_created, listOf(result.value))),
                        ),
                    )
                    _events.send(LibraryEvent.OpenList(result.value, isWhitelist))
                }
                is EditResult.Failure -> _events.send(LibraryEvent.Error(result.error))
            }
        }
    }

    fun setNeverInclude(packages: Set<String>) {
        if (packages == state.value.neverInclude) return
        viewModelScope.launch {
            val result = withContext(ioDispatcher) { repository.setIgnoredPackagesForPresets(packages) }
            _events.send(
                LibraryEvent.Edit(
                    result,
                    listOf(UiText.Plural(R.plurals.library_never_include_saved, packages.size, listOf(packages.size))),
                ),
            )
        }
    }
}
