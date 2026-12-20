package org.frknkrc44.hma_oss.ui.redesign.appdetail

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.app_presets.RootAppsPreset
import icu.nullptr.hidemyapplist.common.app_presets.XposedModulesPreset
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.applyMode
import org.frknkrc44.hma_oss.data.AppConfigEdits.deepCopy
import org.frknkrc44.hma_oss.data.AppConfigEdits.listsIncompatibleWith
import org.frknkrc44.hma_oss.data.AppConfigEdits.sameSetupAs
import org.frknkrc44.hma_oss.data.AppConfigEdits.setExtraLists
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigObjectKind
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyChange
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ModeChange
import kotlinx.coroutines.flow.MutableStateFlow

/** What the App detail editor edits; exactly one per screen. */
sealed interface DetailTarget {
    /** A restricted (or not yet restricted) app's own config (`scope` entry). */
    data class App(val packageName: String) : DetailTarget

    /** "Defaults for new apps" (`defaultConfig`); null config = off. */
    data object Defaults : DetailTarget

    /** The body of a profile; saving rewrites every linked app. */
    data class Profile(val name: String) : DetailTarget

    /**
     * Several apps set up together: edits only change an in-memory draft, which is applied to
     * [packageNames] at once with [DetailEditor.applyBulk].
     */
    data class Bulk(val packageNames: List<String>) : DetailTarget

    /**
     * The target's current config, or null when the app isn't restricted, defaults are off or the
     * profile is gone. Always null for [Bulk]: its body is the draft, not part of the config.
     */
    fun bodyOf(config: JsonConfig): AppConfig? = when (this) {
        is App -> config.scope[packageName]
        Defaults -> config.defaultConfig
        is Profile -> config.profiles[name]
        is Bulk -> null
    }

    /** Whether the target can be linked to a profile (profiles don't nest; drafts aren't linked). */
    val supportsProfileLink: Boolean get() = this is App || this is Defaults

    companion object {
        /** The target for the navigation arguments, or null unless exactly one is given. */
        fun fromArgs(
            packageName: String?,
            profileName: String?,
            editDefaults: Boolean,
            bulkPackages: Array<String>? = null,
        ): DetailTarget? {
            val given = listOf(packageName != null, profileName != null, editDefaults, bulkPackages != null).count { it }
            if (given != 1) return null
            return when {
                bulkPackages != null -> bulkPackages.distinct().takeIf { it.isNotEmpty() }?.let(::Bulk)
                editDefaults -> Defaults
                profileName != null -> Profile(profileName)
                else -> packageName?.let(::App)
            }
        }
    }
}

/**
 * Uniform outcome of a [DetailEditor] operation.
 *
 * @param syncedApps profile target: linked apps rewritten by the save
 * @param syncedDefaults profile target: whether "Defaults for new apps" was rewritten
 * @param unlinkedFrom defaults target: profile the defaults were unlinked from by the edit
 * @param undoSteps number of repository undo entries the operation created
 * @param value operation-specific value (e.g. the stored profile name, a [CopyChange])
 */
data class EditInfo(
    val syncedApps: Set<String> = emptySet(),
    val syncedDefaults: Boolean = false,
    val unlinkedFrom: String? = null,
    val undoSteps: Int = 1,
    val value: Any? = null,
)

/**
 * Edits a [DetailTarget] through [ConfigRepository].
 *
 * - [DetailTarget.App] uses the per-app repository operations (validation, automatic profile detach).
 * - [DetailTarget.Defaults] and [DetailTarget.Profile] apply the change to a draft copy of the
 *   current body and save it with `setDefaultConfig` / `updateProfile`. Editing linked defaults
 *   unlinks them, like apps.
 * - [DetailTarget.Bulk] only changes [draft] (nothing is saved, no undo entry: `undoSteps = 0`)
 *   until [applyBulk] writes it to every app in one undoable change.
 *
 * All operations are blocking (IPC): call them from a background dispatcher, one at a time.
 */
class DetailEditor(
    private val repository: ConfigRepository,
    val target: DetailTarget,
    private val draft: MutableStateFlow<AppConfig>? = null,
) {
    init {
        require((target is DetailTarget.Bulk) == (draft != null)) { "A draft is needed exactly for the bulk target" }
    }

    private fun config(): JsonConfig = repository.config.value

    /** The config edited by this editor: the draft for bulk setup, else the target's current body. */
    fun body(): AppConfig? = draft?.value ?: target.bodyOf(config())

    private fun <T> EditResult<T>.info(map: (T) -> EditInfo = { EditInfo() }): EditResult<EditInfo> = when (this) {
        is EditResult.Success -> EditResult.Success(map(value), detachedFromProfile, changed)
        is EditResult.Failure -> this
    }

    /** Applies [transform] to a copy of the target's config and saves it. */
    fun edit(transform: (AppConfig) -> Unit): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.editApp(target.packageName, transform).info()
        DetailTarget.Defaults -> editDefaults(transform)
        is DetailTarget.Profile -> editProfile(target.name, transform)
        is DetailTarget.Bulk -> editDraft(transform)
    }

    private fun editDraft(transform: (AppConfig) -> Unit): EditResult<EditInfo> {
        val flow = checkNotNull(draft)
        val current = flow.value
        val next = current.deepCopy()
        transform(next)
        next.profile = null
        val changed = !next.sameSetupAs(current)
        if (changed) flow.value = next
        return EditResult.Success(EditInfo(undoSteps = 0), changed = changed)
    }

    private fun editDefaults(transform: (AppConfig) -> Unit): EditResult<EditInfo> {
        repository.refresh()
        val current = config().defaultConfig ?: return EditResult.Failure(ConfigError.NotRestricted(""))
        val draft = current.deepCopy()
        transform(draft)
        val unlinked = current.profile?.takeIf { !draft.sameSetupAs(current) }
        if (unlinked != null) draft.profile = null
        return repository.setDefaultConfig(draft).info { EditInfo(unlinkedFrom = unlinked) }
    }

    private fun editProfile(name: String, transform: (AppConfig) -> Unit): EditResult<EditInfo> {
        repository.refresh()
        val body = config().profiles[name]
            ?: return EditResult.Failure(ConfigError.NotFound(ConfigObjectKind.PROFILE, name))
        val draft = body.deepCopy()
        transform(draft)
        draft.profile = null
        return repository.updateProfile(name, draft).info {
            EditInfo(syncedApps = it.updatedApps, syncedDefaults = it.defaultConfigUpdated)
        }
    }

    // region Restriction

    /** App: restricts it from the defaults. Defaults: turns them on with an empty config. */
    fun enable(): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.restrict(target.packageName).info()
        DetailTarget.Defaults -> repository.setDefaultConfig(AppConfig()).info()
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    /** App: removes its config. Defaults: turns them off. */
    fun disable(): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.unrestrict(listOf(target.packageName)).info()
        DetailTarget.Defaults -> repository.setDefaultConfig(null).info()
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    // endregion

    // region Mode and lists

    fun previewMode(useWhitelist: Boolean): EditResult<ModeChange> = when (target) {
        is DetailTarget.App -> repository.previewSetMode(target.packageName, useWhitelist)
        else -> {
            val body = body()
            if (body == null) {
                EditResult.Failure(missingError())
            } else {
                EditResult.Success(DetailLogic.modeChange(body, useWhitelist, config().templates), changed = false)
            }
        }
    }

    fun setMode(useWhitelist: Boolean): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.setMode(target.packageName, useWhitelist).info()
        else -> {
            val templates = config().templates
            edit { it.applyMode(useWhitelist, templates) }
        }
    }

    fun removeList(name: String): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.removeList(target.packageName, name).info()
        else -> edit { it.applyTemplates.remove(name) }
    }

    fun setSmartLists(names: Collection<String>): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.setPresets(target.packageName, names).info()
        else -> edit { it.applyPresets = names.toMutableSet() }
    }

    /**
     * Makes the target use exactly [lists] and [smartLists] in one change. Lists already applied
     * keep their order; new ones are appended.
     */
    fun setLists(lists: Collection<String>, smartLists: Collection<String>): EditResult<EditInfo> {
        val body = body() ?: return EditResult.Failure(missingError())
        val wanted = lists.toSet()
        val added = lists.filter { it !in body.applyTemplates }
        val removed = body.applyTemplates.filter { it !in wanted }
        val smartChanged = smartLists.toSet() != body.applyPresets
        val transform: (AppConfig) -> Unit = { app ->
            app.applyTemplates.removeAll(removed.toSet())
            app.applyTemplates.addAll(added)
            app.applyPresets = smartLists.toMutableSet()
        }
        return when {
            added.isEmpty() && removed.isEmpty() && !smartChanged -> EditResult.Success(EditInfo(), changed = false)
            target !is DetailTarget.App -> edit(transform)
            removed.isEmpty() && !smartChanged -> repository.addLists(listOf(target.packageName), added).info()
            added.isEmpty() && removed.isEmpty() -> repository.setPresets(target.packageName, smartLists).info()
            else -> repository.editApp(target.packageName, transform).info()
        }
    }

    fun setExtraLists(alsoHide: Collection<String>, alwaysShow: Collection<String>): EditResult<EditInfo> =
        when (target) {
            is DetailTarget.App -> repository.setExtraLists(target.packageName, alsoHide, alwaysShow).info()
            else -> {
                val conflicts = alsoHide.toSet() intersect alwaysShow.toSet()
                if (conflicts.isNotEmpty()) {
                    EditResult.Failure(ConfigError.ConflictingExtraLists(conflicts))
                } else {
                    edit { it.setExtraLists(alsoHide, alwaysShow) }
                }
            }
        }

    /** Adds [packages] to "Always show" (removing them from "Also hide"); [EditInfo.value] = packages added. */
    fun addToAlwaysShow(packages: Collection<String>): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.addToAlwaysShow(target.packageName, packages).info { EditInfo(value = it) }
        else -> edit { it.setExtraLists(it.alsoHide - packages.toSet(), it.alwaysShow + packages) }
    }

    fun setSettingTemplates(names: Collection<String>): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.setSettingTemplates(target.packageName, names).info()
        else -> edit { it.applySettingTemplates = names.toMutableSet() }
    }

    fun setSettingsPresets(names: Collection<String>): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.setSettingsPresets(target.packageName, names).info()
        else -> edit { it.applySettingsPresets = names.toMutableSet() }
    }

    // endregion

    // region Profile link (apps and defaults)

    fun isOutOfSync(config: JsonConfig): Boolean = when (target) {
        is DetailTarget.App -> ConfigRepository.outOfSync(config, target.packageName)
        DetailTarget.Defaults -> DetailLogic.defaultsOutOfSync(config)
        is DetailTarget.Profile, is DetailTarget.Bulk -> false
    }

    /** Replaces the setup with the profile's (restricting the app if needed). */
    fun linkProfile(name: String): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.linkProfile(listOf(target.packageName), name).info()
        DetailTarget.Defaults -> repository.setDefaultConfig(AppConfig(profile = name)).info()
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    /** Clears the link and keeps the current values. */
    fun detach(): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.detach(target.packageName).info()
        DetailTarget.Defaults -> {
            repository.refresh()
            val current = config().defaultConfig
            if (current == null) {
                EditResult.Success(EditInfo(), changed = false)
            } else {
                repository.setDefaultConfig(current.deepCopy().apply { profile = null }).info()
            }
        }
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    /** Rewrites the target with its profile's current body. */
    fun reapplyProfile(): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.reapplyProfile(target.packageName).info()
        DetailTarget.Defaults -> {
            val name = config().defaultConfig?.profile
            if (name == null) {
                EditResult.Success(EditInfo(), changed = false)
            } else {
                repository.setDefaultConfig(AppConfig(profile = name)).info()
            }
        }
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    /** Creates a profile from the current setup and links the target to it. Value = stored name. */
    fun saveAsProfile(name: String): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.createProfileFromApp(name, target.packageName).info { EditInfo(value = it) }
        DetailTarget.Defaults -> {
            val body = config().defaultConfig
            if (body == null) {
                EditResult.Failure(missingError())
            } else {
                when (val created = repository.createProfile(name, body)) {
                    is EditResult.Failure -> created
                    is EditResult.Success -> when (val linked = repository.setDefaultConfig(AppConfig(profile = created.value))) {
                        // The profile exists but isn't linked; keep it (Undo of the snackbar isn't offered).
                        is EditResult.Failure -> linked
                        is EditResult.Success ->
                            EditResult.Success(EditInfo(undoSteps = if (linked.changed) 2 else 1, value = created.value))
                    }
                }
            }
        }
        is DetailTarget.Profile, is DetailTarget.Bulk -> EditResult.Success(EditInfo(), changed = false)
    }

    fun validateProfileName(name: String): ConfigError? = repository.validateProfileName(name)

    // endregion

    // region Copy setup (apps)

    fun previewCopy(to: Collection<String>): EditResult<CopyPreview> = when (target) {
        is DetailTarget.App -> repository.previewCopySetup(target.packageName, to)
        else -> EditResult.Failure(missingError())
    }

    fun copySetup(to: Collection<String>, mode: CopyMode): EditResult<EditInfo> = when (target) {
        is DetailTarget.App -> repository.copySetup(target.packageName, to, mode).info { EditInfo(value = it) }
        else -> EditResult.Failure(missingError())
    }

    // endregion

    // region Bulk setup

    /** Counts for the review sheet of [applyBulk]; reads the current config without IPC. */
    fun previewBulk(excluded: Set<String> = emptySet()): CopyPreview? =
        (target as? DetailTarget.Bulk)?.let { repository.previewApplySetup(it.packageNames - excluded) }

    /** Writes the draft to the bulk target's apps (except [excluded]) in one undoable change. Value = [CopyChange]. */
    fun applyBulk(mode: CopyMode, excluded: Set<String> = emptySet()): EditResult<EditInfo> {
        val bulk = target as? DetailTarget.Bulk ?: return EditResult.Failure(missingError())
        val setup = checkNotNull(draft).value
        return repository.applySetup(setup, bulk.packageNames - excluded, mode).info { EditInfo(value = it) }
    }

    // endregion

    private fun missingError(): ConfigError = when (target) {
        is DetailTarget.App -> ConfigError.NotRestricted(target.packageName)
        DetailTarget.Defaults, is DetailTarget.Bulk -> ConfigError.NotRestricted("")
        is DetailTarget.Profile -> ConfigError.NotFound(ConfigObjectKind.PROFILE, target.name)
    }
}

/** A user list as offered by the "Add" sheet. */
data class ListOption(val name: String, val isWhitelist: Boolean, val memberCount: Int)

/** One row of the "Add" sheet. [compatible] = the list type matches the current mode. */
data class ListSheetItem(
    val name: String,
    val isWhitelist: Boolean,
    val memberCount: Int,
    val compatible: Boolean,
    val checked: Boolean,
)

/** Pure helpers of the App detail screen. */
object DetailLogic {
    /** Same consequences as `ConfigRepository.setMode` for draft targets. */
    fun modeChange(body: AppConfig, useWhitelist: Boolean, templates: Map<String, JsonConfig.Template>): ModeChange {
        if (body.useWhitelist == useWhitelist) return ModeChange("", useWhitelist, emptySet(), 0, 0)
        return ModeChange(
            packageName = "",
            useWhitelist = useWhitelist,
            removedLists = body.listsIncompatibleWith(useWhitelist, templates),
            alsoHideCount = body.alsoHide.size,
            alwaysShowCount = body.alwaysShow.size,
        )
    }

    fun defaultsOutOfSync(config: JsonConfig): Boolean {
        val defaults = config.defaultConfig ?: return false
        val body = config.profiles[defaults.profile ?: return false] ?: return false
        return !defaults.sameSetupAs(body)
    }

    fun listOptions(config: JsonConfig, collator: Comparator<in String>): List<ListOption> =
        config.templates.entries
            .map { (name, template) -> ListOption(name, template.isWhitelist, template.appList.size) }
            .sortedWith(compareBy(collator) { it.name })

    /** Applied lists that still exist, in applied order. */
    fun appliedLists(body: AppConfig, config: JsonConfig): List<ListOption> =
        body.applyTemplates.mapNotNull { name ->
            config.templates[name]?.let { ListOption(name, it.isWhitelist, it.appList.size) }
        }

    /** Compatible lists first, then lists of the other type (shown disabled); applied lists checked. */
    fun listSheetItems(options: List<ListOption>, useWhitelist: Boolean, applied: Set<String>): List<ListSheetItem> {
        val items = options.map {
            ListSheetItem(it.name, it.isWhitelist, it.memberCount, it.isWhitelist == useWhitelist, it.name in applied)
        }
        return items.filter { it.compatible } + items.filterNot { it.compatible }
    }

    /**
     * Lists to save from the sheet's checked set: incompatible lists can only be unchecked
     * (they're dropped), compatible ones follow the selection.
     */
    fun sheetResult(items: List<ListSheetItem>, checked: Set<String>, applied: Collection<String>): List<String> {
        val allowed = items.filter { it.compatible }.mapTo(hashSetOf()) { it.name }
        val kept = applied.filter { it in checked && it in allowed }
        val added = items.filter { it.compatible && it.name in checked && it.name !in applied }.map { it.name }
        return kept + added
    }

    /** Smart lists pre-checked by the quick setup sheet: root apps and Xposed modules, when available. */
    fun quickSetupDefaults(available: Collection<String>): List<String> =
        QUICK_SETUP_SMART_LISTS.filter { it in available }

    /** Whether the quick setup sheet should be offered after restricting an app with [body]. */
    fun needsQuickSetup(body: AppConfig?): Boolean =
        body != null && body.applyTemplates.isEmpty() && body.applyPresets.isEmpty() && body.profile == null

    fun isRisky(packageName: String, bypass: Boolean, risky: Collection<String>): Boolean = !bypass && packageName in risky

    /**
     * Starting point of a bulk setup: the shared setup when every app is restricted with an
     * identical setup (ignoring profile links), else an empty config.
     */
    fun bulkInitialDraft(config: JsonConfig, packageNames: Collection<String>): AppConfig {
        val configs = packageNames.map { config.scope[it] ?: return AppConfig() }
        val first = configs.firstOrNull() ?: return AppConfig()
        if (configs.any { !it.sameSetupAs(first) }) return AppConfig()
        return first.deepCopy().apply { profile = null }
    }

    /** Names of the zygote permissions (GID pairs) currently restricted, for the multi-select sheet. */
    fun zygoteChecked(names: Map<String, Int>, restricted: Collection<Int>): Set<String> =
        names.filterValues { it in restricted }.keys

    fun zygoteValues(names: Map<String, Int>, checked: Set<String>): List<Int> =
        names.filterKeys { it in checked }.values.toList()

    private val QUICK_SETUP_SMART_LISTS = listOf(RootAppsPreset.NAME, XposedModulesPreset.NAME)
}
