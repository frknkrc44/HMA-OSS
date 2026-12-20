package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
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
import org.frknkrc44.hma_oss.data.AppConfigEdits.deepCopy
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigObjectKind
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryLogic
import org.frknkrc44.hma_oss.ui.redesign.library.MemberRow
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import java.util.concurrent.atomic.AtomicReference

sealed interface ProfileDetailState {
    /**
     * Opened without a name: the "New profile" form.
     *
     * @param sources restricted apps whose setup can be copied
     * @param defaultsAvailable "Defaults for new apps" exist and can be copied
     */
    data class New(val sources: List<MemberRow>, val defaultsAvailable: Boolean) : ProfileDetailState

    /** The profile does not exist (deleted elsewhere, or its creation was undone). */
    data class Missing(val name: String) : ProfileDetailState

    /** Deleted on this screen; waiting for the Undo snackbar. */
    data class Deleted(val name: String) : ProfileDetailState

    /**
     * @param users apps linked to the profile
     * @param outOfSync linked apps whose values differ from the profile
     * @param defaultsProfile profile "Defaults for new apps" are linked to (may be another one)
     * @param justCreated the profile was created on this screen
     */
    data class Loaded(
        val name: String,
        val summary: ProfileSummary,
        val users: List<MemberRow>,
        val outOfSync: List<MemberRow>,
        val usage: Usage,
        val defaultsExist: Boolean,
        val defaultsProfile: String?,
        val justCreated: Boolean,
    ) : ProfileDetailState
}

/** One-off events of the profile screens; messages are joined with " · ". */
sealed interface ProfileEvent {
    /**
     * Report an edit with Undo.
     *
     * @param undoSteps repository undos that revert the edit
     * @param onUndone runs after a successful undo (e.g. restore a renamed profile's old name)
     * @param navigateUpIfKept leave the screen once the change is kept (deleted profile)
     * @param navigateUpIfUndone leave the screen once the change is undone (created profile)
     */
    data class Edit(
        val result: EditResult<*>,
        val message: List<UiText>,
        val undoSteps: Int = 1,
        val onUndone: (() -> Unit)? = null,
        val navigateUpIfKept: Boolean = false,
        val navigateUpIfUndone: Boolean = false,
    ) : ProfileEvent

    data class Error(val error: ConfigError) : ProfileEvent

    /** Open a profile that was just created elsewhere; its Undo snackbar waits in [ProfileHandoff]. */
    data class OpenProfile(val name: String) : ProfileEvent
}

/** Passes the Undo snackbar of a duplicated profile to the detail screen that opens it. */
internal object ProfileHandoff {
    class Pending(val profileName: String, val result: EditResult<*>, val message: List<UiText>)

    private val pending = AtomicReference<Pending?>(null)

    fun offer(pending: Pending) = this.pending.set(pending)

    fun take(profileName: String): Pending? {
        while (true) {
            val current = pending.get() ?: return null
            if (current.profileName != profileName) return null
            if (pending.compareAndSet(current, null)) return current
        }
    }
}

/**
 * Profile detail. The current name lives in the [SavedStateHandle] under the navigation
 * argument key `name`, so renames and creation survive process death; creating a profile
 * turns the "New profile" form into the new profile's detail in place.
 */
class ProfileDetailViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ConfigRepository = ConfigRepository.instance,
    appRows: Flow<List<AppRowUi>> = AppsRepository.instance.rows,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val order: Comparator<String> = LibraryLogic.defaultCollator(),
) : ViewModel() {

    private val nameFlow = savedStateHandle.getStateFlow<String?>(KEY_NAME, null)
    private val justCreated = savedStateHandle.getStateFlow(KEY_JUST_CREATED, false)
    private val deleted = MutableStateFlow(false)

    /** Installed apps by package; null until they are loaded. */
    private val rows: StateFlow<Map<String, AppRowUi>?> = appRows
        .map<List<AppRowUi>, Map<String, AppRowUi>?> { list -> list.associateBy { it.packageName } }
        .onStart { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<ProfileDetailState> =
        combine(repository.config, rows, nameFlow, deleted, justCreated) { config, rows, name, deleted, created ->
            buildState(config, rows, name, deleted, created)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            buildState(repository.config.value, null, nameFlow.value, false, justCreated.value),
        )

    private val _events = Channel<ProfileEvent>(Channel.BUFFERED)
    val events: Flow<ProfileEvent> = _events.receiveAsFlow()

    init {
        nameFlow.value?.let(ProfileHandoff::take)?.let { pending ->
            _events.trySend(ProfileEvent.Edit(pending.result, pending.message, navigateUpIfUndone = true))
        }
    }

    private fun buildState(
        config: JsonConfig,
        rows: Map<String, AppRowUi>?,
        name: String?,
        deleted: Boolean,
        justCreated: Boolean,
    ): ProfileDetailState {
        if (name == null) {
            return ProfileDetailState.New(
                sources = LibraryLogic.memberRows(config.scope.keys, rows, order),
                defaultsAvailable = config.defaultConfig != null,
            )
        }
        if (deleted) return ProfileDetailState.Deleted(name)
        val body = config.profiles[name] ?: return ProfileDetailState.Missing(name)
        val usage = ProfilesLogic.usage(config, name)
        return ProfileDetailState.Loaded(
            name = name,
            summary = ProfilesLogic.summaryOf(body, config),
            users = LibraryLogic.memberRows(usage.apps, rows, order),
            outOfSync = LibraryLogic.memberRows(ProfilesLogic.outOfSyncApps(config, name), rows, order),
            usage = usage,
            defaultsExist = config.defaultConfig != null,
            defaultsProfile = config.defaultConfig?.profile,
            justCreated = justCreated,
        )
    }

    private val currentName: String? get() = nameFlow.value

    private val loaded: ProfileDetailState.Loaded? get() = state.value as? ProfileDetailState.Loaded

    /** Names of every profile, for the duplicate name suggestion. */
    val profileNames: Set<String> get() = repository.config.value.profiles.keys

    fun validateProfileName(name: String, currentName: String? = null): ConfigError? =
        repository.validateProfileName(name, currentName)

    private fun launchEdit(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(ioDispatcher) { block() }

    private fun labelOf(packageName: String): String = rows.value?.get(packageName)?.label ?: packageName

    /** Saves the "New profile" form; the screen then shows the new profile. */
    fun create(name: String, start: ProfileStart) = launchEdit {
        val result = io { ProfilesLogic.create(repository, name, start) }
        if (result is EditResult.Success) {
            savedStateHandle[KEY_JUST_CREATED] = true
            savedStateHandle[KEY_NAME] = result.value
        }
        val stored = result.getOrNull() ?: name.trim()
        val message = if (start is ProfileStart.FromApp && start.link) {
            UiText.Res(R.string.profiles_created_linked, listOf(stored, labelOf(start.packageName)))
        } else {
            UiText.Res(R.string.profiles_created, listOf(stored))
        }
        _events.send(ProfileEvent.Edit(result, listOf(message), navigateUpIfUndone = true))
    }

    fun rename(newName: String) {
        val oldName = currentName ?: return
        launchEdit {
            val result = io { repository.renameProfile(oldName, newName) }
            if (result is EditResult.Success) savedStateHandle[KEY_NAME] = result.value
            _events.send(
                ProfileEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.profiles_renamed, listOf(result.getOrNull() ?: newName.trim()))),
                    onUndone = { savedStateHandle[KEY_NAME] = oldName },
                ),
            )
        }
    }

    /** Apps in [picked] whose current setup linking would replace (the screen confirms first). */
    fun replacedSetups(picked: Set<String>): Set<String> {
        val name = currentName ?: return emptySet()
        return ProfilesLogic.replacedSetups(repository.config.value, name, picked)
    }

    /** Makes exactly [users] linked to the profile. */
    fun setUsers(users: Set<String>) {
        val name = currentName ?: return
        val state = loaded ?: return
        if (users == state.usage.apps) return
        launchEdit {
            val result = io { repository.setProfileUsers(name, users) }
            val message = when (result) {
                is EditResult.Success -> {
                    val count = repository.config.value.scope.count { it.value.profile == name }
                    ProfilesLogic.usersChangeMessage(name, count, result.value)
                }
                is EditResult.Failure -> emptyList()
            }
            _events.send(ProfileEvent.Edit(result, message))
        }
    }

    fun reapply(packageName: String) {
        val name = currentName ?: return
        launchEdit {
            val result = io { repository.reapplyProfile(packageName) }
            _events.send(
                ProfileEvent.Edit(result, listOf(UiText.Res(R.string.profiles_reapplied, listOf(name, labelOf(packageName))))),
            )
        }
    }

    /**
     * Re-applies the profile to every linked app (and linked defaults) in one write, by saving
     * the unchanged body through `updateProfile`.
     */
    fun reapplyAll() {
        val name = currentName ?: return
        val state = loaded ?: return
        val count = state.outOfSync.size
        launchEdit {
            val result = io {
                val body = repository.config.value.profiles[name]
                    ?: return@io EditResult.Failure(ConfigError.NotFound(ConfigObjectKind.PROFILE, name))
                repository.updateProfile(name, body.deepCopy())
            }
            _events.send(
                ProfileEvent.Edit(result, listOf(UiText.Plural(R.plurals.profiles_reapplied_all, count, listOf(count, name)))),
            )
        }
    }

    /** Clears an app's link; it keeps its values. */
    fun detach(packageName: String) {
        val name = currentName ?: return
        launchEdit {
            val result = io { repository.detach(packageName) }
            _events.send(
                ProfileEvent.Edit(result, listOf(UiText.Res(R.string.profiles_detached, listOf(labelOf(packageName), name)))),
            )
        }
    }

    /**
     * Links "Defaults for new apps" to the profile (materialized, so they become a copy of it)
     * or unlinks them (their values are kept).
     */
    fun setDefaultsUseProfile(use: Boolean) {
        val name = currentName ?: return
        launchEdit {
            val result = io {
                val defaults = repository.config.value.defaultConfig
                when {
                    use -> repository.setDefaultConfig(AppConfig(profile = name))
                    defaults?.profile == name -> repository.setDefaultConfig(defaults.deepCopy().apply { profile = null })
                    else -> EditResult.Success(Unit, changed = false)
                }
            }
            val message = UiText.Res(
                if (use) R.string.profiles_defaults_linked_saved else R.string.profiles_defaults_unlinked_saved,
                listOf(name),
            )
            _events.send(ProfileEvent.Edit(result, listOf(message)))
        }
    }

    /** Copies the profile and opens the copy. */
    fun duplicate(newName: String) {
        val name = currentName ?: return
        launchEdit {
            when (val result = io { repository.duplicateProfile(name, newName) }) {
                is EditResult.Success -> {
                    ProfileHandoff.offer(
                        ProfileHandoff.Pending(
                            profileName = result.value,
                            result = result,
                            message = listOf(UiText.Res(R.string.profiles_duplicated, listOf(result.value))),
                        ),
                    )
                    _events.send(ProfileEvent.OpenProfile(result.value))
                }
                is EditResult.Failure -> _events.send(ProfileEvent.Error(result.error))
            }
        }
    }

    /** Deletes the profile; linked apps keep their values. The screen leaves once the Undo snackbar is gone. */
    fun delete() {
        val name = currentName ?: return
        launchEdit {
            val result = io { repository.deleteProfile(name) }
            if (result is EditResult.Success) deleted.value = true
            _events.send(
                ProfileEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.profiles_deleted, listOf(name))),
                    onUndone = { deleted.value = false },
                    navigateUpIfKept = true,
                ),
            )
        }
    }

    companion object {
        const val KEY_NAME = "name"
        const val KEY_JUST_CREATED = "profiles:justCreated"
    }
}
