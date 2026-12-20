package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.data.AppConfigEdits.materializeProfile
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.regression.LegacyConfigFixtures.loadedByManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every [ConfigRepository] write followed by Undo restores the stored JSON byte for byte, on
 * an upgraded legacy config and on a config with profiles. (`ConfigRepositoryTest` covers
 * restrict / setMode / updateProfile; this covers the rest.)
 */
class UndoRoundTripTest {

    private class Op(val name: String, val needsProfiles: Boolean = false, val run: ConfigRepository.() -> EditResult<*>)

    private val item = ReplacementItem("screen_off_timeout", null, "system")

    private val ops = listOf(
        Op("restrict") { restrict(listOf(NEW_APP)) },
        Op("restrict with base") { restrict(listOf(NEW_APP), AppConfig(useWhitelist = true)) },
        Op("unrestrict") { unrestrict(listOf(SIMPLE, BANK)) },
        Op("setAppConfig") { setAppConfig(NEW_APP, AppConfig(useWhitelist = true, excludeSystemApps = false)) },
        Op("editApp") { editApp(BANK) { it.hideInstallationSource = false; it.restrictedZygotePermissions = listOf(1015) } },
        Op("setMode to show-only") { setMode(BANK, true) },
        Op("setMode to hide") { setMode(GAME, false) },
        Op("addLists") { addLists(listOf(SIMPLE, NEW_APP, GAME), listOf(ROOT_HIDE)) },
        Op("removeList") { removeList(BANK, ROOT_HIDE) },
        Op("setExtraLists") { setExtraLists(BANK, listOf("com.a"), listOf("com.b")) },
        Op("setPresets") { setPresets(SIMPLE, listOf("xposed", "sus_apps")) },
        Op("setSettingsPresets") { setSettingsPresets(SIMPLE, listOf("dev_options")) },
        Op("setSettingTemplates") { setSettingTemplates(SIMPLE, listOf(DEV_OFF)) },
        Op("setExtraSettings") { setExtraSettings(SIMPLE, listOf(item)) },
        Op("copySetup merge") { copySetup(BANK, listOf(SIMPLE, NEW_APP), CopyMode.MERGE) },
        Op("copySetup replace") { copySetup(GAME, listOf(SIMPLE, BANK), CopyMode.REPLACE) },
        Op("setDefaultConfig clear") { setDefaultConfig(null) },
        Op("setDefaultConfig set") { setDefaultConfig(AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW))) },
        Op("setIgnoredPackagesForPresets") { setIgnoredPackagesForPresets(listOf("com.never")) },
        Op("createList") { createList("New list", false, listOf("com.a", "com.b")) },
        Op("renameList") { renameList(ROOT_HIDE, "Renamed") },
        Op("duplicateList") { duplicateList(ROOT_HIDE, "Copy") },
        Op("deleteList") { deleteList(ROOT_HIDE) },
        Op("setListMembers") { setListMembers(ROOT_HIDE, listOf("com.z", "com.topjohnwu.magisk")) },
        Op("setListUsers") { setListUsers(ROOT_HIDE, listOf(SIMPLE, NEW_APP)) },
        Op("createSettingsTemplate") { createSettingsTemplate("Screen", listOf(item)) },
        Op("renameSettingsTemplate") { renameSettingsTemplate(DEV_OFF, "Dev renamed") },
        Op("duplicateSettingsTemplate") { duplicateSettingsTemplate(DEV_OFF, "Dev copy") },
        Op("deleteSettingsTemplate") { deleteSettingsTemplate(DEV_OFF) },
        Op("setSettingsTemplateItems") { setSettingsTemplateItems(DEV_OFF, listOf(item)) },
        Op("setSettingsTemplateUsers") { setSettingsTemplateUsers(DEV_OFF, listOf(SIMPLE, NEW_APP)) },
        Op("createProfile") { createProfile("Fresh", AppConfig(applyPresets = mutableSetOf("root_apps"))) },
        Op("createProfileFromApp") { createProfileFromApp("From bank", BANK) },
        Op("duplicateProfile", needsProfiles = true) { duplicateProfile(BANKING, "Banking 2") },
        Op("updateProfile", needsProfiles = true) { updateProfile(BANKING, AppConfig(hideInstallationSource = true)) },
        Op("renameProfile", needsProfiles = true) { renameProfile(BANKING, "Bank") },
        Op("deleteProfile", needsProfiles = true) { deleteProfile(BANKING) },
        Op("linkProfile", needsProfiles = true) { linkProfile(listOf(SIMPLE, NEW_APP), BANKING) },
        Op("setProfileUsers", needsProfiles = true) { setProfileUsers(BANKING, listOf(SIMPLE)) },
        Op("detach", needsProfiles = true) { detach(LINKED) },
        Op("reapplyProfile", needsProfiles = true) { reapplyProfile(DRIFTED) },
    )

    private fun legacyBase(): JsonConfig = loadedByManager(LegacyConfigFixtures.FULL)

    private fun profileBase(): JsonConfig = legacyBase().apply {
        val body = AppConfig.parse(scope.getValue(BANK).toString())
        profiles[BANKING] = body
        scope[LINKED] = materializeProfile(BANKING, body)
        scope[DRIFTED] = materializeProfile(BANKING, body).apply { hideInstallationSource = !hideInstallationSource }
        defaultConfig = materializeProfile(BANKING, body)
    }

    private fun repoOn(base: JsonConfig): Pair<FakeConfigStore, ConfigRepository> {
        val store = FakeConfigStore(base)
        return store to ConfigRepository(
            store = store,
            appPresetNames = { AppPresets.instance.presetNames.toSet() },
            settingsPresetNames = { SettingsPresets.instance.presetNames.toSet() },
        )
    }

    private fun assertUndoRestoresBytes(label: String, base: JsonConfig, op: Op) {
        val (store, repo) = repoOn(base)
        val before = store.json

        val result = op.run(repo)

        assertTrue("$label: ${op.name} failed: $result", result is EditResult.Success)
        assertTrue("$label: ${op.name} reported no change", (result as EditResult.Success).changed)
        assertNotEquals("$label: ${op.name} did not change the store", before, store.json)

        assertTrue("$label: ${op.name} undo failed", repo.undo() is EditResult.Success)

        assertEquals("$label: ${op.name}", before, store.json)
        assertEquals("$label: ${op.name}", before, repo.config.value.toString())
        assertFalse("$label: ${op.name}", repo.canUndo.value)
    }

    @Test
    fun `every operation is undone byte-identically on an upgraded legacy config`() {
        ops.filterNot { it.needsProfiles }.forEach { assertUndoRestoresBytes("legacy", legacyBase(), it) }
    }

    @Test
    fun `every operation is undone byte-identically on a config with profiles`() {
        ops.forEach { assertUndoRestoresBytes("profiles", profileBase(), it) }
    }

    @Test
    fun `a chain of every operation unwinds step by step`() {
        val (store, repo) = repoOn(profileBase())
        val states = mutableListOf(store.json)
        // Fresh names so that each step applies to the result of the previous one
        listOf<ConfigRepository.() -> EditResult<*>>(
            { restrict(listOf(NEW_APP)) },
            { setMode(BANK, true) },
            { createList("Chain", true, listOf("com.a")) },
            { addLists(listOf(BANK), listOf("Chain")) },
            { setExtraLists(BANK, listOf("com.x"), emptyList()) },
            { createSettingsTemplate("Chain set", listOf(item)) },
            { setSettingTemplates(SIMPLE, listOf("Chain set")) },
            { updateProfile(BANKING, AppConfig(useWhitelist = true)) },
            { linkProfile(listOf(SIMPLE), BANKING) },
            { deleteList(ROOT_HIDE) },
            { setDefaultConfig(null) },
        ).forEachIndexed { index, op ->
            val result = op(repo)
            assertTrue("step $index: $result", result is EditResult.Success && result.changed)
            states += store.json
        }
        states.removeAt(states.lastIndex)

        repeat(states.size) {
            assertTrue(repo.undo() is EditResult.Success)
            assertEquals(states.removeAt(states.lastIndex), store.json)
        }
        assertFalse(repo.canUndo.value)
    }

    // region Legacy remnants (empty lists saved by the classic screens or "Clear uninstalled")

    private fun remnantsBase(): JsonConfig = loadedByManager(LegacyConfigFixtures.LEGACY_REMNANTS)

    @Test
    fun `pre-existing empty lists don't block unrelated edits and undo restores them`() {
        val remnantOps = listOf(
            Op("restrict") { restrict(listOf(NEW_APP)) },
            Op("setMode") { setMode("com.legacy.app", true) },
            Op("createList") { createList("New", false, listOf("com.a")) },
            Op("setListMembers on the empty list") { setListMembers("Empty", listOf("com.a")) },
            Op("deleteList on the empty list") { deleteList("Empty") },
            Op("setSettingsTemplateItems on the empty set") { setSettingsTemplateItems("Nothing", listOf(item)) },
            Op("createProfile") { createProfile("P", AppConfig()) },
        )
        remnantOps.forEach { assertUndoRestoresBytes("remnants", remnantsBase(), it) }
    }

    @Test
    fun `edits still cannot create or leave an empty list`() {
        val (store, repo) = repoOn(remnantsBase())

        assertEquals(ConfigError.EmptyMembers("New"), (repo.createList("New", false, emptyList()) as EditResult.Failure).error)
        assertEquals(ConfigError.EmptyMembers(ROOT_HIDE), (repo.setListMembers(ROOT_HIDE, emptyList()) as EditResult.Failure).error)
        assertEquals(ConfigError.EmptyMembers("Set"), (repo.createSettingsTemplate("Set", emptyList()) as EditResult.Failure).error)
        assertEquals(0, store.writes)
    }

    // endregion

    private companion object {
        const val BANK = "com.bank.app"
        const val GAME = "com.game.app"
        const val SIMPLE = "com.simple.app"
        const val NEW_APP = "com.new.app"
        const val LINKED = "com.linked.one"
        const val DRIFTED = "com.linked.drift"
        const val ROOT_HIDE = "Root hide"
        const val ALLOW = "Bank ✓ allow"
        const val DEV_OFF = "Dev off"
        const val BANKING = "Banking"
    }
}
