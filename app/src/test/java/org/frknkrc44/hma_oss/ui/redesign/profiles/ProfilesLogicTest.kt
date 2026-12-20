package org.frknkrc44.hma_oss.ui.redesign.profiles

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.test.runTest
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.data.ProfileUsersChange
import org.frknkrc44.hma_oss.data.Usage
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilesLogicTest {

    private fun plural(id: Int, count: Int) = UiText.Plural(id, count, listOf(count))

    @Test
    fun `summary counts lists, smart lists, extra apps, overrides and advanced options`() {
        val config = profilesFixture()
        val body = AppConfig(
            applyTemplates = mutableSetOf(HIDE_ROOT, "Deleted list"),
            applyPresets = mutableSetOf("root_apps"),
            extraAppList = mutableSetOf("a", "b"),
            extraOppositeAppList = mutableSetOf("c"),
            applySettingsPresets = mutableSetOf("preset"),
            extraSettings = JsonConfig.SettingsTemplate(mutableSetOf(ReplacementItem("x", "1"))),
            hideInstallationSource = true,
            excludeVoldIsolation = true,
        )

        assertEquals(
            ProfileSummary(
                useWhitelist = false,
                lists = 1,
                smartLists = 1,
                alsoHide = 2,
                alwaysShow = 1,
                settingOverrides = 2,
                advanced = 2,
            ),
            ProfilesLogic.summaryOf(body, config),
        )
    }

    @Test
    fun `dependent installation source options only count when the source is hidden`() {
        assertEquals(0, ProfilesLogic.advancedCount(AppConfig(hideSystemInstallationSource = true)))
        assertEquals(
            3,
            ProfilesLogic.advancedCount(
                AppConfig(hideInstallationSource = true, hideSystemInstallationSource = true, excludeTargetInstallationSource = true),
            ),
        )
        assertEquals(1, ProfilesLogic.advancedCount(AppConfig(restrictedZygotePermissions = listOf(1, 2))))
    }

    @Test
    fun `row subtitle names the mode and what is chosen`() {
        assertEquals(
            listOf(
                UiText.Res(R.string.profiles_mode_hide_short),
                plural(R.plurals.profiles_count_lists, 2),
                plural(R.plurals.profiles_count_individual_apps, 3),
            ),
            ProfilesLogic.rowSubtitle(ProfileSummary(useWhitelist = false, lists = 2, alsoHide = 1, alwaysShow = 2)),
        )
        assertEquals(
            listOf(
                UiText.Res(R.string.profiles_mode_show_only_short),
                UiText.Res(R.string.profiles_nothing_allowed),
                plural(R.plurals.profiles_count_setting_overrides, 1),
            ),
            ProfilesLogic.rowSubtitle(ProfileSummary(useWhitelist = true, settingOverrides = 1)),
        )
    }

    @Test
    fun `hide mode lines group by meaning`() {
        val lines = ProfilesLogic.summaryLines(
            ProfileSummary(useWhitelist = false, lists = 1, smartLists = 2, alsoHide = 3, alwaysShow = 4, advanced = 1),
        )
        assertEquals(
            listOf(
                SummaryLine(R.string.profiles_line_mode, listOf(UiText.Res(R.string.profiles_mode_hide))),
                SummaryLine(
                    R.string.profiles_line_hides,
                    listOf(
                        plural(R.plurals.profiles_count_lists, 1),
                        plural(R.plurals.profiles_count_smart_lists, 2),
                        plural(R.plurals.profiles_count_apps, 3),
                    ),
                ),
                SummaryLine(R.string.profiles_line_always_shows, listOf(plural(R.plurals.profiles_count_apps, 4))),
                SummaryLine(null, listOf(plural(R.plurals.profiles_count_advanced, 1))),
            ),
            lines,
        )
    }

    @Test
    fun `show-only mode lists allowed apps and smart lists as also hidden`() {
        val lines = ProfilesLogic.summaryLines(ProfileSummary(useWhitelist = true, lists = 1, smartLists = 1, alwaysShow = 2))
        assertEquals(
            listOf(R.string.profiles_line_mode, R.string.profiles_line_allows, R.string.profiles_line_also_hides),
            lines.map { it.label },
        )
        assertEquals(
            listOf(plural(R.plurals.profiles_count_lists, 1), plural(R.plurals.profiles_count_apps, 2)),
            lines[1].parts,
        )
    }

    @Test
    fun `empty profile explains what to do next`() {
        val lines = ProfilesLogic.summaryLines(ProfileSummary(useWhitelist = false))
        assertEquals(2, lines.size)
        assertEquals(SummaryLine(null, listOf(UiText.Res(R.string.profiles_summary_empty_hide))), lines[1])
    }

    @Test
    fun `profile items report users, out-of-sync apps and defaults`() {
        val items = ProfilesLogic.profileItems(profilesFixture())

        assertEquals(listOf(BANKING, GAMES), items.map { it.name })
        val banking = items.first()
        assertEquals(2, banking.users)
        assertEquals(1, banking.outOfSync)
        assertTrue(banking.usedByDefaults)
        assertEquals(0, items[1].users)
        assertNull(ProfilesLogic.outOfSyncWarning(items[1]))
        assertEquals(plural(R.plurals.profiles_out_of_sync_warning, 1), ProfilesLogic.outOfSyncWarning(banking))
    }

    @Test
    fun `usage text`() {
        assertEquals(
            listOf(plural(R.plurals.profiles_used_by, 2), UiText.Res(R.string.profiles_used_by_defaults)),
            ProfilesLogic.usageText(2, usedByDefaults = true),
        )
        assertEquals(listOf(UiText.Res(R.string.profiles_not_used)), ProfilesLogic.usageText(0, usedByDefaults = false))
    }

    @Test
    fun `out-of-sync apps and usage of a profile`() {
        val config = profilesFixture()
        assertEquals(setOf(DRIFTED), ProfilesLogic.outOfSyncApps(config, BANKING))
        assertEquals(Usage(apps = setOf(LINKED, DRIFTED), defaultConfig = true), ProfilesLogic.usage(config, BANKING))
    }

    @Test
    fun `replaced setups are restricted apps with a different setup that are not linked yet`() {
        val config = profilesFixture()
        val picked = setOf(LINKED, DRIFTED, SAME_AS_BANKING, OTHER, "com.unrestricted")

        assertEquals(setOf(OTHER), ProfilesLogic.replacedSetups(config, BANKING, picked))
        assertEquals(emptySet<String>(), ProfilesLogic.replacedSetups(config, "Nope", picked))
    }

    @Test
    fun `users message mentions created and unlinked apps`() {
        val message = ProfilesLogic.usersChangeMessage(
            BANKING,
            3,
            ProfileUsersChange(linked = setOf("a", "b"), created = setOf("a"), unlinked = setOf("c", "d")),
        )
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.profiles_users_saved, 3, listOf(3, BANKING)),
                plural(R.plurals.profiles_users_created, 1),
                plural(R.plurals.profiles_users_unlinked, 2),
            ),
            message,
        )
    }

    @Test
    fun `delete consequence`() {
        assertEquals(
            listOf(plural(R.plurals.profiles_delete_consequence, 2), UiText.Res(R.string.profiles_delete_consequence_defaults)),
            ProfilesLogic.deleteConsequence(Usage(apps = setOf("a", "b"), defaultConfig = true)),
        )
        assertEquals(listOf(UiText.Res(R.string.profiles_delete_unused)), ProfilesLogic.deleteConsequence(Usage(emptySet())))
    }

    @Test
    fun `suggestions skip linked apps and dismissed groups`() {
        val config = profilesFixture().apply {
            scope["com.twin1"] = AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT), hideInstallationSource = true)
            scope["com.twin2"] = AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT), hideInstallationSource = true)
        }
        val groups = ProfilesLogic.suggestions(config, emptySet())
        assertEquals(listOf(setOf("com.twin1", "com.twin2")), groups)
        assertEquals(emptyList<Set<String>>(), ProfilesLogic.suggestions(config, setOf(setOf("com.twin1", "com.twin2"))))
    }

    @Test
    fun `free name skips taken names`() {
        assertEquals("Setup 3", ProfilesLogic.freeName(setOf("Setup 1", "Setup 2")) { "Setup $it" })
    }

    @Test
    fun `create from group links every app and is reverted by two undos`() {
        val store = FakeConfigStore(groupFixture())
        val repo = ConfigRepository(store)
        val before = store.json

        val outcome = ProfilesLogic.createFromGroup(repo, " Twins ", listOf("com.twin1", "com.twin2", "com.twin3"))

        assertEquals(EditResult.Success("Twins"), outcome.result)
        assertEquals(2, outcome.undoSteps)
        val config = repo.config.value
        assertEquals(listOf("Twins", "Twins", "Twins"), listOf("com.twin1", "com.twin2", "com.twin3").map { config.scope.getValue(it).profile })
        assertFalse(ConfigRepository.outOfSync(config, "com.twin3"))

        runTest { assertTrue(undoSteps(outcome.undoSteps) { repo.undo() }.isSuccess) }
        assertEquals(before, store.json)
    }

    @Test
    fun `create from a single app needs one undo`() {
        val repo = ConfigRepository(FakeConfigStore(groupFixture()))
        val outcome = ProfilesLogic.createFromGroup(repo, "Solo", listOf("com.twin1"))
        assertEquals(1, outcome.undoSteps)
        assertEquals("Solo", repo.config.value.scope.getValue("com.twin1").profile)
    }

    @Test
    fun `create from group fails without changes when the name is taken`() {
        val store = FakeConfigStore(groupFixture().apply { profiles["Twins"] = AppConfig() })
        val repo = ConfigRepository(store)
        val before = store.json

        val outcome = ProfilesLogic.createFromGroup(repo, "Twins", listOf("com.twin1", "com.twin2"))

        assertEquals(EditResult.Failure(ConfigError.DuplicateName("Twins")), outcome.result)
        assertEquals(0, outcome.undoSteps)
        assertEquals(before, store.json)
    }

    @Test
    fun `create from group rolls the profile back when linking fails`() {
        // Writes: 1 create (allowed), 2 link (refused), 3 rollback (allowed or refused)
        fun attempt(rollbackAllowed: Boolean): Pair<MultiStepResult<String>, Boolean> {
            var checks = 0
            val store = FakeConfigStore(groupFixture())
            val repo = ConfigRepository(store, isWritable = { ++checks != 2 && (checks != 3 || rollbackAllowed) })
            val before = store.json
            return ProfilesLogic.createFromGroup(repo, "Twins", listOf("com.twin1", "com.twin2")) to (store.json == before)
        }

        val (rolledBack, unchanged) = attempt(rollbackAllowed = true)
        assertEquals(EditResult.Failure(ConfigError.ReadOnly), rolledBack.result)
        assertEquals(0, rolledBack.undoSteps)
        assertTrue(unchanged)

        val (kept, changed) = attempt(rollbackAllowed = false)
        assertEquals(EditResult.Failure(ConfigError.ReadOnly), kept.result)
        assertEquals(1, kept.undoSteps)
        assertFalse(changed)
    }

    @Test
    fun `create applies the starting point`() {
        val repo = ConfigRepository(FakeConfigStore(profilesFixture()))

        assertEquals(EditResult.Success("Empty"), ProfilesLogic.create(repo, "Empty", ProfileStart.Empty))
        assertEquals(AppConfig(), repo.config.value.profiles.getValue("Empty"))

        ProfilesLogic.create(repo, "From defaults", ProfileStart.FromDefaults)
        val fromDefaults = repo.config.value.profiles.getValue("From defaults")
        assertNull(fromDefaults.profile)
        assertEquals(setOf(HIDE_ROOT), fromDefaults.applyTemplates)

        ProfilesLogic.create(repo, "From app", ProfileStart.FromApp(OTHER, link = false))
        assertEquals(setOf("Other list"), repo.config.value.profiles.getValue("From app").applyTemplates)
        assertNull(repo.config.value.scope.getValue(OTHER).profile)

        ProfilesLogic.create(repo, "Linked", ProfileStart.FromApp(OTHER, link = true))
        assertEquals("Linked", repo.config.value.scope.getValue(OTHER).profile)
    }

    @Test
    fun `undo steps stop at the first failure`() = runTest {
        var calls = 0
        val failing: suspend () -> EditResult<Unit> = {
            calls++
            if (calls == 2) EditResult.Failure(ConfigError.NothingToUndo) else EditResult.Success(Unit)
        }
        assertEquals(EditResult.Failure(ConfigError.NothingToUndo), undoSteps(3, failing))
        assertEquals(2, calls)
        assertEquals(EditResult.Success(Unit), undoSteps(0, failing))
    }

    private fun groupFixture() = JsonConfig(
        templates = mutableMapOf(HIDE_ROOT to JsonConfig.Template(false, setOf("com.magisk"))),
        scope = mutableMapOf(
            "com.twin1" to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
            "com.twin2" to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
            "com.twin3" to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT), hideInstallationSource = true),
        ),
    )
}
