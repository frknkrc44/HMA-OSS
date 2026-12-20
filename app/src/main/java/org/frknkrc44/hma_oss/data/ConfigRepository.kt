package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.AppConfigEdits.applyMode
import org.frknkrc44.hma_oss.data.AppConfigEdits.deepCopy
import org.frknkrc44.hma_oss.data.AppConfigEdits.listsIncompatibleWith
import org.frknkrc44.hma_oss.data.AppConfigEdits.materializeProfile
import org.frknkrc44.hma_oss.data.AppConfigEdits.mergeFrom
import org.frknkrc44.hma_oss.data.AppConfigEdits.sameSetupAs
import org.frknkrc44.hma_oss.data.AppConfigEdits.setExtraLists

/**
 * Intent-level, undoable edits of the persisted [JsonConfig] for the redesigned UI.
 *
 * Every mutation reads a fresh copy from the [ConfigStore], applies the change on that copy,
 * validates it, persists it and then publishes a new snapshot on [config]. The previous
 * state is pushed on a bounded undo stack (only when something actually changed).
 *
 * Operations are synchronous and perform IPC in production (the store writes through the
 * service), so call them from a background dispatcher.
 *
 * Per-app edits on an app linked to a profile clear the link (values are kept) and report
 * the app in [EditResult.Success.detachedFromProfile]; profile edits go through
 * [updateProfile], which rewrites every linked app.
 *
 * Changes made outside this repository (legacy screens writing through `ConfigManager`) are
 * detected on the next operation or [refresh]; the undo stack is cleared in that case because
 * a snapshot would revert them.
 */
class ConfigRepository(
    private val store: ConfigStore,
    private val appPresetNames: () -> Set<String> = { emptySet() },
    private val settingsPresetNames: () -> Set<String> = { emptySet() },
    private val isWritable: () -> Boolean = { true },
    private val undoLimit: Int = DEFAULT_UNDO_LIMIT,
) {
    private val lock = Any()
    private val undoStack = ArrayDeque<String>()
    private var lastJson: String

    private val _config: MutableStateFlow<JsonConfig>
    private val _canUndo = MutableStateFlow(false)

    /**
     * Latest persisted config. Each emission is a fresh deep copy that is never mutated
     * afterwards; treat it as read-only.
     */
    val config: StateFlow<JsonConfig>

    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    init {
        val initial = store.read()
        lastJson = initial.toString()
        _config = MutableStateFlow(initial)
        config = _config.asStateFlow()
    }

    // region Infrastructure

    private class EditException(val error: ConfigError) : Exception(null, null, false, false)

    private class Tx(val config: JsonConfig) {
        val detached = linkedSetOf<String>()
    }

    private fun fail(error: ConfigError): Nothing = throw EditException(error)

    private fun <T> mutate(block: Tx.() -> T): EditResult<T> = synchronized(lock) {
        if (!isWritable()) return EditResult.Failure(ConfigError.ReadOnly)

        val current = store.read()
        val currentJson = current.toString()
        syncExternal(current, currentJson)

        val tx = Tx(JsonConfig.parse(currentJson))
        val value = try {
            tx.block()
        } catch (e: EditException) {
            return EditResult.Failure(e.error)
        }

        validate(tx.config, before = current)?.let { return EditResult.Failure(it) }

        if (tx.config.toString() == currentJson) {
            return EditResult.Success(value, tx.detached, changed = false)
        }

        store.write(tx.config)
        pushUndo(currentJson)
        publish(store.read())

        EditResult.Success(value, tx.detached)
    }

    /** Clears the undo stack when the stored config was changed outside this repository. */
    private fun syncExternal(current: JsonConfig, currentJson: String) {
        if (currentJson != lastJson) {
            clearUndoLocked()
            lastJson = currentJson
            _config.value = current
        }
    }

    private fun publish(saved: JsonConfig) {
        lastJson = saved.toString()
        _config.value = saved
    }

    private fun pushUndo(json: String) {
        undoStack.addLast(json)
        while (undoStack.size > undoLimit) undoStack.removeFirst()
        _canUndo.value = true
    }

    private fun clearUndoLocked() {
        undoStack.clear()
        _canUndo.value = false
    }

    /**
     * Rejects edits that leave a list or settings template empty. Entries that were already
     * empty in [before] (saved by legacy screens, "Clear uninstalled" or a restore; the service
     * drops them on its next write) are tolerated so they don't block unrelated edits.
     */
    private fun validate(config: JsonConfig, before: JsonConfig): ConfigError? {
        config.templates.entries
            .firstOrNull { it.value.appList.isEmpty() && before.templates[it.key]?.appList?.isEmpty() != true }
            ?.let { return ConfigError.EmptyMembers(it.key) }
        config.settingsTemplates.entries
            .firstOrNull { it.value.settingsList.isEmpty() && before.settingsTemplates[it.key]?.settingsList?.isEmpty() != true }
            ?.let { return ConfigError.EmptyMembers(it.key) }
        // Profiles don't nest
        config.profiles.values.forEach { it.profile = null }
        return null
    }

    private fun Tx.requireApp(packageName: String): AppConfig =
        config.scope[packageName] ?: fail(ConfigError.NotRestricted(packageName))

    private fun Tx.requireList(name: String): JsonConfig.Template =
        config.templates[name] ?: fail(ConfigError.NotFound(ConfigObjectKind.LIST, name))

    private fun Tx.requireSettingsTemplate(name: String): JsonConfig.SettingsTemplate =
        config.settingsTemplates[name] ?: fail(ConfigError.NotFound(ConfigObjectKind.SETTINGS_TEMPLATE, name))

    private fun Tx.requireProfile(name: String): AppConfig =
        config.profiles[name] ?: fail(ConfigError.NotFound(ConfigObjectKind.PROFILE, name))

    /**
     * Applies [edit] to a restricted app and detaches it from its profile when the
     * setup changed.
     */
    private fun <T> Tx.editApp(packageName: String, edit: (AppConfig) -> T): T {
        val app = requireApp(packageName)
        val before = app.deepCopy()
        val value = edit(app)
        detachIfChanged(packageName, before, app)
        return value
    }

    private fun Tx.detachIfChanged(packageName: String, before: AppConfig, after: AppConfig) {
        if (after.profile != null && after.profile == before.profile && !after.sameSetupAs(before)) {
            after.profile = null
            detached.add(packageName)
        }
    }

    /**
     * A new config for an unrestricted app: [base], else "Defaults for new apps", else an
     * empty config. A profile link of the base is materialized from the current profile body.
     */
    private fun Tx.newAppConfig(base: AppConfig? = null, useWhitelist: Boolean? = null): AppConfig {
        val source = base ?: config.defaultConfig ?: AppConfig()
        val linked = source.profile?.let { name -> config.profiles[name]?.let { materializeProfile(name, it) } }
        val created = linked ?: source.deepCopy().apply { profile = null }
        if (useWhitelist != null && created.useWhitelist != useWhitelist) {
            created.applyMode(useWhitelist, config.templates)
            created.profile = null
        }
        return created
    }

    private fun normalizeName(name: String): String = name.trim()

    private fun validateName(name: String, existing: Set<String>, currentName: String?): ConfigError? {
        val trimmed = normalizeName(name)
        return when {
            trimmed.isEmpty() -> ConfigError.BlankName
            trimmed != currentName && trimmed in existing -> ConfigError.DuplicateName(trimmed)
            else -> null
        }
    }

    private fun Tx.requireValidName(name: String, existing: Set<String>, currentName: String? = null): String {
        validateName(name, existing, currentName)?.let { fail(it) }
        return normalizeName(name)
    }

    /** Every AppConfig holding references: scope entries, profile bodies and defaults. */
    private fun JsonConfig.allAppConfigs(): Sequence<AppConfig> =
        scope.values.asSequence() + profiles.values.asSequence() + listOfNotNull(defaultConfig).asSequence()

    private fun <V> MutableMap<String, V>.renameKey(oldName: String, newName: String) {
        val entries = entries.map { (k, v) -> (if (k == oldName) newName else k) to v }
        clear()
        entries.forEach { (k, v) -> put(k, v) }
    }

    private fun MutableSet<String>.replaceElement(oldName: String, newName: String) {
        if (remove(oldName)) add(newName)
    }

    // endregion

    // region Undo and reload

    /** Restores the state before the last operation. */
    fun undo(): EditResult<Unit> = synchronized(lock) {
        if (!isWritable()) return EditResult.Failure(ConfigError.ReadOnly)

        val current = store.read()
        syncExternal(current, current.toString())

        val snapshot = undoStack.removeLastOrNull()
            ?: return EditResult.Failure(ConfigError.NothingToUndo)
        _canUndo.value = undoStack.isNotEmpty()

        store.write(JsonConfig.parse(snapshot))
        publish(store.read())
        EditResult.Success(Unit)
    }

    fun clearUndo() = synchronized(lock) { clearUndoLocked() }

    /** Re-reads the store (e.g. after legacy screens edited the config). */
    fun refresh() = synchronized(lock) {
        val current = store.read()
        syncExternal(current, current.toString())
    }

    /** Reloads the config from the service config file and clears the undo stack. */
    fun reloadFromService() = synchronized(lock) {
        store.reload()
        clearUndoLocked()
        publish(store.read())
    }

    // endregion

    // region Apps

    /**
     * Enables hiding for [packageNames] that are not restricted yet, using [base], else
     * "Defaults for new apps", else an empty config.
     */
    fun restrict(packageNames: Collection<String>, base: AppConfig? = null): EditResult<BulkChange> = mutate {
        val changed = linkedSetOf<String>()
        val unchanged = linkedSetOf<String>()
        packageNames.forEach { pkg ->
            if (pkg in config.scope) {
                unchanged.add(pkg)
            } else {
                config.scope[pkg] = newAppConfig(base)
                changed.add(pkg)
            }
        }
        BulkChange(changed, unchanged)
    }

    fun restrict(packageName: String, base: AppConfig? = null) = restrict(listOf(packageName), base)

    fun unrestrict(packageNames: Collection<String>): EditResult<BulkChange> = mutate {
        val changed = linkedSetOf<String>()
        val unchanged = linkedSetOf<String>()
        packageNames.forEach { pkg ->
            if (config.scope.remove(pkg) != null) changed.add(pkg) else unchanged.add(pkg)
        }
        BulkChange(changed, unchanged)
    }

    /**
     * Stores an independent copy of [appConfig] as-is (the profile link included).
     * Fails when it links a missing profile.
     */
    fun setAppConfig(packageName: String, appConfig: AppConfig): EditResult<Unit> = mutate {
        appConfig.profile?.let { requireProfile(it) }
        config.scope[packageName] = appConfig.deepCopy()
    }

    /** Applies [transform] to a copy of a restricted app's config (e.g. Advanced switches). */
    fun editApp(packageName: String, transform: (AppConfig) -> Unit): EditResult<Unit> = mutate {
        editApp(packageName) { transform(it) }
    }

    fun previewSetMode(packageName: String, useWhitelist: Boolean): EditResult<ModeChange> {
        val current = config.value
        val app = current.scope[packageName]
            ?: return EditResult.Failure(ConfigError.NotRestricted(packageName))
        return EditResult.Success(modeChangeOf(packageName, app, useWhitelist, current.templates), changed = false)
    }

    private fun modeChangeOf(
        packageName: String,
        app: AppConfig,
        useWhitelist: Boolean,
        templates: Map<String, JsonConfig.Template>,
    ): ModeChange {
        if (app.useWhitelist == useWhitelist) return ModeChange(packageName, useWhitelist, emptySet(), 0, 0)
        return ModeChange(
            packageName = packageName,
            useWhitelist = useWhitelist,
            removedLists = app.listsIncompatibleWith(useWhitelist, templates),
            alsoHideCount = app.alsoHide.size,
            alwaysShowCount = app.alwaysShow.size,
        )
    }

    /** Switches the mode; see [AppConfigEdits.applyMode] for the consequences. */
    fun setMode(packageName: String, useWhitelist: Boolean): EditResult<ModeChange> = mutate {
        editApp(packageName) { app ->
            val change = modeChangeOf(packageName, app, useWhitelist, config.templates)
            app.applyMode(useWhitelist, config.templates)
            change
        }
    }

    /**
     * Applies lists to apps. Unrestricted apps get a config first, in the lists' mode when
     * they all share one. Lists whose type does not match an app's mode are skipped.
     */
    fun addLists(packageNames: Collection<String>, listNames: Collection<String>): EditResult<AddListsChange> = mutate {
        val lists = listNames.associateWith { requireList(it) }
        val commonMode = lists.values.map { it.isWhitelist }.distinct().singleOrNull()

        val added = linkedMapOf<String, Set<String>>()
        val created = linkedSetOf<String>()
        val incompatible = linkedMapOf<String, Set<String>>()

        packageNames.forEach { pkg ->
            if (pkg !in config.scope) {
                config.scope[pkg] = newAppConfig(useWhitelist = commonMode)
                created.add(pkg)
            }
            editApp(pkg) { app ->
                val (compatible, skipped) = lists.keys.partition { lists.getValue(it).isWhitelist == app.useWhitelist }
                val newOnes = compatible.filterTo(linkedSetOf()) { app.applyTemplates.add(it) }
                if (newOnes.isNotEmpty()) added[pkg] = newOnes
                if (skipped.isNotEmpty()) incompatible[pkg] = skipped.toSet()
            }
        }
        AddListsChange(added, created, incompatible)
    }

    /** @return whether the list was applied */
    fun removeList(packageName: String, listName: String): EditResult<Boolean> = mutate {
        editApp(packageName) { it.applyTemplates.remove(listName) }
    }

    /** Sets "Also hide" / "Always show"; see [AppConfigEdits] for the raw field mapping. */
    fun setExtraLists(
        packageName: String,
        alsoHide: Collection<String>,
        alwaysShow: Collection<String>,
    ): EditResult<Unit> = mutate {
        val conflicts = alsoHide.toSet() intersect alwaysShow.toSet()
        if (conflicts.isNotEmpty()) fail(ConfigError.ConflictingExtraLists(conflicts))
        editApp(packageName) { it.setExtraLists(alsoHide, alwaysShow) }
    }

    /**
     * Adds [packages] to the app's "Always show" and removes them from its "Also hide" (e.g. to
     * keep the apps it needs visible).
     *
     * @return the packages that were not in "Always show" before
     */
    fun addToAlwaysShow(packageName: String, packages: Collection<String>): EditResult<Set<String>> = mutate {
        editApp(packageName) { app ->
            val shown = app.alwaysShow
            val added = packages.filterTo(linkedSetOf()) { it !in shown && it != packageName }
            app.setExtraLists(app.alsoHide - added, shown + added)
            added
        }
    }

    /** Sets the applied smart lists (app presets). */
    fun setPresets(packageName: String, presetNames: Collection<String>): EditResult<Unit> = mutate {
        val known = appPresetNames()
        presetNames.firstOrNull { it !in known }?.let { fail(ConfigError.NotFound(ConfigObjectKind.SMART_LIST, it)) }
        editApp(packageName) { it.applyPresets = presetNames.toMutableSet() }
    }

    /** Sets the applied built-in setting overrides (settings presets). */
    fun setSettingsPresets(packageName: String, presetNames: Collection<String>): EditResult<Unit> = mutate {
        val known = settingsPresetNames()
        presetNames.firstOrNull { it !in known }
            ?.let { fail(ConfigError.NotFound(ConfigObjectKind.SETTINGS_PRESET, it)) }
        editApp(packageName) { it.applySettingsPresets = presetNames.toMutableSet() }
    }

    /** Sets the applied shared setting overrides (settings templates). */
    fun setSettingTemplates(packageName: String, templateNames: Collection<String>): EditResult<Unit> = mutate {
        templateNames.forEach { requireSettingsTemplate(it) }
        editApp(packageName) { it.applySettingTemplates = templateNames.toMutableSet() }
    }

    /** Sets the per-app setting overrides. */
    fun setExtraSettings(packageName: String, items: Collection<ReplacementItem>): EditResult<Unit> = mutate {
        editApp(packageName) { it.extraSettings = JsonConfig.SettingsTemplate(items.toMutableSet()) }
    }

    fun previewCopySetup(from: String, to: Collection<String>): EditResult<CopyPreview> {
        val current = config.value
        if (from !in current.scope) return EditResult.Failure(ConfigError.NotRestricted(from))
        val targets = to.filter { it != from }
        val (restricted, fresh) = targets.partition { it in current.scope }
        return EditResult.Success(
            CopyPreview(
                newApps = fresh.toSet(),
                alreadyRestricted = restricted.toSet(),
                linkedTargets = restricted.filterTo(linkedSetOf()) { current.scope.getValue(it).profile != null },
            ),
            changed = false,
        )
    }

    /**
     * Copies the setup of [from] to [to] ([from] itself is ignored).
     *
     * - [CopyMode.REPLACE] and unrestricted targets: independent copy, profile link included.
     * - [CopyMode.MERGE] on restricted targets: see [AppConfigEdits.mergeFrom].
     */
    fun copySetup(from: String, to: Collection<String>, mode: CopyMode = CopyMode.MERGE): EditResult<CopyChange> = mutate {
        val source = requireApp(from).deepCopy()
        applySetupTo(source, to.filter { it != from }, mode)
    }

    /** Counts for reviewing [applySetup]; reads the current config without IPC. */
    fun previewApplySetup(to: Collection<String>): CopyPreview {
        val current = config.value
        val (restricted, fresh) = to.distinct().partition { it in current.scope }
        return CopyPreview(
            newApps = fresh.toSet(),
            alreadyRestricted = restricted.toSet(),
            linkedTargets = restricted.filterTo(linkedSetOf()) { current.scope.getValue(it).profile != null },
        )
    }

    /**
     * Applies an arbitrary [setup] (e.g. a draft edited for several apps at once) to [to] in one
     * undoable change, with the same rules as [copySetup]. Fails when it links a missing profile.
     */
    fun applySetup(setup: AppConfig, to: Collection<String>, mode: CopyMode = CopyMode.MERGE): EditResult<CopyChange> = mutate {
        setup.profile?.let { requireProfile(it) }
        applySetupTo(setup.deepCopy(), to.distinct(), mode)
    }

    /**
     * Shared by [copySetup] and [applySetup]. Replaced targets that lose their profile link are
     * reported as detached, like merged targets whose setup changed.
     */
    private fun Tx.applySetupTo(source: AppConfig, targets: Collection<String>, mode: CopyMode): CopyChange {
        val replaced = linkedSetOf<String>()
        val merged = linkedSetOf<String>()
        val skipped = linkedMapOf<String, Set<String>>()

        targets.forEach { pkg ->
            val previous = config.scope[pkg]
            if (mode == CopyMode.REPLACE || previous == null) {
                config.scope[pkg] = source.deepCopy()
                if (previous?.profile != null && previous.profile != source.profile) detached.add(pkg)
                replaced.add(pkg)
            } else {
                editApp(pkg) { app ->
                    val skippedLists = app.mergeFrom(source, config.templates)
                    if (skippedLists.isNotEmpty()) skipped[pkg] = skippedLists
                }
                merged.add(pkg)
            }
        }
        return CopyChange(replaced, merged, skipped)
    }

    fun setDefaultConfig(appConfig: AppConfig?): EditResult<Unit> = mutate {
        config.defaultConfig = appConfig?.let { cfg ->
            val linked = cfg.profile?.let { materializeProfile(it, requireProfile(it)) }
            linked ?: cfg.deepCopy()
        }
    }

    fun setIgnoredPackagesForPresets(packageNames: Collection<String>): EditResult<Unit> = mutate {
        config.ignoredPackagesForPresets.clear()
        config.ignoredPackagesForPresets.addAll(packageNames)
    }

    // endregion

    // region Lists (app templates)

    /** Inline validation for list names; [currentName] is the name being renamed. */
    fun validateListName(name: String, currentName: String? = null): ConfigError? =
        validateName(name, config.value.templates.keys, currentName)

    /** @return the stored (trimmed) name */
    fun createList(name: String, isWhitelist: Boolean, members: Collection<String>): EditResult<String> = mutate {
        val validName = requireValidName(name, config.templates.keys)
        if (members.isEmpty()) fail(ConfigError.EmptyMembers(validName))
        config.templates[validName] = JsonConfig.Template(isWhitelist, members.toSet())
        validName
    }

    /** Renames a list and every reference (apps, profiles, defaults). */
    fun renameList(oldName: String, newName: String): EditResult<String> = mutate {
        requireList(oldName)
        val validName = requireValidName(newName, config.templates.keys, oldName)
        if (validName != oldName) {
            config.templates.renameKey(oldName, validName)
            config.allAppConfigs().forEach { it.applyTemplates.replaceElement(oldName, validName) }
        }
        validName
    }

    /** Copies the list members and type; the copy is not applied anywhere. */
    fun duplicateList(name: String, newName: String): EditResult<String> = mutate {
        val list = requireList(name)
        val validName = requireValidName(newName, config.templates.keys)
        config.templates[validName] = JsonConfig.Template(list.isWhitelist, list.appList.toSet())
        validName
    }

    /** Deletes a list and every reference; @return where it was used */
    fun deleteList(name: String): EditResult<Usage> = mutate {
        requireList(name)
        val usage = usageOf(config) { it.applyTemplates.contains(name) }
        config.templates.remove(name)
        config.allAppConfigs().forEach { it.applyTemplates.remove(name) }
        usage
    }

    fun setListMembers(name: String, members: Collection<String>): EditResult<Unit> = mutate {
        val list = requireList(name)
        if (members.isEmpty()) fail(ConfigError.EmptyMembers(name))
        config.templates[name] = JsonConfig.Template(list.isWhitelist, members.toSet())
    }

    /**
     * Makes exactly [users] use the list. Unrestricted users get a config from the defaults
     * in the list's mode; restricted users in the other mode are reported as incompatible and
     * left untouched (their mode is never changed silently).
     */
    fun setListUsers(name: String, users: Collection<String>): EditResult<UsersChange> = mutate {
        val list = requireList(name)
        val wanted = users.toSet()
        val added = linkedSetOf<String>()
        val removed = linkedSetOf<String>()
        val created = linkedSetOf<String>()
        val incompatible = linkedSetOf<String>()

        wanted.filter { it !in config.scope }.forEach { pkg ->
            config.scope[pkg] = newAppConfig(useWhitelist = list.isWhitelist)
            created.add(pkg)
        }

        config.scope.keys.toList().forEach { pkg ->
            val app = config.scope.getValue(pkg)
            val uses = name in app.applyTemplates
            when {
                pkg in wanted && !uses && app.useWhitelist != list.isWhitelist -> incompatible.add(pkg)
                pkg in wanted && !uses -> editApp(pkg) { it.applyTemplates.add(name) }.also { added.add(pkg) }
                pkg !in wanted && uses -> editApp(pkg) { it.applyTemplates.remove(name) }.also { removed.add(pkg) }
            }
        }
        UsersChange(added, removed, created, incompatible)
    }

    fun listUsage(name: String): Usage = usageOf(config.value) { it.applyTemplates.contains(name) }

    private fun usageOf(config: JsonConfig, uses: (AppConfig) -> Boolean) = Usage(
        apps = config.scope.filterValues(uses).keys.toSet(),
        profiles = config.profiles.filterValues(uses).keys.toSet(),
        defaultConfig = config.defaultConfig?.let(uses) ?: false,
    )

    // endregion

    // region Setting overrides (settings templates)

    fun validateSettingsTemplateName(name: String, currentName: String? = null): ConfigError? =
        validateName(name, config.value.settingsTemplates.keys, currentName)

    fun createSettingsTemplate(name: String, items: Collection<ReplacementItem>): EditResult<String> = mutate {
        val validName = requireValidName(name, config.settingsTemplates.keys)
        if (items.isEmpty()) fail(ConfigError.EmptyMembers(validName))
        config.settingsTemplates[validName] = JsonConfig.SettingsTemplate(items.toMutableSet())
        validName
    }

    fun renameSettingsTemplate(oldName: String, newName: String): EditResult<String> = mutate {
        requireSettingsTemplate(oldName)
        val validName = requireValidName(newName, config.settingsTemplates.keys, oldName)
        if (validName != oldName) {
            config.settingsTemplates.renameKey(oldName, validName)
            config.allAppConfigs().forEach { it.applySettingTemplates.replaceElement(oldName, validName) }
        }
        validName
    }

    fun duplicateSettingsTemplate(name: String, newName: String): EditResult<String> = mutate {
        val template = requireSettingsTemplate(name)
        val validName = requireValidName(newName, config.settingsTemplates.keys)
        config.settingsTemplates[validName] = JsonConfig.SettingsTemplate(template.settingsList.toMutableSet())
        validName
    }

    fun deleteSettingsTemplate(name: String): EditResult<Usage> = mutate {
        requireSettingsTemplate(name)
        val usage = usageOf(config) { it.applySettingTemplates.contains(name) }
        config.settingsTemplates.remove(name)
        config.allAppConfigs().forEach { it.applySettingTemplates.remove(name) }
        usage
    }

    fun setSettingsTemplateItems(name: String, items: Collection<ReplacementItem>): EditResult<Unit> = mutate {
        requireSettingsTemplate(name)
        if (items.isEmpty()) fail(ConfigError.EmptyMembers(name))
        config.settingsTemplates[name] = JsonConfig.SettingsTemplate(items.toMutableSet())
    }

    /** Makes exactly [users] use the settings template; unrestricted users get a config from the defaults. */
    fun setSettingsTemplateUsers(name: String, users: Collection<String>): EditResult<UsersChange> = mutate {
        requireSettingsTemplate(name)
        val wanted = users.toSet()
        val added = linkedSetOf<String>()
        val removed = linkedSetOf<String>()
        val created = linkedSetOf<String>()

        wanted.filter { it !in config.scope }.forEach { pkg ->
            config.scope[pkg] = newAppConfig()
            created.add(pkg)
        }

        config.scope.keys.toList().forEach { pkg ->
            val uses = name in config.scope.getValue(pkg).applySettingTemplates
            when {
                pkg in wanted && !uses -> editApp(pkg) { it.applySettingTemplates.add(name) }.also { added.add(pkg) }
                pkg !in wanted && uses -> editApp(pkg) { it.applySettingTemplates.remove(name) }.also { removed.add(pkg) }
            }
        }
        UsersChange(added, removed, created)
    }

    fun settingsTemplateUsage(name: String): Usage = usageOf(config.value) { it.applySettingTemplates.contains(name) }

    // endregion

    // region Profiles

    fun validateProfileName(name: String, currentName: String? = null): ConfigError? =
        validateName(name, config.value.profiles.keys, currentName)

    /** Creates a profile from [body] (its own profile link is ignored). Empty profiles are allowed. */
    fun createProfile(name: String, body: AppConfig): EditResult<String> = mutate {
        val validName = requireValidName(name, config.profiles.keys)
        config.profiles[validName] = body.deepCopy().apply { profile = null }
        validName
    }

    /** Creates a profile from an app's setup and, when [linkSource], links that app to it. */
    fun createProfileFromApp(name: String, packageName: String, linkSource: Boolean = true): EditResult<String> = mutate {
        val app = requireApp(packageName)
        val validName = requireValidName(name, config.profiles.keys)
        config.profiles[validName] = app.deepCopy().apply { profile = null }
        if (linkSource) config.scope[packageName] = materializeProfile(validName, config.profiles.getValue(validName))
        validName
    }

    fun duplicateProfile(name: String, newName: String): EditResult<String> = mutate {
        val body = requireProfile(name)
        val validName = requireValidName(newName, config.profiles.keys)
        config.profiles[validName] = body.deepCopy()
        validName
    }

    /**
     * Replaces the profile body and rewrites every linked app and, when linked, the defaults
     * with independent copies of it.
     */
    fun updateProfile(name: String, body: AppConfig): EditResult<ProfileSyncChange> = mutate {
        requireProfile(name)
        config.profiles[name] = body.deepCopy().apply { profile = null }
        syncProfile(name)
    }

    private fun Tx.syncProfile(name: String): ProfileSyncChange {
        val body = config.profiles.getValue(name)
        val updated = linkedSetOf<String>()
        config.scope.entries.forEach { entry ->
            if (entry.value.profile == name) {
                entry.setValue(materializeProfile(name, body))
                updated.add(entry.key)
            }
        }
        val defaultLinked = config.defaultConfig?.profile == name
        if (defaultLinked) config.defaultConfig = materializeProfile(name, body)
        return ProfileSyncChange(updated, defaultLinked)
    }

    fun renameProfile(oldName: String, newName: String): EditResult<String> = mutate {
        requireProfile(oldName)
        val validName = requireValidName(newName, config.profiles.keys, oldName)
        if (validName != oldName) {
            config.profiles.renameKey(oldName, validName)
            config.scope.values.forEach { if (it.profile == oldName) it.profile = validName }
            config.defaultConfig?.let { if (it.profile == oldName) it.profile = validName }
        }
        validName
    }

    /** Deletes a profile; linked apps and defaults keep their values and lose the link. */
    fun deleteProfile(name: String): EditResult<Usage> = mutate {
        requireProfile(name)
        val usage = Usage(
            apps = config.scope.filterValues { it.profile == name }.keys.toSet(),
            defaultConfig = config.defaultConfig?.profile == name,
        )
        config.profiles.remove(name)
        config.scope.values.forEach { if (it.profile == name) it.profile = null }
        config.defaultConfig?.let { if (it.profile == name) it.profile = null }
        usage
    }

    /** Replaces the setup of [packageNames] with the profile (creating configs as needed). */
    fun linkProfile(packageNames: Collection<String>, name: String): EditResult<ProfileUsersChange> = mutate {
        val body = requireProfile(name)
        val linked = linkedSetOf<String>()
        val created = linkedSetOf<String>()
        packageNames.forEach { pkg ->
            if (pkg !in config.scope) created.add(pkg)
            config.scope[pkg] = materializeProfile(name, body)
            linked.add(pkg)
        }
        ProfileUsersChange(linked, created)
    }

    /** Makes exactly [users] linked to the profile; apps removed from it keep their values. */
    fun setProfileUsers(name: String, users: Collection<String>): EditResult<ProfileUsersChange> = mutate {
        val body = requireProfile(name)
        val wanted = users.toSet()
        val linked = linkedSetOf<String>()
        val created = linkedSetOf<String>()
        val unlinked = linkedSetOf<String>()

        config.scope.forEach { (pkg, app) ->
            if (app.profile == name && pkg !in wanted) {
                app.profile = null
                unlinked.add(pkg)
            }
        }
        wanted.forEach { pkg ->
            val app = config.scope[pkg]
            if (app == null) created.add(pkg)
            if (app?.profile != name) {
                config.scope[pkg] = materializeProfile(name, body)
                linked.add(pkg)
            }
        }
        ProfileUsersChange(linked, created, unlinked)
    }

    /** Clears the profile link and keeps the values; @return whether the app was linked */
    fun detach(packageName: String): EditResult<Boolean> = mutate {
        val app = requireApp(packageName)
        (app.profile != null).also { app.profile = null }
    }

    /** Rewrites a linked app with the current profile body (fixes [isOutOfSync]). */
    fun reapplyProfile(packageName: String): EditResult<Unit> = mutate {
        val app = requireApp(packageName)
        val name = app.profile ?: return@mutate
        config.scope[packageName] = materializeProfile(name, requireProfile(name))
    }

    /** Whether a linked app's values differ from its profile body (ignoring the link). */
    fun isOutOfSync(packageName: String): Boolean = outOfSync(config.value, packageName)

    fun outOfSyncApps(): Set<String> = config.value.let { cfg -> cfg.scope.keys.filterTo(linkedSetOf()) { outOfSync(cfg, it) } }

    fun profileUsage(name: String): Usage = config.value.let { cfg ->
        Usage(
            apps = cfg.scope.filterValues { it.profile == name }.keys.toSet(),
            defaultConfig = cfg.defaultConfig?.profile == name,
        )
    }

    /**
     * Groups of at least [minSize] restricted, unlinked apps sharing an identical setup,
     * largest first, for the opt-in "create profile" suggestion.
     */
    fun identicalSetupGroups(minSize: Int = 2): List<Set<String>> = identicalSetupGroups(config.value, minSize)

    // endregion

    companion object {
        const val DEFAULT_UNDO_LIMIT = 20

        /** Production instance; writes are refused while the service is read-only. */
        val instance: ConfigRepository by lazy {
            ConfigRepository(
                store = ManagerConfigStore,
                appPresetNames = { AppPresets.instance.presetNames.toSet() },
                settingsPresetNames = { SettingsPresets.instance.presetNames.toSet() },
                isWritable = { !StatusRepository.instance.isReadOnly.value },
            )
        }

        fun outOfSync(config: JsonConfig, packageName: String): Boolean {
            val app = config.scope[packageName] ?: return false
            val body = config.profiles[app.profile ?: return false] ?: return false
            return !app.sameSetupAs(body)
        }

        fun identicalSetupGroups(config: JsonConfig, minSize: Int = 2): List<Set<String>> {
            val groups = mutableListOf<MutableSet<String>>()
            val representatives = mutableListOf<AppConfig>()
            config.scope.forEach { (pkg, app) ->
                if (app.profile != null) return@forEach
                val index = representatives.indexOfFirst { it.sameSetupAs(app) }
                if (index >= 0) {
                    groups[index].add(pkg)
                } else {
                    representatives.add(app)
                    groups.add(linkedSetOf(pkg))
                }
            }
            return groups.filter { it.size >= minSize }.sortedByDescending { it.size }
        }
    }
}
