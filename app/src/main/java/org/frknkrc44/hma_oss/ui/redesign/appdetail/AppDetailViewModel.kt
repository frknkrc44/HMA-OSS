package org.frknkrc44.hma_oss.ui.redesign.appdetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.deepCopy
import org.frknkrc44.hma_oss.data.AppConfigEdits.sameSetupAs
import org.frknkrc44.hma_oss.data.AppDependencyVisibility
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyChange
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.data.Dependency
import org.frknkrc44.hma_oss.data.DependencyReason
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.EffectiveVisibility
import org.frknkrc44.hma_oss.data.ModeChange
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.frknkrc44.hma_oss.ui.redesign.shell.toUiText
import java.text.Collator

/** Boolean options of the editor, stored as scalar [AppConfig] fields. */
enum class DetailOption(val titleRes: Int, val needsForceStop: Boolean) {
    EXCLUDE_SYSTEM_APPS(R.string.app_exclude_system_apps, false),
    HIDE_INSTALLATION_SOURCE(R.string.app_hide_installation_source, true),
    HIDE_SYSTEM_INSTALLATION_SOURCE(R.string.app_hide_installation_source_system, true),
    EXCLUDE_TARGET_INSTALLATION_SOURCE(R.string.app_exclude_target_installation_source, true),
    INVERT_ACTIVITY_LAUNCH_PROTECTION(R.string.app_invert_activity_launch_protection, false),
    EXCLUDE_VOLD_ISOLATION(R.string.app_exclude_vold_isolation, false),
    ;

    fun get(config: AppConfig): Boolean = when (this) {
        EXCLUDE_SYSTEM_APPS -> config.excludeSystemApps
        HIDE_INSTALLATION_SOURCE -> config.hideInstallationSource
        HIDE_SYSTEM_INSTALLATION_SOURCE -> config.hideSystemInstallationSource
        EXCLUDE_TARGET_INSTALLATION_SOURCE -> config.excludeTargetInstallationSource
        INVERT_ACTIVITY_LAUNCH_PROTECTION -> config.invertActivityLaunchProtection
        EXCLUDE_VOLD_ISOLATION -> config.excludeVoldIsolation
    }

    fun set(config: AppConfig, value: Boolean) {
        when (this) {
            EXCLUDE_SYSTEM_APPS -> config.excludeSystemApps = value
            HIDE_INSTALLATION_SOURCE -> config.hideInstallationSource = value
            HIDE_SYSTEM_INSTALLATION_SOURCE -> config.hideSystemInstallationSource = value
            EXCLUDE_TARGET_INSTALLATION_SOURCE -> config.excludeTargetInstallationSource = value
            INVERT_ACTIVITY_LAUNCH_PROTECTION -> config.invertActivityLaunchProtection = value
            EXCLUDE_VOLD_ISOLATION -> config.excludeVoldIsolation = value
        }
    }
}

/** Preview of the effective visibility; only for apps. */
sealed interface PreviewState {
    data object None : PreviewState
    data object Loading : PreviewState
    data class Ready(val result: PreviewResult) : PreviewState
}

/** A package the app needs, as shown in its "Needs" section. */
data class DependencyRowUi(
    val packageName: String,
    val label: String,
    val reasons: Set<DependencyReason>,
    /** The app's setup hides it from the app. */
    val hidden: Boolean,
)

/** An app that needs the shown app. */
data class UsedByRowUi(val packageName: String, val label: String)

/**
 * Dependencies of an app target.
 *
 * @param needs packages the app needs, in detection order
 * @param usedBy apps that need this app, by label; null while all apps are still being scanned
 */
data class DependenciesUi(
    val needs: List<DependencyRowUi> = emptyList(),
    val usedBy: List<UsedByRowUi>? = null,
) {
    val hiddenNeeds: List<String> get() = needs.filter { it.hidden }.map { it.packageName }
}

/**
 * @param body the target's current config; null when the app isn't restricted, the defaults are
 * off or the profile no longer exists
 * @param installed app target: whether it is installed; null while the package list loads
 * @param pendingMode mode change waiting for confirmation
 */
data class AppDetailUiState(
    val target: DetailTarget,
    val environment: DetailEnvironment = DetailEnvironment(),
    val loaded: Boolean = false,
    val body: AppConfig? = null,
    val label: String? = null,
    val installed: Boolean? = null,
    val outOfSync: Boolean = false,
    val profileNames: List<String> = emptyList(),
    val lists: List<ListOption> = emptyList(),
    val appliedLists: List<ListOption> = emptyList(),
    val smartLists: List<String> = emptyList(),
    val settingTemplates: List<String> = emptyList(),
    val settingsPresets: List<String> = emptyList(),
    val filterCount: Int? = null,
    val preview: PreviewState = PreviewState.None,
    val pendingMode: ModeChange? = null,
    val bulkLabels: List<String> = emptyList(),
    val bulkDirty: Boolean = false,
    val dependencies: DependenciesUi = DependenciesUi(),
) {
    val enabled: Boolean get() = body != null
    val packageName: String? get() = (target as? DetailTarget.App)?.packageName
    val profileName: String? get() = body?.profile
    val title: String? get() = label ?: packageName
}

sealed interface DetailEvent {
    /** Result of an edit; [message] parts are joined for the Undo snackbar. */
    data class Edit(val result: EditResult<*>, val message: List<UiText>, val undoSteps: Int = 1) : DetailEvent

    /** Offer smart lists right after restricting an app without lists. */
    data class QuickSetup(val prechecked: List<String>) : DetailEvent

    data class ChooseUser(val userIds: List<Int>, val forceStop: Boolean) : DetailEvent

    data object LaunchFailed : DetailEvent

    /** The bulk draft was applied (or failed); on success the screen leaves. */
    data class BulkApplied(val result: EditResult<CopyChange>) : DetailEvent
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppDetailViewModel(
    val target: DetailTarget,
    private val source: AppDetailSource = DefaultAppDetailSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val collator: Comparator<in String> = Collator.getInstance(),
    private val savedStateHandle: SavedStateHandle? = null,
) : ViewModel() {

    private val repository: ConfigRepository = source.repository

    /** Bulk setup: the setup being edited (kept across rotation and process death) and its starting point. */
    private val bulkInitial: AppConfig? = (target as? DetailTarget.Bulk)?.let { bulk ->
        savedStateHandle?.get<String>(KEY_BULK_INITIAL)?.let(::parseConfig)
            ?: DetailLogic.bulkInitialDraft(repository.config.value, bulk.packageNames).also {
                savedStateHandle?.set(KEY_BULK_INITIAL, it.toString())
            }
    }
    private val draft: MutableStateFlow<AppConfig>? = bulkInitial?.let { initial ->
        MutableStateFlow(savedStateHandle?.get<String>(KEY_BULK_DRAFT)?.let(::parseConfig) ?: initial.deepCopy())
    }
    private val draftFlow: Flow<AppConfig?> = draft ?: flowOf(null)

    private val editor = DetailEditor(repository, target, draft)
    private val environment = source.environment()
    private val smartListNames = source.smartListNames()
    private val settingsPresetNames = source.settingsPresetNames()

    private val pendingMode = MutableStateFlow<ModeChange?>(null)
    private val filterCount = MutableStateFlow<Int?>(null)
    private val writeMutex = Mutex()

    private val installed: Flow<List<String>?> = source.installedPackages
        .map<List<String>, List<String>?> { it }
        .onStart { emit(null) }

    private data class AppInfo(val label: String?, val installed: Boolean?, val bulkLabels: List<String> = emptyList())

    private val appInfo: Flow<AppInfo> = when (target) {
        is DetailTarget.App -> installed.map { packages ->
            if (packages == null) {
                AppInfo(null, null)
            } else {
                // Before the first load the list is empty; treat that as "unknown"
                AppInfo(source.label(target.packageName), if (packages.isEmpty()) null else target.packageName in packages)
            }
        }.flowOn(ioDispatcher)
        is DetailTarget.Bulk -> installed.map { packages ->
            val labels = if (packages.isNullOrEmpty()) {
                target.packageNames
            } else {
                target.packageNames.map(source::label).sortedWith(collator)
            }
            AppInfo(null, null, labels)
        }.flowOn(ioDispatcher)
        else -> flowOf(AppInfo(null, null))
    }

    private data class PreviewInput(
        val body: AppConfig?,
        val templates: Map<String, JsonConfig.Template>,
        val ignored: Set<String>,
        val packages: List<String>?,
    )

    private val preview: Flow<PreviewState> = when (target) {
        is DetailTarget.App -> combine(repository.config, installed) { config, packages ->
            PreviewInput(config.scope[target.packageName], config.templates, config.ignoredPackagesForPresets.toSet(), packages)
        }.distinctUntilChanged().mapLatest { input ->
            val body = input.body
            when {
                body == null -> PreviewState.None
                input.packages.isNullOrEmpty() -> PreviewState.Loading
                else -> PreviewState.Ready(computePreview(target.packageName, body, input))
            }
        }.flowOn(ioDispatcher)
        else -> flowOf(PreviewState.None)
    }

    private fun computePreview(packageName: String, body: AppConfig, input: PreviewInput): PreviewResult {
        val config = JsonConfig(
            templates = input.templates.toMutableMap(),
            ignoredPackagesForPresets = input.ignored.toMutableSet(),
        )
        val members = body.applyPresets.associateWith { source.smartListMembers(it).orEmpty() }
        val result = EffectiveVisibility.compute(
            caller = packageName,
            appConfig = body,
            config = config,
            presetMembers = members,
            isSystem = source::isSystem,
            candidates = input.packages.orEmpty(),
        )
        val labels = HashMap<String, String>()
        return PreviewGrouping.group(
            result,
            listOrder = body.applyTemplates.toList() + body.applyPresets.toList(),
            sortKey = { pkg -> labels.getOrPut(pkg) { source.label(pkg).lowercase() } },
        )
    }

    /** Dependencies of the app and the apps that need it (null until every app was scanned). */
    private data class DependencyGraph(val needs: List<Dependency>, val usedBy: List<String>?)

    private val dependencyGraph: Flow<DependencyGraph> = when (target) {
        is DetailTarget.App -> flow {
            val direct = source.dependenciesOf(target.packageName)
            emit(DependencyGraph(direct, null))
            emitAll(
                source.allDependencies.map { all ->
                    DependencyGraph(all[target.packageName] ?: direct, AppDependencyVisibility.usedBy(all, target.packageName))
                },
            )
        }.catch { emit(DependencyGraph(emptyList(), emptyList())) }.flowOn(ioDispatcher)
        else -> flowOf(DependencyGraph(emptyList(), emptyList()))
    }

    private data class DependencyInput(
        val body: AppConfig?,
        val templates: Map<String, JsonConfig.Template>,
        val ignored: Set<String>,
        val graph: DependencyGraph,
    )

    private val dependencies: Flow<DependenciesUi> = when (target) {
        is DetailTarget.App -> combine(repository.config, dependencyGraph) { config, graph ->
            DependencyInput(config.scope[target.packageName], config.templates, config.ignoredPackagesForPresets.toSet(), graph)
        }.distinctUntilChanged().mapLatest { input ->
            computeDependencies(target.packageName, input)
        }.onStart { emit(DependenciesUi()) }.flowOn(ioDispatcher)
        else -> flowOf(DependenciesUi(usedBy = emptyList()))
    }

    private fun computeDependencies(packageName: String, input: DependencyInput): DependenciesUi {
        val config = JsonConfig(
            templates = input.templates.toMutableMap(),
            ignoredPackagesForPresets = input.ignored.toMutableSet(),
        )
        val statuses = AppDependencyVisibility.statuses(
            caller = packageName,
            dependencies = input.graph.needs,
            appConfig = input.body,
            config = config,
            presetMembers = { source.smartListMembers(it).orEmpty() },
            isSystem = source::isSystem,
        )
        val needs = statuses.map { status ->
            DependencyRowUi(status.packageName, source.label(status.packageName), status.dependency.reasons, status.hidden)
        }
        val usedBy = input.graph.usedBy?.map { UsedByRowUi(it, source.label(it)) }
            ?.sortedWith { a, b -> collator.compare(a.label, b.label) }
        return DependenciesUi(needs, usedBy)
    }

    private data class Extras(
        val appInfo: AppInfo,
        val preview: PreviewState,
        val filterCount: Int?,
        val pendingMode: ModeChange?,
        val dependencies: DependenciesUi,
    )

    val state: StateFlow<AppDetailUiState> = combine(
        repository.config,
        combine(appInfo, preview, filterCount, pendingMode, dependencies, ::Extras),
        draftFlow,
    ) { config, extras, draftBody ->
        val body = draftBody ?: target.bodyOf(config)
        AppDetailUiState(
            target = target,
            environment = environment,
            loaded = true,
            body = body,
            label = extras.appInfo.label,
            installed = extras.appInfo.installed,
            outOfSync = editor.isOutOfSync(config),
            profileNames = config.profiles.keys.sortedWith(collator),
            lists = DetailLogic.listOptions(config, collator),
            appliedLists = body?.let { DetailLogic.appliedLists(it, config) }.orEmpty(),
            smartLists = smartListNames,
            settingTemplates = config.settingsTemplates.keys.sortedWith(collator),
            settingsPresets = settingsPresetNames,
            filterCount = extras.filterCount,
            preview = extras.preview,
            pendingMode = extras.pendingMode,
            bulkLabels = extras.appInfo.bulkLabels,
            bulkDirty = draftBody != null && bulkInitial?.let { !draftBody.sameSetupAs(it) } ?: false,
            dependencies = extras.dependencies,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppDetailUiState(target = target, environment = environment))

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events: Flow<DetailEvent> = _events.receiveAsFlow()

    init {
        if (draft != null && savedStateHandle != null) {
            viewModelScope.launch { draft.collect { savedStateHandle[KEY_BULK_DRAFT] = it.toString() } }
        }
    }

    // region Edit plumbing

    private suspend fun run(operation: DetailEditor.() -> EditResult<EditInfo>): EditResult<EditInfo> =
        writeMutex.withLock { withContext(ioDispatcher) { editor.operation() } }

    private fun edit(
        message: (EditInfo) -> List<UiText>,
        after: suspend (EditResult<EditInfo>) -> Unit = {},
        operation: DetailEditor.() -> EditResult<EditInfo>,
    ) {
        viewModelScope.launch {
            val result = run(operation)
            val info = (result as? EditResult.Success)?.value
            val parts = info?.let { message(it) + suffix(it) }.orEmpty()
            _events.send(DetailEvent.Edit(result, parts, info?.undoSteps ?: 1))
            after(result)
        }
    }

    private fun suffix(info: EditInfo): List<UiText> = buildList {
        if (info.syncedApps.isNotEmpty()) {
            add(UiText.Plural(R.plurals.app_detail_msg_synced, info.syncedApps.size, listOf(info.syncedApps.size)))
        }
        if (info.syncedDefaults) add(UiText.Res(R.string.app_detail_msg_defaults_synced))
        info.unlinkedFrom?.let { add(UiText.Res(R.string.app_detail_msg_defaults_unlinked, listOf(it))) }
    }

    private fun text(id: Int, vararg args: Any) = listOf(UiText.Res(id, args.toList()))

    // endregion

    // region Restriction

    /** App: restrict / remove restriction. Defaults: turn on / off. */
    fun setEnabled(enabled: Boolean) {
        val label = state.value.title.orEmpty()
        when {
            target is DetailTarget.Profile -> Unit
            enabled -> edit(
                message = {
                    if (target is DetailTarget.Defaults) {
                        text(R.string.app_detail_msg_defaults_on)
                    } else {
                        text(R.string.app_detail_msg_restricted, label)
                    }
                },
                after = { result ->
                    if (result is EditResult.Success && result.changed && target is DetailTarget.App) {
                        val body = target.bodyOf(repository.config.value)
                        if (DetailLogic.needsQuickSetup(body) && smartListNames.isNotEmpty()) {
                            _events.send(DetailEvent.QuickSetup(DetailLogic.quickSetupDefaults(smartListNames)))
                        }
                    }
                },
            ) { enable() }
            else -> edit(
                message = {
                    text(if (target is DetailTarget.Defaults) R.string.app_detail_msg_defaults_off else R.string.app_detail_msg_unrestricted)
                },
            ) { disable() }
        }
    }

    fun applyQuickSetup(smartLists: Collection<String>) {
        if (smartLists.isEmpty()) return
        edit({ text(R.string.app_detail_msg_lists_updated) }) { setSmartLists(smartLists) }
    }

    // endregion

    // region Mode

    /** Switches immediately when nothing is lost, otherwise asks for confirmation via [AppDetailUiState.pendingMode]. */
    fun requestMode(useWhitelist: Boolean) {
        val body = editor.body() ?: return
        if (body.useWhitelist == useWhitelist) return
        when (val preview = editor.previewMode(useWhitelist)) {
            is EditResult.Failure -> viewModelScope.launch { _events.send(DetailEvent.Edit(preview, emptyList())) }
            is EditResult.Success -> if (preview.value.needsConfirmation) {
                pendingMode.value = preview.value
            } else {
                setMode(useWhitelist)
            }
        }
    }

    fun confirmMode() {
        val change = pendingMode.value ?: return
        pendingMode.value = null
        setMode(change.useWhitelist)
    }

    fun dismissMode() {
        pendingMode.value = null
    }

    private fun setMode(useWhitelist: Boolean) = edit(
        message = {
            text(if (useWhitelist) R.string.app_detail_msg_mode_show_only else R.string.app_detail_msg_mode_hide)
        },
    ) { setMode(useWhitelist) }

    // endregion

    // region Options and lists

    fun setOption(option: DetailOption, value: Boolean) = edit(
        message = {
            buildList {
                add(UiText.Res(option.titleRes))
                add(UiText.Res(if (value) R.string.app_detail_msg_on else R.string.app_detail_msg_off))
                if (option.needsForceStop && target is DetailTarget.App) add(UiText.Res(R.string.app_detail_msg_force_stop))
            }
        },
    ) { edit { option.set(it, value) } }

    fun removeList(name: String) = edit({ text(R.string.app_detail_msg_removed, name) }) { removeList(name) }

    fun removeSmartList(name: String, displayName: String) {
        val current = editor.body()?.applyPresets ?: return
        edit({ text(R.string.app_detail_msg_removed, displayName) }) { setSmartLists(current - name) }
    }

    fun setLists(lists: List<String>, smartLists: Collection<String>) =
        edit({ text(R.string.app_detail_msg_lists_updated) }) { setLists(lists, smartLists) }

    /** Lists the "Add" sheet should show for the current mode. */
    fun listSheetItems(): List<ListSheetItem> {
        val current = state.value
        val body = current.body ?: return emptyList()
        return DetailLogic.listSheetItems(current.lists, body.useWhitelist, body.applyTemplates)
    }

    fun setAlsoHide(packages: Set<String>) {
        val body = editor.body() ?: return
        val alwaysShow = body.alwaysShow
        edit({ text(R.string.app_detail_msg_also_hide) }) { setExtraLists(packages, alwaysShow) }
    }

    fun setAlwaysShow(packages: Set<String>) {
        val body = editor.body() ?: return
        val alsoHide = body.alsoHide
        edit({ text(R.string.app_detail_msg_always_show) }) { setExtraLists(alsoHide, packages) }
    }

    /** Keeps the dependencies the app's setup hides visible to it ("Always show"). */
    fun alwaysShowHiddenDependencies() {
        val hidden = state.value.dependencies.hiddenNeeds
        if (hidden.isEmpty() || editor.body() == null) return
        edit({ info ->
            val count = (info.value as? Set<*>)?.size ?: hidden.size
            listOf(UiText.Plural(R.plurals.app_detail_msg_needs_shown, count, listOf(count)))
        }) { addToAlwaysShow(hidden) }
    }

    fun setSettingTemplates(names: Collection<String>) =
        edit({ text(R.string.app_detail_msg_shared_overrides) }) { setSettingTemplates(names) }

    fun setSettingsPresets(names: Collection<String>) =
        edit({ text(R.string.app_detail_msg_builtin_overrides) }) { setSettingsPresets(names) }

    fun setZygotePermissions(checkedNames: Set<String>) {
        val values = DetailLogic.zygoteValues(environment.zygotePermissions, checkedNames)
        edit(
            message = {
                buildList {
                    add(UiText.Res(R.string.app_detail_msg_zygote))
                    if (target is DetailTarget.App) add(UiText.Res(R.string.app_detail_msg_force_stop))
                }
            },
        ) { edit { it.restrictedZygotePermissions = values } }
    }

    // endregion

    // region Profiles

    fun linkProfile(name: String) = edit({ text(R.string.app_detail_msg_linked, name) }) { linkProfile(name) }

    fun detach() {
        val name = state.value.profileName ?: return
        edit({ text(R.string.app_detail_msg_unlinked, name) }) { detach() }
    }

    fun reapplyProfile() {
        val name = state.value.profileName ?: return
        edit({ text(R.string.app_detail_msg_reapplied, name) }) { reapplyProfile() }
    }

    /** Inline validation for "Save as new profile". */
    fun validateProfileName(name: String): UiText? = editor.validateProfileName(name)?.toUiText()

    fun saveAsProfile(name: String) =
        edit({ text(R.string.app_detail_msg_saved_profile, it.value as? String ?: name.trim()) }) { saveAsProfile(name) }

    // endregion

    // region Copy setup

    /** Counts for the review sheet; reads the current config without IPC. */
    fun previewCopy(to: Set<String>): EditResult<CopyPreview> = editor.previewCopy(to)

    fun copySetup(to: Set<String>, mode: CopyMode) = edit(
        message = { info ->
            val change = info.value as? CopyChange
            val count = change?.let { (it.replaced + it.merged).size } ?: to.size
            listOf(UiText.Plural(R.plurals.app_detail_msg_copied, count, listOf(count)))
        },
    ) { copySetup(to, mode) }

    // endregion

    // region Bulk setup

    /** Counts for the bulk review sheet; [excluded] are left out (risky apps the user skipped). */
    fun previewBulk(excluded: Set<String> = emptySet()): CopyPreview? = editor.previewBulk(excluded)

    /** Applies the draft to the selected apps (except [excluded]) in one undoable change. */
    fun applyBulk(mode: CopyMode, excluded: Set<String> = emptySet()) {
        if (target !is DetailTarget.Bulk) return
        viewModelScope.launch {
            val result = writeMutex.withLock { withContext(ioDispatcher) { editor.applyBulk(mode, excluded) } }
            val mapped: EditResult<CopyChange> = when (result) {
                is EditResult.Success -> EditResult.Success(
                    result.value.value as CopyChange,
                    result.detachedFromProfile,
                    result.changed,
                )
                is EditResult.Failure -> result
            }
            _events.send(DetailEvent.BulkApplied(mapped))
        }
    }

    /** Starts over from the initial draft. */
    fun discardBulkChanges() {
        val initial = bulkInitial ?: return
        draft?.value = initial.deepCopy()
    }

    // endregion

    // region Launch

    fun launch(forceStop: Boolean) {
        val pkg = state.value.packageName ?: return
        viewModelScope.launch {
            val users = withContext(ioDispatcher) { source.userIds(pkg) }.sorted()
            when (users.size) {
                0 -> _events.send(DetailEvent.LaunchFailed)
                1 -> launchAs(users.first(), forceStop)
                else -> _events.send(DetailEvent.ChooseUser(users, forceStop))
            }
        }
    }

    fun launchAs(userId: Int, forceStop: Boolean) {
        val pkg = state.value.packageName ?: return
        viewModelScope.launch {
            val ok = withContext(ioDispatcher) { source.launch(pkg, userId, forceStop) }
            if (!ok) _events.send(DetailEvent.LaunchFailed)
        }
    }

    // endregion

    /** Loads the per-app filter count; called whenever the screen resumes. */
    fun refreshFilterCount() {
        if (target !is DetailTarget.App) return
        viewModelScope.launch {
            val count = withContext(ioDispatcher) { source.filterCount(target.packageName) }
            filterCount.update { count }
        }
    }

    private companion object {
        const val KEY_BULK_DRAFT = "bulkDraft"
        const val KEY_BULK_INITIAL = "bulkInitial"

        fun parseConfig(json: String): AppConfig? = runCatching { AppConfig.parse(json) }.getOrNull()
    }
}
