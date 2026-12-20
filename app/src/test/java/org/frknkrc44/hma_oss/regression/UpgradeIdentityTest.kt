package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.SettingsPresets
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EffectiveVisibility
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.compact
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.loadedByManager
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.versionOf
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.withoutUpgradeFields
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.withoutVersion
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupSelection
import org.frknkrc44.hma_oss.ui.redesign.settings.BackupTransformer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/**
 * Old → new compatibility (IMPLEMENTATION_PLAN §5): a config written by the current release
 * (version 95), loaded by the new manager and read by every redesigned screen without edits,
 * must persist and export unchanged except `configVersion` and the defaulted profile fields.
 */
class UpgradeIdentityTest {

    private class Upgraded(legacyJson: String) {
        val store = FakeConfigStore(loadedByManager(legacyJson))
        val loadedJson = store.json
        val repo = ConfigRepository(
            store = store,
            appPresetNames = { AppPresets.instance.presetNames.toSet() },
            settingsPresetNames = { SettingsPresets.instance.presetNames.toSet() },
        )
    }

    /** The read-only queries the redesigned screens make while they are opened and browsed. */
    private fun browseEveryScreen(repo: ConfigRepository) {
        repo.refresh()
        val config = repo.config.value
        val packages = (config.scope.keys + config.templates.values.flatMap { it.appList } +
            config.scope.values.flatMap { it.extraAppList + it.extraOppositeAppList }).distinct()

        // Apps tab, Overview counts and suggestions
        AppsRepository.buildRows(packages, config, { it }, { it.startsWith("com.android") })
        repo.outOfSyncApps()
        repo.identicalSetupGroups()
        // Library: lists, override sets, profiles, smart lists
        config.templates.keys.forEach { repo.listUsage(it); repo.validateListName(it, it) }
        config.settingsTemplates.keys.forEach { repo.settingsTemplateUsage(it); repo.validateSettingsTemplateName(it, it) }
        repo.validateProfileName("New profile")
        // App detail: mode sheet preview, copy-setup preview, visibility preview
        config.scope.forEach { (pkg, app) ->
            repo.isOutOfSync(pkg)
            repo.previewSetMode(pkg, !app.useWhitelist)
            repo.previewSetMode(pkg, app.useWhitelist)
            repo.previewCopySetup(pkg, packages - pkg)
            EffectiveVisibility.compute(pkg, app, config, mapOf("root_apps" to setOf("com.topjohnwu.magisk")), { false }, packages)
        }
        // Backup & restore screen totals
        BackupTransformer.summarize(config, packages.toSet())
        BackupSelection.all(config)
    }

    @Test
    fun `fixtures are complete legacy encodings`() {
        // A parse + encode must not add fields other than the profile ones (otherwise the
        // fixture is not what the legacy encoder wrote and the identity checks below are weak).
        LegacyConfigFixtures.ALL.forEach { (name, json) ->
            assertEquals(name, LegacyConfigFixtures.LEGACY_CONFIG_VERSION, versionOf(json))
            assertEquals(name, withoutVersion(json), withoutUpgradeFields(JsonConfig.parse(json).toString()))
        }
    }

    @Test
    fun `opening every screen without edits writes nothing and keeps the config byte-identical`() {
        LegacyConfigFixtures.ALL.forEach { (name, json) ->
            val env = Upgraded(json)

            browseEveryScreen(env.repo)

            assertEquals(name, 0, env.store.writes)
            assertEquals(name, env.loadedJson, env.store.json)
            assertEquals(name, env.loadedJson, env.repo.config.value.toString())
            assertEquals(name, false, env.repo.canUndo.value)
        }
    }

    @Test
    fun `stored config equals the legacy file except version and defaulted profile fields`() {
        LegacyConfigFixtures.ALL.forEach { (name, json) ->
            val env = Upgraded(json)
            browseEveryScreen(env.repo)

            val stored = env.repo.config.value.toString()

            assertEquals(name, CommonBuildConfig.CONFIG_VERSION, versionOf(stored))
            assertEquals(name, withoutVersion(json), withoutUpgradeFields(stored))
        }
    }

    @Test
    fun `reading never cleans legacy remnants`() {
        val env = Upgraded(LegacyConfigFixtures.LEGACY_REMNANTS)
        browseEveryScreen(env.repo)

        val config = env.repo.config.value
        assertTrue(config.templates.getValue("Empty").appList.isEmpty())
        assertTrue(config.settingsTemplates.getValue("Nothing").settingsList.isEmpty())
        assertEquals(setOf("Root hide", "Deleted list", "Empty"), config.scope.getValue("com.legacy.app").applyTemplates)
    }

    @Test
    fun `full backup of an upgraded config equals the legacy file except version and profile fields`() {
        // Backup & restore → Back up with everything selected and settings included
        LegacyConfigFixtures.CLEAN.forEach { (name, json) ->
            val env = Upgraded(json)
            browseEveryScreen(env.repo)
            val current = env.repo.config.value

            val exported = BackupTransformer.createBackup(current, BackupSelection.all(current), includeSettings = true).toString()

            assertEquals(name, withoutVersion(json), withoutUpgradeFields(exported))
        }
    }

    @Test
    fun `an exported backup restores to the same config`() {
        LegacyConfigFixtures.CLEAN.forEach { (name, json) ->
            val env = Upgraded(json)
            val current = env.repo.config.value
            val exported = BackupTransformer.createBackup(current, BackupSelection.all(current), includeSettings = true)
            val reparsed = BackupTransformer.parse(exported.toString())

            val restored = BackupTransformer.prepareRestore(
                current = current,
                backup = reparsed,
                selection = BackupSelection.all(reparsed),
                options = org.frknkrc44.hma_oss.ui.redesign.settings.RestoreOptions(),
            )

            assertEquals(name, env.loadedJson, restored.toString())
        }
    }

    @Test
    fun `on-disk compact form survives the round trip byte for byte apart from upgrade fields`() {
        // The service stores the compact encoding; check the exact bytes, not only the tree.
        LegacyConfigFixtures.ALL.forEach { (name, json) ->
            val onDisk = compact(json)
            val reEncoded = JsonConfig.parse(onDisk).toString()

            assertEquals(name, compact(withoutVersion(onDisk)), withoutUpgradeFields(reEncoded))
        }
    }
}
