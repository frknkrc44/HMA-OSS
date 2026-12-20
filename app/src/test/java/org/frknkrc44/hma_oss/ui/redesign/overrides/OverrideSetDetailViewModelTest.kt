package org.frknkrc44.hma_oss.ui.redesign.overrides

import androidx.lifecycle.SavedStateHandle
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OverrideSetDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val rows = MutableStateFlow(listOf(row(APP, "App"), row(LINKED, "Linked"), row(FRESH, "Fresh")))
    private val source = FakeOverrideSource()
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = ConfigRepository(FakeConfigStore(fixture()))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(name: String? = null, builtIn: Boolean = false, packageName: String? = null) =
        OverrideSetDetailViewModel(
            SavedStateHandle(mapOf("name" to name, "builtIn" to builtIn, "packageName" to packageName)),
            repo,
            rows,
            source,
            dispatcher,
            String.CASE_INSENSITIVE_ORDER,
        ).also { advanceUntilIdle() }

    private suspend fun OverrideSetDetailViewModel.nextEdit() = events.first() as OverrideEvent.Edit

    private fun OverrideSetDetailViewModel.shared() = state.value as OverrideDetailState.Shared

    @Test
    fun `shared set shows items, users and other uses`() = runTest(dispatcher) {
        val state = viewModel(SET).shared()
        assertEquals(listOf(ADB, MOCK), state.items)
        assertEquals(listOf(APP, LINKED), state.users.map { it.packageName })
        assertEquals(setOf(PROFILE), state.usage.profiles)
        assertTrue(state.usage.defaultConfig)
        assertEquals(setOf(SET, OTHER), state.allNames)
    }

    @Test
    fun `editing an item saves the set and undo restores it`() = runTest(dispatcher) {
        val vm = viewModel(SET)
        vm.openEditor(ADB)
        val changed = ADB.copy(value = "1")
        vm.saveItem(ADB, changed)
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(listOf(UiText.Res(R.string.overrides_item_saved, listOf("adb_enabled"))), edit.message)
        assertNull(vm.editor.value)
        assertEquals(listOf(changed, MOCK), vm.shared().items)
        assertTrue(edit.result is EditResult.Success)

        repo.undo()
        advanceUntilIdle()
        assertEquals(listOf(ADB, MOCK), vm.shared().items)
    }

    @Test
    fun `removing the last item of a shared set is rejected`() = runTest(dispatcher) {
        val vm = viewModel(OTHER)
        vm.removeItem(MOCK)
        advanceUntilIdle()

        assertEquals(EditResult.Failure(ConfigError.EmptyMembers(OTHER)), vm.nextEdit().result)
        assertEquals(listOf(MOCK), vm.shared().items)
    }

    @Test
    fun `quick add of an overridden setting edits that entry`() = runTest(dispatcher) {
        val vm = viewModel(SET)
        vm.openEditor(null, MOCK.copy(value = "1"))
        assertEquals(MOCK, vm.editor.value?.original)
        vm.openEditor(null, ReplacementItem("android_id", "abc", "secure"))
        assertNull(vm.editor.value?.original)
    }

    @Test
    fun `rename follows the new name and returns on undo`() = runTest(dispatcher) {
        val vm = viewModel(SET)
        vm.rename(" Renamed ")
        advanceUntilIdle()
        val edit = vm.nextEdit()
        assertEquals("Renamed", vm.shared().name)
        assertEquals(setOf("Renamed"), repo.config.value.scope.getValue(APP).applySettingTemplates)

        repo.undo()
        edit.onUndone?.invoke()
        advanceUntilIdle()
        assertEquals(SET, vm.shared().name)
    }

    @Test
    fun `used by restricts new apps and unlinks profile users`() = runTest(dispatcher) {
        val vm = viewModel(OTHER)
        vm.setUsers(setOf(FRESH, LINKED))
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(OverrideLogic.usersChangeMessage(OTHER, 2, 1), edit.message)
        assertEquals(setOf(LINKED), (edit.result as EditResult.Success<*>).detachedFromProfile)
        assertTrue(OTHER in repo.config.value.scope.getValue(FRESH).applySettingTemplates)
    }

    @Test
    fun `delete shows the deleted state until undone`() = runTest(dispatcher) {
        val vm = viewModel(SET)
        vm.delete()
        advanceUntilIdle()
        val edit = vm.nextEdit()
        assertTrue(edit.navigateUpIfKept)
        assertEquals(OverrideDetailState.Deleted(SET), vm.state.value)
        assertFalse(SET in repo.config.value.scope.getValue(APP).applySettingTemplates)

        repo.undo()
        edit.onUndone?.invoke()
        advanceUntilIdle()
        assertEquals(SET, vm.shared().name)
    }

    @Test
    fun `new set keeps drafts until created with at least one item`() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(OverrideDetailState.New(emptyList()), vm.state.value)

        vm.create("Empty")
        advanceUntilIdle()
        assertEquals(EditResult.Failure(ConfigError.EmptyMembers("Empty")), vm.nextEdit().result)

        vm.saveItem(null, ADB)
        advanceUntilIdle()
        assertEquals(OverrideDetailState.New(listOf(ADB)), vm.state.value)
        assertEquals(setOf(SET, OTHER), repo.config.value.settingsTemplates.keys)

        vm.create(" Fresh set ")
        advanceUntilIdle()
        val edit = vm.nextEdit()
        assertTrue(edit.navigateUpIfUndone)
        assertEquals(listOf(UiText.Res(R.string.overrides_set_created, listOf("Fresh set"))), edit.message)
        assertEquals("Fresh set", vm.shared().name)
        assertEquals(setOf(ADB), repo.config.value.settingsTemplates.getValue("Fresh set").settingsList)
    }

    @Test
    fun `built-in set is read-only with sorted items and usage`() = runTest(dispatcher) {
        val state = viewModel(BUILT_IN, builtIn = true).state.value as OverrideDetailState.BuiltIn
        assertEquals(listOf("a_setting", "z_setting"), state.items.map { it.name })
        assertEquals(listOf(APP, LINKED), state.users.map { it.packageName })
        assertEquals(OverrideDetailState.Missing("nope"), viewModel("nope", builtIn = true).state.value)
    }

    @Test
    fun `per-app overrides edit extra settings and allow an empty set`() = runTest(dispatcher) {
        val vm = viewModel(packageName = LINKED)
        val state = vm.state.value as OverrideDetailState.PerApp
        assertEquals("Linked", state.label)
        assertEquals(PROFILE, state.profileName)
        assertEquals(listOf(SET), state.sharedSets.map { it.name })
        assertEquals(listOf("gone"), state.missingShared)
        assertEquals(listOf(BUILT_IN), state.builtInSets.map { it.name })
        assertEquals(2, state.builtInSets.single().itemCount)

        vm.saveItem(null, MOCK)
        advanceUntilIdle()
        val added = vm.nextEdit()
        assertEquals(setOf(LINKED), (added.result as EditResult.Success<*>).detachedFromProfile)
        assertEquals(listOf(MOCK), (vm.state.value as OverrideDetailState.PerApp).items)

        vm.removeItem(MOCK)
        advanceUntilIdle()
        assertTrue(vm.nextEdit().result is EditResult.Success)
        assertEquals(emptySet<ReplacementItem>(), repo.config.value.scope.getValue(LINKED).extraSettings.settingsList)
    }

    private fun TestScope.ownerViewModel(editDefaults: Boolean = false, profileName: String? = null) =
        OverrideSetDetailViewModel(
            SavedStateHandle(mapOf("editDefaults" to editDefaults, "profileName" to profileName)),
            repo,
            rows,
            source,
            dispatcher,
            String.CASE_INSENSITIVE_ORDER,
        ).also { advanceUntilIdle() }

    @Test
    fun `defaults overrides edit the default config and unlink linked defaults`() = runTest(dispatcher) {
        repo.setDefaultConfig(AppConfig(profile = PROFILE))
        val vm = ownerViewModel(editDefaults = true)
        val state = vm.state.value as OverrideDetailState.PerApp
        assertEquals(OverrideOwner.Defaults, state.owner)
        assertEquals(PROFILE, state.profileName)
        assertEquals(listOf(SET), state.sharedSets.map { it.name })

        vm.saveItem(null, MOCK)
        advanceUntilIdle()
        val edit = vm.nextEdit()
        assertTrue(edit.result is EditResult.Success)
        assertEquals(
            listOf(
                UiText.Res(R.string.overrides_item_saved, listOf(MOCK.name)),
                UiText.Res(R.string.app_detail_msg_defaults_unlinked, listOf(PROFILE)),
            ),
            edit.message,
        )
        val defaults = repo.config.value.defaultConfig!!
        assertEquals(setOf(MOCK), defaults.extraSettings.settingsList)
        assertNull(defaults.profile)
        // Other values are kept, nothing else changes
        assertEquals(setOf(SET), defaults.applySettingTemplates)
        assertEquals(emptySet<ReplacementItem>(), repo.config.value.scope.getValue(APP).extraSettings.settingsList)

        repo.undo()
        advanceUntilIdle()
        assertEquals(PROFILE, repo.config.value.defaultConfig!!.profile)
        assertEquals(emptyList<ReplacementItem>(), (vm.state.value as OverrideDetailState.PerApp).items)
    }

    @Test
    fun `profile overrides edit the profile body and sync linked apps`() = runTest(dispatcher) {
        val vm = ownerViewModel(profileName = PROFILE)
        val state = vm.state.value as OverrideDetailState.PerApp
        assertEquals(OverrideOwner.Profile(PROFILE), state.owner)
        assertEquals(1, state.linkedApps)
        assertNull(state.profileName)

        vm.saveItem(null, ADB)
        advanceUntilIdle()
        val edit = vm.nextEdit()
        assertEquals(
            listOf(
                UiText.Res(R.string.overrides_item_saved, listOf(ADB.name)),
                UiText.Plural(R.plurals.app_detail_msg_synced, 1, listOf(1)),
            ),
            edit.message,
        )
        val cfg = repo.config.value
        assertEquals(setOf(ADB), cfg.profiles.getValue(PROFILE).extraSettings.settingsList)
        assertEquals(setOf(ADB), cfg.scope.getValue(LINKED).extraSettings.settingsList)
        assertEquals(PROFILE, cfg.scope.getValue(LINKED).profile)
        assertEquals(emptySet<ReplacementItem>(), cfg.defaultConfig!!.extraSettings.settingsList)
    }

    @Test
    fun `defaults that are off and missing profiles are not editable`() = runTest(dispatcher) {
        assertEquals(
            OverrideDetailState.OwnerUnavailable(OverrideOwner.Profile("nope")),
            ownerViewModel(profileName = "nope").state.value,
        )
        repo.setDefaultConfig(null)
        assertEquals(OverrideDetailState.OwnerUnavailable(OverrideOwner.Defaults), ownerViewModel(editDefaults = true).state.value)
    }

    @Test
    fun `per-app overrides of an unrestricted app are not editable`() = runTest(dispatcher) {
        assertEquals(OverrideDetailState.NotRestricted(FRESH, "Fresh"), viewModel(packageName = FRESH).state.value)
    }

    @Test
    fun `setting names are cached only once the service answered`() = runTest(dispatcher) {
        val vm = viewModel(SET)
        assertEquals(emptyList<String>(), vm.settingNames(OverrideDatabase.GLOBAL))
        source.names = listOf("adb_enabled")
        assertEquals(listOf("adb_enabled"), vm.settingNames(OverrideDatabase.GLOBAL))
        source.names = listOf("changed")
        assertEquals(listOf("adb_enabled"), vm.settingNames(OverrideDatabase.GLOBAL))
        assertEquals(listOf("global", "global"), source.queries)
    }

    private class FakeOverrideSource : OverrideSource {
        var names = emptyList<String>()
        val queries = mutableListOf<String>()

        override val builtInNames = listOf(BUILT_IN)

        override fun builtInItems(name: String) = if (name == BUILT_IN) {
            listOf(ReplacementItem("z_setting", "0"), ReplacementItem("a_setting", null, "secure"))
        } else {
            null
        }

        override fun settingNames(database: String): List<String> {
            queries.add(database)
            return names
        }
    }

    private companion object {
        const val SET = "Dev hiding"
        const val OTHER = "Mock"
        const val BUILT_IN = "dev_options"
        const val APP = "com.example.app"
        const val LINKED = "com.example.linked"
        const val FRESH = "com.example.fresh"
        const val PROFILE = "Banking"
        val ADB = ReplacementItem("adb_enabled", "0", "global")
        val MOCK = ReplacementItem("mock_location", "0", "secure")

        fun fixture() = JsonConfig(
            settingsTemplates = mutableMapOf(
                SET to JsonConfig.SettingsTemplate(mutableSetOf(ADB, MOCK)),
                OTHER to JsonConfig.SettingsTemplate(mutableSetOf(MOCK)),
            ),
            profiles = mutableMapOf(PROFILE to AppConfig(applySettingTemplates = mutableSetOf(SET))),
            scope = mutableMapOf(
                APP to AppConfig(applySettingTemplates = mutableSetOf(SET), applySettingsPresets = mutableSetOf(BUILT_IN)),
                LINKED to AppConfig(
                    profile = PROFILE,
                    applySettingTemplates = mutableSetOf(SET, "gone"),
                    applySettingsPresets = mutableSetOf(BUILT_IN),
                ),
            ),
            defaultConfig = AppConfig(applySettingTemplates = mutableSetOf(SET)),
        )

        fun row(packageName: String, label: String) = AppRowUi(
            packageName = packageName,
            label = label,
            isSystem = false,
            restricted = false,
            useWhitelist = false,
            profileName = null,
            profileOutOfSync = false,
            listNames = emptyList(),
            smartListNames = emptyList(),
            settingTemplateNames = emptyList(),
            settingsPresetNames = emptyList(),
            alsoHideCount = 0,
            alwaysShowCount = 0,
            extraSettingCount = 0,
        )
    }
}
