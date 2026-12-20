package org.frknkrc44.hma_oss.ui.redesign.settings

import icu.nullptr.hidemyapplist.common.Constants.CONFIG_VERSION_NO_SETTINGS
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.common.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupTransformerTest {

    private val adb = ReplacementItem("adb_enabled", "0")
    private val devOptions = ReplacementItem("development_settings_enabled", "0")

    private fun current() = JsonConfig(
        detailLog = true,
        maxLogSize = 1024,
        defaultConfig = AppConfig(useWhitelist = true),
        templates = mutableMapOf(
            "Root" to JsonConfig.Template(false, setOf("com.magisk", "com.gone")),
            "Local" to JsonConfig.Template(false, setOf("com.local")),
        ),
        settingsTemplates = mutableMapOf("Dev" to JsonConfig.SettingsTemplate(mutableSetOf(adb))),
        profiles = mutableMapOf("Banking" to AppConfig(applyTemplates = mutableSetOf("Root"), extraAppList = mutableSetOf("com.gone"))),
        scope = mutableMapOf(
            "com.bank" to AppConfig(
                applyTemplates = mutableSetOf("Root"),
                applySettingTemplates = mutableSetOf("Dev"),
                extraAppList = mutableSetOf("com.gone", "com.magisk"),
                profile = "Banking",
            ),
            "com.uninstalled" to AppConfig(),
            "com.local.only" to AppConfig(),
        ),
    )

    private fun backup() = JsonConfig(
        errorOnlyLog = true,
        maxLogSize = 256,
        templates = mutableMapOf("Root" to JsonConfig.Template(false, setOf("com.zygisk"))),
        settingsTemplates = mutableMapOf("Dev" to JsonConfig.SettingsTemplate(mutableSetOf(devOptions))),
        profiles = mutableMapOf("Games" to AppConfig()),
        scope = mutableMapOf(
            "com.bank" to AppConfig(useWhitelist = true),
            "com.game" to AppConfig(profile = "Games"),
        ),
    )

    private val installed = setOf("com.bank", "com.magisk", "com.local", "com.local.only", "com.game", "com.zygisk")

    // region Backup

    @Test
    fun `backup without settings uses the marker and keeps only item maps`() {
        val result = BackupTransformer.createBackup(current(), BackupSelection.all(current()), includeSettings = false)

        assertEquals(CONFIG_VERSION_NO_SETTINGS, result.configVersion)
        assertFalse(BackupTransformer.hasSettings(result))
        assertFalse(result.detailLog)
        assertEquals(512, result.maxLogSize)
        assertNull(result.defaultConfig)
        assertEquals(setOf("Root", "Local"), result.templates.keys)
        assertEquals(setOf("Dev"), result.settingsTemplates.keys)
        assertEquals(setOf("Banking"), result.profiles.keys)
        assertEquals(setOf("com.bank", "com.uninstalled", "com.local.only"), result.scope.keys)
    }

    @Test
    fun `backup with settings keeps the global options`() {
        val result = BackupTransformer.createBackup(current(), BackupSelection.all(current()), includeSettings = true)

        assertEquals(BuildConfig.CONFIG_VERSION, result.configVersion)
        assertTrue(result.detailLog)
        assertEquals(1024, result.maxLogSize)
        assertTrue(result.defaultConfig!!.useWhitelist)
    }

    @Test
    fun `backup drops unselected items and their references`() {
        val selection = BackupSelection.all(current())
            .with(BackupCategory.APPS, setOf("com.bank"))
            .with(BackupCategory.LISTS, setOf("Local"))
            .with(BackupCategory.PROFILES, emptySet())

        val result = BackupTransformer.createBackup(current(), selection, includeSettings = true)

        assertEquals(setOf("com.bank"), result.scope.keys)
        assertEquals(setOf("Local"), result.templates.keys)
        assertTrue(result.profiles.isEmpty())
        val bank = result.scope.getValue("com.bank")
        assertTrue(bank.applyTemplates.isEmpty())
        assertEquals(setOf("Dev"), bank.applySettingTemplates)
        assertNull(bank.profile)
    }

    @Test
    fun `backup does not modify the source config`() {
        val source = current()
        val before = source.toString()

        BackupTransformer.createBackup(source, BackupSelection(emptyMap()), includeSettings = false) { false }

        assertEquals(before, source.toString())
    }

    @Test
    fun `backup trims uninstalled apps when requested`() {
        val result = BackupTransformer.createBackup(current(), BackupSelection.all(current()), includeSettings = true) {
            it in installed
        }

        assertEquals(setOf("com.bank", "com.local.only"), result.scope.keys)
        assertEquals(setOf("com.magisk"), result.scope.getValue("com.bank").extraAppList)
        assertEquals(setOf("com.magisk"), result.templates.getValue("Root").appList)
        assertTrue(result.profiles.getValue("Banking").extraAppList.isEmpty())
    }

    // endregion

    // region Restore

    @Test
    fun `summary counts items and apps that are not installed`() {
        val summary = BackupTransformer.summarize(current(), installed)

        assertEquals(3, summary.apps)
        assertEquals(2, summary.lists)
        assertEquals(1, summary.settingOverrides)
        assertEquals(1, summary.profiles)
        assertEquals(1, summary.notInstalled)
        assertTrue(summary.hasSettings)
        assertNull(BackupTransformer.summarize(current(), null).notInstalled)
    }

    @Test
    fun `overwrite replaces every category and takes the backup settings`() {
        val result = BackupTransformer.prepareRestore(current(), backup(), BackupSelection.all(backup()), RestoreOptions())

        assertEquals(setOf("com.bank", "com.game"), result.scope.keys)
        assertEquals(setOf("Root"), result.templates.keys)
        assertEquals(setOf("com.zygisk"), result.templates.getValue("Root").appList)
        assertEquals(setOf(devOptions), result.settingsTemplates.getValue("Dev").settingsList)
        assertEquals(setOf("Games"), result.profiles.keys)
        assertEquals("Games", result.scope.getValue("com.game").profile)
        assertTrue(result.errorOnlyLog)
        assertFalse(result.detailLog)
        assertEquals(256, result.maxLogSize)
        assertNull(result.defaultConfig)
    }

    @Test
    fun `append keeps current items and the backup wins on name clashes`() {
        val options = RestoreOptions(
            overwriteApps = false,
            overwriteLists = false,
            overwriteSettingOverrides = false,
            overwriteProfiles = false,
        )

        val result = BackupTransformer.prepareRestore(current(), backup(), BackupSelection.all(backup()), options)

        assertEquals(setOf("com.bank", "com.game", "com.uninstalled", "com.local.only"), result.scope.keys)
        assertTrue(result.scope.getValue("com.bank").useWhitelist)
        assertEquals(setOf("Root", "Local"), result.templates.keys)
        assertEquals(setOf("com.zygisk"), result.templates.getValue("Root").appList)
        assertEquals(setOf(devOptions), result.settingsTemplates.getValue("Dev").settingsList)
        assertEquals(setOf("Games", "Banking"), result.profiles.keys)
    }

    @Test
    fun `each category follows its own overwrite option`() {
        // Legacy only appended setting overrides when apps or lists were appended too.
        val options = RestoreOptions(overwriteSettingOverrides = false)
        val local = current().apply {
            settingsTemplates["Local"] = JsonConfig.SettingsTemplate(mutableSetOf(adb))
        }

        val result = BackupTransformer.prepareRestore(local, backup(), BackupSelection.all(backup()), options)

        assertEquals(setOf("Dev", "Local"), result.settingsTemplates.keys)
        assertEquals(setOf("com.bank", "com.game"), result.scope.keys)
        assertEquals(setOf("Root"), result.templates.keys)
    }

    @Test
    fun `excluding settings keeps the current global options`() {
        val options = RestoreOptions(includeSettings = false)

        val result = BackupTransformer.prepareRestore(current(), backup(), BackupSelection.all(backup()), options)

        assertTrue(result.detailLog)
        assertFalse(result.errorOnlyLog)
        assertEquals(1024, result.maxLogSize)
        assertTrue(result.defaultConfig!!.useWhitelist)
        assertEquals(setOf("com.bank", "com.game"), result.scope.keys)
        assertEquals(setOf("Games"), result.profiles.keys)
    }

    @Test
    fun `backups saved without settings never restore global options`() {
        val withoutSettings = BackupTransformer.createBackup(backup(), BackupSelection.all(backup()), includeSettings = false)

        val result = BackupTransformer.prepareRestore(current(), withoutSettings, BackupSelection.all(withoutSettings), RestoreOptions())

        assertEquals(BuildConfig.CONFIG_VERSION, result.configVersion)
        assertTrue(result.detailLog)
        assertEquals(1024, result.maxLogSize)
        assertEquals(setOf("com.bank", "com.game"), result.scope.keys)
    }

    @Test
    fun `restore only imports selected items`() {
        val selection = BackupSelection.all(backup())
            .with(BackupCategory.APPS, setOf("com.bank"))
            .with(BackupCategory.PROFILES, emptySet())

        val result = BackupTransformer.prepareRestore(current(), backup(), selection, RestoreOptions(includeSettings = false))

        assertEquals(setOf("com.bank"), result.scope.keys)
        assertTrue(result.profiles.isEmpty())
    }

    @Test
    fun `links to profiles missing after the restore are cleared`() {
        val options = RestoreOptions(overwriteApps = false, overwriteProfiles = true)
        val selection = BackupSelection.all(backup()).with(BackupCategory.APPS, setOf("com.game"))

        val result = BackupTransformer.prepareRestore(current(), backup(), selection, options)

        // The appended local com.bank keeps its values but loses the link to the replaced "Banking"
        assertFalse("Banking" in result.profiles)
        val bank = result.scope.getValue("com.bank")
        assertNull(bank.profile)
        assertEquals(setOf("Root"), bank.applyTemplates)
        assertEquals("Games", result.scope.getValue("com.game").profile)
    }

    @Test
    fun `restore trims uninstalled apps from the backup only`() {
        val options = RestoreOptions(overwriteApps = false)
        val backup = backup().apply { scope["com.not.here"] = AppConfig() }

        val result = BackupTransformer.prepareRestore(current(), backup, BackupSelection.all(backup), options) {
            it in installed
        }

        assertFalse("com.not.here" in result.scope)
        // Current apps are appended untouched, like the legacy screen
        assertTrue("com.uninstalled" in result.scope)
    }

    @Test
    fun `restore does not modify its inputs`() {
        val current = current()
        val backup = backup()
        val before = current.toString() to backup.toString()

        BackupTransformer.prepareRestore(current, backup, BackupSelection.all(backup), RestoreOptions(overwriteApps = false)) { false }

        assertEquals(before, current.toString() to backup.toString())
    }

    @Test
    fun `round trip through JSON`() {
        val json = BackupTransformer.createBackup(current(), BackupSelection.all(current()), includeSettings = false).toString()

        val parsed = BackupTransformer.parse(json)

        assertEquals(CONFIG_VERSION_NO_SETTINGS, parsed.configVersion)
        assertEquals(setOf("Banking"), parsed.profiles.keys)
    }

    // endregion

    // region Version check

    private fun withVersion(version: Int) = JsonConfig.parse(backup().toString()).also { it.configVersion = version }

    @Test
    fun `backup older than the minimum version is refused`() {
        val result = BackupTransformer.compatibility(withVersion(64), appVersion = 96, minVersion = 65)

        assertEquals(BackupCompatibility.TooOld(backupVersion = 64, minVersion = 65), result)
    }

    @Test
    fun `backup without global options is accepted whatever the minimum`() {
        val noSettings = BackupTransformer.createBackup(backup(), BackupSelection.all(backup()), includeSettings = false)

        assertEquals(BackupCompatibility.Compatible, BackupTransformer.compatibility(noSettings, appVersion = 96, minVersion = 65))
    }

    @Test
    fun `backups between the minimum and the current version are accepted`() {
        assertEquals(BackupCompatibility.Compatible, BackupTransformer.compatibility(withVersion(65), appVersion = 96, minVersion = 65))
        assertEquals(BackupCompatibility.Compatible, BackupTransformer.compatibility(withVersion(96), appVersion = 96, minVersion = 65))
    }

    @Test
    fun `backup from a newer version is accepted with a warning`() {
        val result = BackupTransformer.compatibility(withVersion(97), appVersion = 96, minVersion = 65)

        assertEquals(BackupCompatibility.Newer(backupVersion = 97, appVersion = 96), result)
    }

    @Test
    fun `version check defaults to the build constants`() {
        assertEquals(BackupCompatibility.Compatible, BackupTransformer.compatibility(current()))
        assertTrue(BackupTransformer.compatibility(withVersion(BuildConfig.MIN_BACKUP_VERSION - 1)) is BackupCompatibility.TooOld)
    }

    // endregion
}
