package org.frknkrc44.hma_oss.ui.redesign.settings

import icu.nullptr.hidemyapplist.common.Constants.CONFIG_VERSION_NO_SETTINGS
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.Utils.cleanRemnantsFromConfig
import org.frknkrc44.hma_oss.common.BuildConfig

/** Parts of a config that can be picked item by item in Backup & restore. */
enum class BackupCategory {
    /** Per-app configs (`scope`). */
    APPS,

    /** App templates (`templates`). */
    LISTS,

    /** Settings templates (`settingsTemplates`). */
    SETTING_OVERRIDES,

    /** Profiles (`profiles`). */
    PROFILES,
}

/** Selected keys per [BackupCategory]; categories without an entry select nothing. */
data class BackupSelection(val keys: Map<BackupCategory, Set<String>>) {
    operator fun get(category: BackupCategory): Set<String> = keys[category].orEmpty()

    fun with(category: BackupCategory, selected: Set<String>) = BackupSelection(keys + (category to selected))

    companion object {
        /** Everything in [config]. */
        fun all(config: JsonConfig) = BackupSelection(
            BackupCategory.entries.associateWith { BackupTransformer.keysOf(config, it) },
        )
    }
}

/**
 * Restore choices. For each category, overwrite replaces the current items with the
 * restored ones; append keeps current items that the backup doesn't contain (restored
 * items win on name clashes).
 */
data class RestoreOptions(
    val includeSettings: Boolean = true,
    val overwriteApps: Boolean = true,
    val overwriteLists: Boolean = true,
    val overwriteSettingOverrides: Boolean = true,
    val overwriteProfiles: Boolean = true,
) {
    fun overwrites(category: BackupCategory) = when (category) {
        BackupCategory.APPS -> overwriteApps
        BackupCategory.LISTS -> overwriteLists
        BackupCategory.SETTING_OVERRIDES -> overwriteSettingOverrides
        BackupCategory.PROFILES -> overwriteProfiles
    }

    fun withOverwrite(category: BackupCategory, overwrite: Boolean) = when (category) {
        BackupCategory.APPS -> copy(overwriteApps = overwrite)
        BackupCategory.LISTS -> copy(overwriteLists = overwrite)
        BackupCategory.SETTING_OVERRIDES -> copy(overwriteSettingOverrides = overwrite)
        BackupCategory.PROFILES -> copy(overwriteProfiles = overwrite)
    }
}

/**
 * What a backup file contains.
 *
 * @param notInstalled restricted apps in the backup that are not installed here; null when
 * the installed apps are unknown
 */
data class BackupSummary(
    val apps: Int,
    val lists: Int,
    val settingOverrides: Int,
    val profiles: Int,
    val notInstalled: Int?,
    val hasSettings: Boolean,
) {
    fun count(category: BackupCategory) = when (category) {
        BackupCategory.APPS -> apps
        BackupCategory.LISTS -> lists
        BackupCategory.SETTING_OVERRIDES -> settingOverrides
        BackupCategory.PROFILES -> profiles
    }
}

/** Whether a parsed backup can be restored by this version of the app. */
sealed interface BackupCompatibility {
    /** Same config version, or a backup saved without global options (no version recorded). */
    data object Compatible : BackupCompatibility

    /**
     * Made by a newer app. It is restored anyway: options this version doesn't know are
     * dropped while parsing, so the preview shows a warning.
     */
    data class Newer(val backupVersion: Int, val appVersion: Int) : BackupCompatibility

    /** Older than the oldest supported config version; it is refused. */
    data class TooOld(val backupVersion: Int, val minVersion: Int) : BackupCompatibility
}

/**
 * Pure JSON transformations behind Backup & restore, ported from the legacy
 * `BackupRestoreFragment` and extended with profiles.
 *
 * Inputs are never mutated; every function works on a deep copy.
 */
object BackupTransformer {

    fun parse(json: String): JsonConfig = JsonConfig.parse(json)

    /**
     * Checks [backup]'s config version against [minVersion] (`minBackupVerCode`), like
     * upstream's restore did before it was dropped. The [CONFIG_VERSION_NO_SETTINGS] marker
     * carries no version and is always accepted.
     */
    fun compatibility(
        backup: JsonConfig,
        appVersion: Int = BuildConfig.CONFIG_VERSION,
        minVersion: Int = BuildConfig.MIN_BACKUP_VERSION,
    ): BackupCompatibility {
        val version = backup.configVersion
        return when {
            version == CONFIG_VERSION_NO_SETTINGS -> BackupCompatibility.Compatible
            version < minVersion -> BackupCompatibility.TooOld(version, minVersion)
            version > appVersion -> BackupCompatibility.Newer(version, appVersion)
            else -> BackupCompatibility.Compatible
        }
    }

    /** Whether a backup carries the global options (it wasn't saved with settings excluded). */
    fun hasSettings(config: JsonConfig) = config.configVersion != CONFIG_VERSION_NO_SETTINGS

    fun keysOf(config: JsonConfig, category: BackupCategory): Set<String> = mapOf(config, category).keys

    fun summarize(backup: JsonConfig, installed: Set<String>?) = BackupSummary(
        apps = backup.scope.size,
        lists = backup.templates.size,
        settingOverrides = backup.settingsTemplates.size,
        profiles = backup.profiles.size,
        notInstalled = installed?.let { set -> backup.scope.keys.count { it !in set } },
        hasSettings = hasSettings(backup),
    )

    /**
     * Builds the file content of a backup of [current].
     *
     * Same steps as the legacy screen: drop unselected items, clean dangling references,
     * optionally drop uninstalled apps ([isInstalled]) and, when [includeSettings] is false,
     * keep only the item maps under the [CONFIG_VERSION_NO_SETTINGS] marker.
     */
    fun createBackup(
        current: JsonConfig,
        selection: BackupSelection,
        includeSettings: Boolean,
        isInstalled: ((String) -> Boolean)? = null,
    ): JsonConfig {
        val config = copyOf(current)
        retainSelected(config, selection)
        config.cleanRemnantsFromConfig()
        isInstalled?.let { trimUninstalled(config, it) }
        if (includeSettings) return config

        return JsonConfig(CONFIG_VERSION_NO_SETTINGS).also {
            it.templates.putAll(config.templates)
            it.settingsTemplates.putAll(config.settingsTemplates)
            it.scope.putAll(config.scope)
            it.profiles.putAll(config.profiles)
        }
    }

    /**
     * The config to import when restoring [backup] over [current].
     *
     * Global options come from the backup only when it has them and
     * [RestoreOptions.includeSettings] is set; otherwise the current options are kept and
     * only the item maps are replaced. Profile links to profiles that don't exist in the
     * result are cleared (the values stay).
     */
    fun prepareRestore(
        current: JsonConfig,
        backup: JsonConfig,
        selection: BackupSelection,
        options: RestoreOptions,
        isInstalled: ((String) -> Boolean)? = null,
    ): JsonConfig {
        val imported = copyOf(backup)
        retainSelected(imported, selection)
        isInstalled?.let { trimUninstalled(imported, it) }

        val base = copyOf(current)
        BackupCategory.entries.filterNot { options.overwrites(it) }.forEach { category ->
            mapOf(base, category).forEach { (key, value) -> mapOf(imported, category).putIfAbsent(key, value) }
        }

        val result = if (!options.includeSettings || !hasSettings(imported)) {
            base.also {
                BackupCategory.entries.forEach { category ->
                    mapOf(it, category).apply {
                        clear()
                        putAll(mapOf(imported, category))
                    }
                }
            }
        } else {
            imported
        }
        unlinkMissingProfiles(result)
        return result
    }

    /**
     * Removes apps for which [isInstalled] is false: their configs, their entries in
     * "Also hide" / "Always show" of apps and profiles, and list members.
     */
    fun trimUninstalled(config: JsonConfig, isInstalled: (String) -> Boolean) {
        config.scope.keys.filterNot(isInstalled).forEach { config.scope.remove(it) }
        (config.scope.values + config.profiles.values).forEach { app ->
            app.extraAppList.retainAll(isInstalled)
            app.extraOppositeAppList.retainAll(isInstalled)
        }
        config.templates.entries.forEach { entry ->
            val kept = entry.value.appList.filter(isInstalled).toSet()
            if (kept.size != entry.value.appList.size) {
                entry.setValue(JsonConfig.Template(isWhitelist = entry.value.isWhitelist, appList = kept))
            }
        }
    }

    private fun copyOf(config: JsonConfig) = JsonConfig.parse(config.toString())

    private fun retainSelected(config: JsonConfig, selection: BackupSelection) {
        BackupCategory.entries.forEach { category ->
            val selected = selection[category]
            mapOf(config, category).keys.retainAll(selected)
        }
    }

    private fun unlinkMissingProfiles(config: JsonConfig) {
        config.scope.values.forEach { if (it.profile != null && it.profile !in config.profiles) it.profile = null }
        config.defaultConfig?.let { if (it.profile != null && it.profile !in config.profiles) it.profile = null }
        config.profiles.values.forEach { it.profile = null }
    }

    @Suppress("UNCHECKED_CAST")
    private fun mapOf(config: JsonConfig, category: BackupCategory): MutableMap<String, Any> = when (category) {
        BackupCategory.APPS -> config.scope
        BackupCategory.LISTS -> config.templates
        BackupCategory.SETTING_OVERRIDES -> config.settingsTemplates
        BackupCategory.PROFILES -> config.profiles
    } as MutableMap<String, Any>
}
