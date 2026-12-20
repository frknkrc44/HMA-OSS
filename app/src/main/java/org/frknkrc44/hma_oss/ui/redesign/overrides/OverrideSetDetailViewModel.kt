package org.frknkrc44.hma_oss.ui.redesign.overrides

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.appdetail.DetailEditor
import org.frknkrc44.hma_oss.ui.redesign.appdetail.DetailTarget
import org.frknkrc44.hma_oss.ui.redesign.library.LibraryLogic
import org.frknkrc44.hma_oss.ui.redesign.library.MemberRow
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/** Whose per-app setting overrides (`extraSettings`) the screen edits. */
sealed interface OverrideOwner {
    data class App(val packageName: String) : OverrideOwner

    /** "Defaults for new apps"; editing linked defaults unlinks them from their profile. */
    data object Defaults : OverrideOwner

    /** A profile body; saving rewrites every app (and defaults) linked to it. */
    data class Profile(val name: String) : OverrideOwner
}

sealed interface OverrideDetailState {
    /** "New set": [items] are kept on this screen until the set is created. */
    data class New(val items: List<ReplacementItem>) : OverrideDetailState

    /** The shared set (or built-in set) does not exist. */
    data class Missing(val name: String) : OverrideDetailState

    /** Per-app overrides of an app that is not restricted. */
    data class NotRestricted(val packageName: String, val label: String) : OverrideDetailState

    /** Defaults for new apps are off, or the profile no longer exists. */
    data class OwnerUnavailable(val owner: OverrideOwner) : OverrideDetailState

    /** Deleted on this screen; waiting for the Undo snackbar. */
    data class Deleted(val name: String) : OverrideDetailState

    /**
     * @param users restricted apps using the set
     * @param allNames every shared set name (for "Duplicate")
     */
    data class Shared(
        val name: String,
        val items: List<ReplacementItem>,
        val usage: Usage,
        val users: List<MemberRow>,
        val allNames: Set<String>,
    ) : OverrideDetailState

    /** Read-only built-in set (settings preset), items sorted by key like the legacy screen. */
    data class BuiltIn(
        val name: String,
        val items: List<ReplacementItem>,
        val usage: Usage,
        val users: List<MemberRow>,
    ) : OverrideDetailState

    /**
     * Per-app overrides (`extraSettings`) of an app, the defaults or a profile, plus the sets the
     * owner uses (read-only here).
     *
     * @param packageName the app, or the profile name / empty for the other owners
     * @param label app label or profile name; empty for the defaults
     * @param profileName the app's (or the defaults') profile link; editing unlinks it
     * @param missingShared applied shared set names that no longer exist
     * @param linkedApps profile owner: apps rewritten when the overrides change
     */
    data class PerApp(
        val packageName: String,
        val label: String,
        val items: List<ReplacementItem>,
        val profileName: String?,
        val sharedSets: List<OverrideSetSummary>,
        val missingShared: List<String>,
        val builtInSets: List<BuiltInSetSummary>,
        val owner: OverrideOwner = OverrideOwner.App(packageName),
        val linkedApps: Int = 0,
    ) : OverrideDetailState
}

/** An open override editor sheet. [original] is the entry being edited (null = add). */
data class OverrideEditorRequest(
    val id: Long,
    val original: ReplacementItem?,
    val prefill: ReplacementItem? = null,
)

sealed interface OverrideEvent {
    /**
     * @param onUndone runs after a successful undo
     * @param navigateUpIfKept leave once the change is kept (deleted set)
     * @param navigateUpIfUndone leave once the change is undone (created set)
     */
    data class Edit(
        val result: EditResult<*>,
        val message: List<UiText>,
        val onUndone: (() -> Unit)? = null,
        val navigateUpIfKept: Boolean = false,
        val navigateUpIfUndone: Boolean = false,
    ) : OverrideEvent

    data class Error(val error: ConfigError) : OverrideEvent

    /** Open the shared set that was just created by Duplicate; its snackbar waits in [OverrideHandoff]. */
    data class OpenSet(val name: String) : OverrideEvent
}

/** Carries the Undo snackbar of a duplicated set to the detail opened right after it. */
internal object OverrideHandoff {
    class Pending(val setName: String, val result: EditResult<*>, val message: List<UiText>)

    private val pending = AtomicReference<Pending?>(null)

    fun offer(pending: Pending) = this.pending.set(pending)

    fun take(setName: String): Pending? {
        while (true) {
            val current = pending.get() ?: return null
            if (current.setName != setName) return null
            if (pending.compareAndSet(current, null)) return current
        }
    }
}

/**
 * Setting override set detail. Mode from the navigation arguments in [savedStateHandle]:
 * `packageName` = per-app overrides of an app; `editDefaults` = those of "Defaults for new apps";
 * `profileName` = those of a profile body; `builtIn` = read-only built-in set `name`; otherwise the
 * shared set `name` (null = "New set"). The current shared set name lives under `name`, so
 * renames and creation survive process death.
 */
class OverrideSetDetailViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val repository: ConfigRepository = ConfigRepository.instance,
    appRows: Flow<List<AppRowUi>> = AppsRepository.instance.rows,
    private val source: OverrideSource = DefaultOverrideSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val order: Comparator<String> = LibraryLogic.defaultCollator(),
) : ViewModel() {

    val packageName: String? = savedStateHandle[KEY_PACKAGE_NAME]

    /** Owner of the per-app overrides edited here; null for shared, built-in and new sets. */
    val owner: OverrideOwner? = when {
        packageName != null -> OverrideOwner.App(packageName)
        savedStateHandle.get<Boolean>(KEY_EDIT_DEFAULTS) == true -> OverrideOwner.Defaults
        else -> savedStateHandle.get<String>(KEY_PROFILE_NAME)?.let(OverrideOwner::Profile)
    }
    val isBuiltIn: Boolean = owner == null && (savedStateHandle[KEY_BUILT_IN] ?: false)

    private val nameFlow = savedStateHandle.getStateFlow<String?>(KEY_NAME, null)
    private val draftItems = MutableStateFlow(decodeDrafts(savedStateHandle[KEY_DRAFT_ITEMS]))
    private val deleted = MutableStateFlow(false)

    private val rows: StateFlow<Map<String, AppRowUi>?> = appRows
        .map<List<AppRowUi>, Map<String, AppRowUi>?> { list -> list.associateBy { it.packageName } }
        .onStart { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val state: StateFlow<OverrideDetailState> = combine(repository.config, rows, nameFlow, draftItems, deleted) { config, rows, name, drafts, deleted ->
        buildState(config, rows, name, drafts, deleted)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        buildState(repository.config.value, null, nameFlow.value, draftItems.value, false),
    )

    private val _editor = MutableStateFlow<OverrideEditorRequest?>(null)
    val editor: StateFlow<OverrideEditorRequest?> = _editor.asStateFlow()
    private var nextEditorId = 0L

    private val _events = Channel<OverrideEvent>(Channel.BUFFERED)
    val events: Flow<OverrideEvent> = _events.receiveAsFlow()

    private val settingNamesCache = ConcurrentHashMap<OverrideDatabase, List<String>>()

    init {
        nameFlow.value?.takeIf { owner == null && !isBuiltIn }?.let(OverrideHandoff::take)?.let { pending ->
            _events.trySend(OverrideEvent.Edit(pending.result, pending.message, navigateUpIfUndone = true))
        }
    }

    private fun buildState(
        config: JsonConfig,
        rows: Map<String, AppRowUi>?,
        name: String?,
        drafts: List<ReplacementItem>,
        deleted: Boolean,
    ): OverrideDetailState {
        owner?.let { return ownerState(config, rows, it) }
        if (isBuiltIn) {
            val builtIn = name?.takeIf { it in source.builtInNames }?.let(source::builtInItems)
                ?: return OverrideDetailState.Missing(name.orEmpty())
            val usage = OverrideLogic.builtInUsage(config, name)
            return OverrideDetailState.BuiltIn(
                name = name,
                items = builtIn.sortedBy { it.name },
                usage = usage,
                users = LibraryLogic.memberRows(usage.apps, rows, order),
            )
        }
        if (name == null) return OverrideDetailState.New(drafts)
        if (deleted) return OverrideDetailState.Deleted(name)
        val set = config.settingsTemplates[name] ?: return OverrideDetailState.Missing(name)
        val usage = OverrideLogic.sharedUsage(config, name)
        return OverrideDetailState.Shared(
            name = name,
            items = set.settingsList.toList(),
            usage = usage,
            users = LibraryLogic.memberRows(usage.apps, rows, order),
            allNames = config.settingsTemplates.keys.toSet(),
        )
    }

    private fun ownerState(config: JsonConfig, rows: Map<String, AppRowUi>?, owner: OverrideOwner): OverrideDetailState {
        val (key, label, body) = when (owner) {
            is OverrideOwner.App -> {
                val label = rows?.get(owner.packageName)?.label ?: owner.packageName
                val app = config.scope[owner.packageName]
                    ?: return OverrideDetailState.NotRestricted(owner.packageName, label)
                Triple(owner.packageName, label, app)
            }
            OverrideOwner.Defaults -> Triple(
                "",
                "",
                config.defaultConfig ?: return OverrideDetailState.OwnerUnavailable(owner),
            )
            is OverrideOwner.Profile -> Triple(
                owner.name,
                owner.name,
                config.profiles[owner.name] ?: return OverrideDetailState.OwnerUnavailable(owner),
            )
        }
        val shared = OverrideLogic.sharedSummaries(config, order)
        val builtInNames = source.builtInNames
        return OverrideDetailState.PerApp(
            packageName = key,
            label = label,
            items = body.extraSettings.settingsList.toList(),
            profileName = if (owner is OverrideOwner.Profile) null else body.profile,
            sharedSets = shared.filter { it.name in body.applySettingTemplates },
            missingShared = body.applySettingTemplates.filter { it !in config.settingsTemplates }.sortedWith(order),
            builtInSets = OverrideLogic.builtInSummaries(config, builtInNames.filter { it in body.applySettingsPresets }) {
                source.builtInItems(it)?.size ?: 0
            },
            owner = owner,
            linkedApps = if (owner is OverrideOwner.Profile) config.scope.values.count { it.profile == owner.name } else 0,
        )
    }

    /** Items of the set shown on this screen (validation of the editor). */
    val currentItems: List<ReplacementItem>
        get() = when (val s = state.value) {
            is OverrideDetailState.New -> s.items
            is OverrideDetailState.Shared -> s.items
            is OverrideDetailState.PerApp -> s.items
            is OverrideDetailState.BuiltIn -> s.items
            else -> emptyList()
        }

    fun validateSetName(name: String, currentName: String? = null): ConfigError? =
        repository.validateSettingsTemplateName(name, currentName)

    // region Editor

    /**
     * Opens the editor for [original] (null = add). A [prefill] for a setting that is already
     * overridden edits that entry, so quick adds replace values like the legacy screen did.
     */
    fun openEditor(original: ReplacementItem?, prefill: ReplacementItem? = null) {
        val target = original ?: prefill?.let { OverrideLogic.existingMatch(currentItems, it) }
        _editor.value = OverrideEditorRequest(nextEditorId++, target, prefill)
    }

    fun closeEditor() {
        _editor.value = null
    }

    /** Device setting names of [database], cached once loaded; empty when the service is off. */
    suspend fun settingNames(database: OverrideDatabase): List<String> {
        settingNamesCache[database]?.let { return it }
        val names = withContext(ioDispatcher) { source.settingNames(database.key) }
        if (names.isNotEmpty()) settingNamesCache[database] = names
        return names
    }

    fun saveItem(original: ReplacementItem?, item: ReplacementItem) {
        closeEditor()
        val items = OverrideLogic.upsert(currentItems, original, item)
        writeItems(items, UiText.Res(R.string.overrides_item_saved, listOf(item.name)))
    }

    fun removeItem(item: ReplacementItem) {
        closeEditor()
        writeItems(OverrideLogic.remove(currentItems, item), UiText.Res(R.string.overrides_item_removed, listOf(item.name)))
    }

    private fun writeItems(items: List<ReplacementItem>, message: UiText) {
        when (val s = state.value) {
            is OverrideDetailState.New -> setDrafts(items)
            is OverrideDetailState.Shared -> launchEdit {
                val result = io { repository.setSettingsTemplateItems(s.name, items) }
                _events.send(OverrideEvent.Edit(result, listOf(message)))
            }
            is OverrideDetailState.PerApp -> launchEdit {
                when (val owner = s.owner) {
                    is OverrideOwner.App -> {
                        val result = io { repository.setExtraSettings(owner.packageName, items) }
                        _events.send(OverrideEvent.Edit(result, listOf(message)))
                    }
                    else -> {
                        val target = if (owner is OverrideOwner.Profile) DetailTarget.Profile(owner.name) else DetailTarget.Defaults
                        val result = io {
                            DetailEditor(repository, target).edit {
                                it.extraSettings = JsonConfig.SettingsTemplate(items.toMutableSet())
                            }
                        }
                        val info = (result as? EditResult.Success)?.value
                        _events.send(OverrideEvent.Edit(result, listOf(message) + OverrideLogic.ownerEditSuffix(info)))
                    }
                }
            }
            else -> Unit
        }
    }

    private fun setDrafts(items: List<ReplacementItem>) {
        draftItems.value = items
        savedStateHandle[KEY_DRAFT_ITEMS] = encodeDrafts(items)
    }

    // endregion

    private fun launchEdit(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(ioDispatcher) { block() }

    /** Creates the set opened as "New set" from the draft items; the screen then shows it. */
    fun create(name: String) {
        val items = draftItems.value
        launchEdit {
            val result = io { repository.createSettingsTemplate(name, items) }
            if (result is EditResult.Success) {
                savedStateHandle[KEY_NAME] = result.value
                setDrafts(emptyList())
            }
            _events.send(
                OverrideEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.overrides_set_created, listOf(result.getOrNull() ?: name.trim()))),
                    navigateUpIfUndone = true,
                ),
            )
        }
    }

    fun rename(newName: String) {
        val s = state.value as? OverrideDetailState.Shared ?: return
        val oldName = s.name
        launchEdit {
            val result = io { repository.renameSettingsTemplate(oldName, newName) }
            if (result is EditResult.Success) savedStateHandle[KEY_NAME] = result.value
            _events.send(
                OverrideEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.library_renamed, listOf(result.getOrNull() ?: newName.trim()))),
                    onUndone = { savedStateHandle[KEY_NAME] = oldName },
                ),
            )
        }
    }

    fun setUsers(users: Set<String>) {
        val s = state.value as? OverrideDetailState.Shared ?: return
        if (users == s.usage.apps) return
        launchEdit {
            val result = io { repository.setSettingsTemplateUsers(s.name, users) }
            val message = when (result) {
                is EditResult.Success -> {
                    val count = repository.config.value.scope.count { s.name in it.value.applySettingTemplates }
                    OverrideLogic.usersChangeMessage(s.name, count, result.value.created.size)
                }
                is EditResult.Failure -> emptyList()
            }
            _events.send(OverrideEvent.Edit(result, message))
        }
    }

    /** Copies the set and opens the copy. */
    fun duplicate(newName: String) {
        val s = state.value as? OverrideDetailState.Shared ?: return
        launchEdit {
            when (val result = io { repository.duplicateSettingsTemplate(s.name, newName) }) {
                is EditResult.Success -> {
                    OverrideHandoff.offer(
                        OverrideHandoff.Pending(
                            setName = result.value,
                            result = result,
                            message = listOf(UiText.Res(R.string.library_duplicated, listOf(result.value))),
                        ),
                    )
                    _events.send(OverrideEvent.OpenSet(result.value))
                }
                is EditResult.Failure -> _events.send(OverrideEvent.Error(result.error))
            }
        }
    }

    /** Deletes the set; the screen leaves once the Undo snackbar is gone. */
    fun delete() {
        val s = state.value as? OverrideDetailState.Shared ?: return
        closeEditor()
        launchEdit {
            val result = io { repository.deleteSettingsTemplate(s.name) }
            if (result is EditResult.Success) deleted.value = true
            _events.send(
                OverrideEvent.Edit(
                    result,
                    listOf(UiText.Res(R.string.overrides_set_deleted, listOf(s.name))),
                    onUndone = { deleted.value = false },
                    navigateUpIfKept = true,
                ),
            )
        }
    }

    companion object {
        const val KEY_NAME = "name"
        const val KEY_BUILT_IN = "builtIn"
        const val KEY_PACKAGE_NAME = "packageName"
        const val KEY_EDIT_DEFAULTS = "editDefaults"
        const val KEY_PROFILE_NAME = "profileName"
        private const val KEY_DRAFT_ITEMS = "draftItems"

        private val draftSerializer = ListSerializer(ReplacementItem.serializer())
        private val json = Json { ignoreUnknownKeys = true }

        private fun encodeDrafts(items: List<ReplacementItem>): String = json.encodeToString(draftSerializer, items)

        private fun decodeDrafts(encoded: String?): List<ReplacementItem> =
            encoded?.let { runCatching { json.decodeFromString(draftSerializer, it) }.getOrNull() }.orEmpty()
    }
}
