package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.CollectionUtils.removeIf
import icu.nullptr.hidemyapplist.common.CollectionUtils.sync
import icu.nullptr.hidemyapplist.common.Constants.CONFIG_VERSION_NO_SETTINGS
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.Utils.cleanRemnantsFromConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.loadedByManager
import org.frknkrc44.hma_oss.common.BuildConfig
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupCategory
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupCompatibility
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupSelection
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupTransformer
import org.frknkrc44.hma_oss.ui.redesign.settings.RestoreOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Backup matrix (IMPLEMENTATION_PLAN §5): backups written by the current release (version 95,
 * with and without the [CONFIG_VERSION_NO_SETTINGS] marker) restore through [BackupTransformer]
 * exactly like the legacy `BackupRestoreFragment` did, for every combination of its switches.
 *
 * [LegacyBackupRestore] is a line-by-line port of the legacy algorithm (as of commit ed2da1ef,
 * with the P0 B5 fix) used as the oracle. The one intended difference: legacy ignored "don't
 * overwrite settings templates" when apps and templates were both overwritten
 * (`if (!overwriteApps || !overwriteTemplates)` guards all three appends); the redesign applies
 * each choice independently, see IMPLEMENTATION_PLAN "Deviations".
 */
class BackupMatrixTest {

    /** Port of `BackupRestoreFragment` + `ConfigManager.clearUninstalledAppConfigs`. */
    private object LegacyBackupRestore {
        data class Marks(val apps: Set<String>, val templates: Set<String>, val settingsTemplates: Set<String>)

        private fun clearNotImportedItems(imported: JsonConfig, marks: Marks, isBackupMode: Boolean, isInstalled: ((String) -> Boolean)?) {
            imported.scope.removeIf { pkg, _ -> !marks.apps.contains(pkg) }
            imported.templates.removeIf { template, _ -> !marks.templates.contains(template) }
            imported.settingsTemplates.removeIf { template, _ -> !marks.settingsTemplates.contains(template) }
            if (isBackupMode) imported.cleanRemnantsFromConfig()
            if (isInstalled != null) clearUninstalledAppConfigs(imported, isInstalled)
        }

        private fun clearUninstalledAppConfigs(inConfig: JsonConfig, exists: (String) -> Boolean) {
            inConfig.scope.removeIf { packageName, _ -> !exists(packageName) }
            inConfig.scope.values.forEach { config ->
                config.extraAppList.removeIf { !exists(it) }
                config.extraOppositeAppList.removeIf { !exists(it) }
            }
            inConfig.templates.forEach { (key, value) ->
                val newList = value.appList.filter { exists(it) }
                if (value.appList.size - newList.size > 0) {
                    inConfig.templates[key] = JsonConfig.Template(isWhitelist = value.isWhitelist, appList = newList.toSet())
                }
            }
        }

        fun backup(raw: JsonConfig, marks: Marks, includeSettings: Boolean, isInstalled: ((String) -> Boolean)?): JsonConfig {
            var imported = JsonConfig.parse(raw.toString())
            clearNotImportedItems(imported, marks, isBackupMode = true, isInstalled)
            if (!includeSettings) {
                val newConfig = JsonConfig(CONFIG_VERSION_NO_SETTINGS)
                newConfig.templates.putAll(imported.templates)
                newConfig.settingsTemplates.putAll(imported.settingsTemplates)
                newConfig.scope.putAll(imported.scope)
                imported = newConfig
            }
            return imported
        }

        /** @param legacyBug reproduce the guard that ignored [overwriteSettingsTemplates] */
        fun restore(
            current: JsonConfig,
            backupJson: String,
            marks: Marks,
            includeSettings: Boolean,
            overwriteApps: Boolean,
            overwriteTemplates: Boolean,
            overwriteSettingsTemplates: Boolean,
            isInstalled: ((String) -> Boolean)?,
            legacyBug: Boolean,
        ): JsonConfig {
            val importedConfig = JsonConfig.parse(backupJson)
            clearNotImportedItems(importedConfig, marks, isBackupMode = false, isInstalled)

            val guard = if (legacyBug) !overwriteApps || !overwriteTemplates else true
            if (guard) {
                val config = current // getRawConfig(false): the live config
                if (!overwriteApps) config.scope.forEach { importedConfig.scope.putIfAbsent(it.key, it.value) }
                if (!overwriteTemplates) config.templates.forEach { importedConfig.templates.putIfAbsent(it.key, it.value) }
                if (!overwriteSettingsTemplates) {
                    config.settingsTemplates.forEach { importedConfig.settingsTemplates.putIfAbsent(it.key, it.value) }
                }
            }

            return if (!includeSettings || importedConfig.configVersion == CONFIG_VERSION_NO_SETTINGS) {
                val currentConfig = JsonConfig.parse(current.toString()) // getRawConfig(true)
                currentConfig.scope.sync(importedConfig.scope)
                currentConfig.templates.sync(importedConfig.templates)
                currentConfig.settingsTemplates.sync(importedConfig.settingsTemplates)
                currentConfig
            } else {
                importedConfig
            }
        }
    }

    private val json = Json

    /** Encodes [config] as the version-95 encoder did: no `profiles` / `profile` fields. */
    private fun legacyEncode(config: JsonConfig, version: Int): String {
        fun strip(app: JsonElement) = JsonObject(app.jsonObject.filterKeys { it != "profile" })
        val root = json.parseToJsonElement(config.toString()).jsonObject.toMutableMap()
        root["configVersion"] = JsonPrimitive(version)
        root.remove("profiles")
        root["scope"] = JsonObject(root.getValue("scope").jsonObject.mapValues { strip(it.value) })
        root["defaultConfig"]?.takeIf { it is JsonObject }?.let { root["defaultConfig"] = strip(it) }
        return JsonObject(root).toString()
    }

    private val adb = ReplacementItem("adb_enabled", "1")
    private val nullValue = ReplacementItem("development_settings_enabled", null)

    /** The device config: an upgraded copy of the full legacy fixture. */
    private fun current(): JsonConfig = loadedByManager(LegacyConfigFixtures.FULL).apply {
        settingsTemplates["Local set"] = JsonConfig.SettingsTemplate(mutableSetOf(adb))
        templates["Local only"] = JsonConfig.Template(false, setOf("com.local"))
    }

    /** A backup taken on another device with overlapping and new names. */
    private fun backupConfig(): JsonConfig = JsonConfig(
        detailLog = false,
        errorOnlyLog = true,
        maxLogSize = 128,
        forceMountData = true,
        altVoldAppDataIsolation = true,
        defaultConfig = AppConfig(useWhitelist = true, excludeSystemApps = false),
        ignoredPackagesForPresets = mutableSetOf("com.backup.ignored"),
        templates = mutableMapOf(
            "Root hide" to JsonConfig.Template(false, setOf("com.topjohnwu.magisk", "com.gone.root")),
            "Backup list" to JsonConfig.Template(true, setOf("com.gone.allowed", "com.kept.allowed")),
        ),
        settingsTemplates = mutableMapOf(
            "Dev off" to JsonConfig.SettingsTemplate(mutableSetOf(nullValue)),
            "Backup set" to JsonConfig.SettingsTemplate(mutableSetOf(adb, nullValue)),
        ),
        disabledHooks = mutableListOf(JsonConfig.HookItem("a.B", "c", 0)),
        scope = mutableMapOf(
            "com.bank.app" to AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("Backup list")),
            "com.gone.app" to AppConfig(applyTemplates = mutableSetOf("Root hide")),
            "com.restored.app" to AppConfig(
                applyTemplates = mutableSetOf("Root hide"),
                applySettingTemplates = mutableSetOf("Backup set"),
                extraAppList = mutableSetOf("com.gone.extra", "com.kept.extra"),
                extraOppositeAppList = mutableSetOf("com.gone.opposite"),
            ),
        ),
    )

    private fun backupJsonWithSettings() = legacyEncode(backupConfig(), LegacyConfigFixtures.LEGACY_CONFIG_VERSION)

    /** What the legacy screen saved with "include settings" off. */
    private fun backupJsonWithoutSettings() =
        legacyEncode(LegacyBackupRestore.backup(backupConfig(), allMarks(backupConfig()), includeSettings = false, null), CONFIG_VERSION_NO_SETTINGS)

    private val installed: (String) -> Boolean = { !it.contains(".gone") }

    private fun allMarks(config: JsonConfig) =
        LegacyBackupRestore.Marks(config.scope.keys, config.templates.keys, config.settingsTemplates.keys)

    private fun selectionOf(marks: LegacyBackupRestore.Marks) = BackupSelection(
        mapOf(
            BackupCategory.APPS to marks.apps,
            BackupCategory.LISTS to marks.templates,
            BackupCategory.SETTING_OVERRIDES to marks.settingsTemplates,
            BackupCategory.PROFILES to emptySet(),
        ),
    )

    private val partialRestoreMarks = LegacyBackupRestore.Marks(
        apps = setOf("com.restored.app", "com.gone.app"),
        templates = setOf("Root hide"),
        settingsTemplates = setOf("Backup set"),
    )

    private val booleans = listOf(true, false)

    @Test
    fun `old backups restore like the legacy screen for every switch combination`() {
        var cases = 0
        var intendedDifferences = 0
        for ((kind, backupJson) in listOf("with settings" to backupJsonWithSettings(), "without settings" to backupJsonWithoutSettings()))
            for (partial in booleans)
                for (trim in booleans)
                    for (includeSettings in booleans)
                        for (overwriteApps in booleans)
                            for (overwriteLists in booleans)
                                for (overwriteSets in booleans) {
                                    val backup = BackupTransformer.parse(backupJson)
                                    val marks = if (partial) partialRestoreMarks else allMarks(backup)
                                    val isInstalled = installed.takeIf { trim }
                                    val label = "$kind partial=$partial trim=$trim settings=$includeSettings " +
                                        "apps=$overwriteApps lists=$overwriteLists sets=$overwriteSets"

                                    fun oracle(legacyBug: Boolean) = LegacyBackupRestore.restore(
                                        current(), backupJson, marks, includeSettings,
                                        overwriteApps, overwriteLists, overwriteSets, isInstalled, legacyBug,
                                    ).toString()

                                    val actual = BackupTransformer.prepareRestore(
                                        current = current(),
                                        backup = backup,
                                        selection = selectionOf(marks),
                                        options = RestoreOptions(
                                            // The new screen turns "include settings" off for marker backups
                                            includeSettings = includeSettings && BackupTransformer.hasSettings(backup),
                                            overwriteApps = overwriteApps,
                                            overwriteLists = overwriteLists,
                                            overwriteSettingOverrides = overwriteSets,
                                            overwriteProfiles = true,
                                        ),
                                        isInstalled = isInstalled,
                                    ).toString()

                                    assertEquals(label, oracle(legacyBug = false), actual)
                                    if (oracle(legacyBug = true) != actual) {
                                        // Only the documented B5-adjacent case may differ from legacy
                                        assertEquals(label, true, overwriteApps && overwriteLists && !overwriteSets)
                                        intendedDifferences++
                                    }
                                    cases++
                                }
        assertEquals(128, cases)
        // The case exists and is exercised (current has a set the backup lacks)
        assertNotEquals(0, intendedDifferences)
    }

    @Test
    fun `profile overwrite choice is irrelevant for old backups on a pre-profiles config`() {
        listOf(backupJsonWithSettings(), backupJsonWithoutSettings()).forEach { backupJson ->
            val backup = BackupTransformer.parse(backupJson)
            val results = booleans.map { overwriteProfiles ->
                BackupTransformer.prepareRestore(
                    current(), backup, BackupSelection.all(backup),
                    RestoreOptions(includeSettings = BackupTransformer.hasSettings(backup), overwriteProfiles = overwriteProfiles),
                ).toString()
            }
            assertEquals(results[0], results[1])
        }
    }

    @Test
    fun `backups are written like the legacy screen`() {
        val partialBackupMarks = LegacyBackupRestore.Marks(
            apps = setOf("com.bank.app", "com.game.app"),
            templates = setOf("Bank ✓ allow"),
            settingsTemplates = setOf("Local set"),
        )
        for (partial in booleans)
            for (trim in booleans)
                for (includeSettings in booleans) {
                    val marks = if (partial) partialBackupMarks else allMarks(current())
                    val isInstalled = installed.takeIf { trim }
                    val label = "partial=$partial trim=$trim settings=$includeSettings"

                    val expected = LegacyBackupRestore.backup(current(), marks, includeSettings, isInstalled).toString()
                    val actual = BackupTransformer.createBackup(current(), selectionOf(marks), includeSettings, isInstalled).toString()

                    assertEquals(label, expected, actual)
                }
    }

    @Test
    fun `backups older than minBackupVerCode are refused before the restore`() {
        // G8: the redesigned screen refuses them when the file is opened (legacy never did);
        // prepareRestore itself stays version-agnostic, so the matrix above is unaffected
        val ancient = legacyEncode(backupConfig(), 10)
        val backup = BackupTransformer.parse(ancient)

        assertEquals(
            BackupCompatibility.TooOld(backupVersion = 10, minVersion = BuildConfig.MIN_BACKUP_VERSION),
            BackupTransformer.compatibility(backup),
        )
        val result = BackupTransformer.prepareRestore(current(), backup, BackupSelection.all(backup), RestoreOptions())
        assertEquals(10, result.configVersion)
    }
}
