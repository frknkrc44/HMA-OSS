package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText

sealed interface ListDetailState {
    /** Opened without a name: the "New list" form. */
    data object New : ListDetailState

    /** The list does not exist (deleted elsewhere, or its creation was undone). */
    data class Missing(val name: String) : ListDetailState

    /** Deleted on this screen; waiting for the Undo snackbar. */
    data class Deleted(val name: String) : ListDetailState

    /**
     * @param memberPackages the stored members (including uninstalled apps)
     * @param users restricted apps using the list
     * @param otherLists every other list, for "Compare with…"
     */
    data class Loaded(
        val name: String,
        val isWhitelist: Boolean,
        val memberPackages: Set<String>,
        val members: List<MemberRow>,
        val users: List<MemberRow>,
        val usage: Usage,
        val otherLists: List<ListSummary>,
    ) : ListDetailState
}

/**
 * List detail. The current name lives in the [SavedStateHandle] under the navigation argument
 * key `name`, so renames and creation survive process death.
 */
class ListDetailViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ConfigRepository = ConfigRepository.instance,
    appRows: Flow<List<AppRowUi>> = AppsRepository.instance.rows,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val order: Comparator<String> = LibraryLogic.defaultCollator(),
) : ViewModel() {

    private val nameFlow = savedStateHandle.getStateFlow<String?>(KEY_NAME, null)
    private val deleted = MutableStateFlow(false)
    private val compareTarget = MutableStateFlow<String?>(null)

    /** Installed apps by package; null until they are loaded. */
    private val rows: StateFlow<Map<String, AppRowUi>?> = appRows
        .map<List<AppRowUi>, Map<String, AppRowUi>?> { list -> list.associateBy { it.packageName } }
        .onStart { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<ListDetailState> = combine(repository.config, rows, nameFlow, deleted, ::buildState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, buildState(repository.config.value, null, nameFlow.value, false))

    val comparison: StateFlow<ListComparison?> = combine(repository.config, rows, nameFlow, compareTarget) { config, rows, name, target ->
        val list = name?.let { config.templates[it] } ?: return@combine null
        val other = target?.let { config.templates[it] } ?: return@combine null
        LibraryLogic.compare(list.appList, target, other, rows, order)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _events = Channel<LibraryEvent>(Channel.BUFFERED)
    val events: Flow<LibraryEvent> = _events.receiveAsFlow()

    /** Type chosen for a new list; fixed once the list exists. */
    val newListIsWhitelist: Boolean get() = savedStateHandle[KEY_IS_WHITELIST] ?: false

    init {
        nameFlow.value?.let(LibraryHandoff::take)?.let { pending ->
            _events.trySend(LibraryEvent.Edit(pending.result, pending.message, navigateUpIfUndone = true))
        }
    }

    private fun buildState(
        config: JsonConfig,
        rows: Map<String, AppRowUi>?,
        name: String?,
        deleted: Boolean,
    ): ListDetailState {
        if (name == null) return ListDetailState.New
        if (deleted) return ListDetailState.Deleted(name)
        val list = config.templates[name] ?: return ListDetailState.Missing(name)
        val usage = LibraryLogic.listUsage(config, name)
        return ListDetailState.Loaded(
            name = name,
            isWhitelist = list.isWhitelist,
            memberPackages = list.appList,
            members = LibraryLogic.memberRows(list.appList, rows, order),
            users = LibraryLogic.memberRows(usage.apps, rows, order),
            usage = usage,
            otherLists = LibraryLogic.listSummaries(config, order).filter { it.name != name },
        )
    }

    private val currentName: String? get() = nameFlow.value

    fun validateListName(name: String, currentName: String? = null): ConfigError? =
        repository.validateListName(name, currentName)

    private fun launchEdit(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(ioDispatcher) { block() }

    /** Saves a list opened as "New list"; the screen then shows it. */
    fun createList(name: String, isWhitelist: Boolean, members: Set<String>) = launchEdit {
        val result = io { repository.createList(name, isWhitelist, members) }
        if (result is EditResult.Success) {
            savedStateHandle[KEY_IS_WHITELIST] = isWhitelist
            savedStateHandle[KEY_NAME] = result.value
        }
        _events.send(
            LibraryEvent.Edit(
                result,
                listOf(UiText.Res(R.string.library_list_created, listOf(result.getOrNull() ?: name))),
                navigateUpIfUndone = true,
            ),
        )
    }

    fun rename(newName: String) {
        val oldName = currentName ?: return
        launchEdit {
            val result = io { repository.renameList(oldName, newName) }
            if (result is EditResult.Success) savedStateHandle[KEY_NAME] = result.value
            _events.send(
                LibraryEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.library_renamed, listOf(result.getOrNull() ?: newName))),
                    onUndone = { savedStateHandle[KEY_NAME] = oldName },
                ),
            )
        }
    }

    fun setMembers(members: Set<String>) {
        val name = currentName ?: return
        val loaded = state.value as? ListDetailState.Loaded ?: return
        if (members == loaded.memberPackages) return
        launchEdit {
            val result = io { repository.setListMembers(name, members) }
            _events.send(
                LibraryEvent.Edit(
                    result,
                    listOf(UiText.Plural(R.plurals.library_members_saved, members.size, listOf(members.size, name))),
                ),
            )
        }
    }

    fun setUsers(users: Set<String>) {
        val name = currentName ?: return
        val loaded = state.value as? ListDetailState.Loaded ?: return
        if (users == loaded.usage.apps) return
        launchEdit {
            val result = io { repository.setListUsers(name, users) }
            val message = when (result) {
                is EditResult.Success -> {
                    val count = repository.config.value.scope.count { name in it.value.applyTemplates }
                    LibraryLogic.usersChangeMessage(name, count, result.value)
                }
                is EditResult.Failure -> emptyList()
            }
            _events.send(LibraryEvent.Edit(result, message))
        }
    }

    /** Copies the list and opens the copy. */
    fun duplicate(newName: String) {
        val name = currentName ?: return
        val loaded = state.value as? ListDetailState.Loaded ?: return
        launchEdit {
            when (val result = io { repository.duplicateList(name, newName) }) {
                is EditResult.Success -> {
                    LibraryHandoff.offer(
                        LibraryHandoff.Pending(
                            listName = result.value,
                            result = result,
                            message = listOf(UiText.Res(R.string.library_duplicated, listOf(result.value))),
                        ),
                    )
                    _events.send(LibraryEvent.OpenList(result.value, loaded.isWhitelist))
                }
                is EditResult.Failure -> _events.send(LibraryEvent.Error(result.error))
            }
        }
    }

    /** Deletes the list; the screen leaves once the Undo snackbar is gone. */
    fun delete() {
        val name = currentName ?: return
        launchEdit {
            val result = io { repository.deleteList(name) }
            if (result is EditResult.Success) deleted.value = true
            _events.send(
                LibraryEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.library_deleted, listOf(name))),
                    onUndone = { deleted.value = false },
                    navigateUpIfKept = true,
                ),
            )
        }
    }

    fun compareWith(otherName: String?) {
        compareTarget.value = otherName
    }

    companion object {
        const val KEY_NAME = "name"
        const val KEY_IS_WHITELIST = "isWhitelist"
    }
}
