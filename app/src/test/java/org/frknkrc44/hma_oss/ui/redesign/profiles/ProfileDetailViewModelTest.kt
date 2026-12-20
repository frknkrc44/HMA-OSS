package org.frknkrc44.hma_oss.ui.redesign.profiles

import androidx.lifecycle.SavedStateHandle
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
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
class ProfileDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val rows = MutableStateFlow(installedRows())
    private lateinit var store: FakeConfigStore
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        store = FakeConfigStore(profilesFixture())
        repo = ConfigRepository(store)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(name: String?): ProfileDetailViewModel {
        val handle = SavedStateHandle(mapOf("name" to name))
        return ProfileDetailViewModel(handle, repo, rows, dispatcher, String.CASE_INSENSITIVE_ORDER).also { advanceUntilIdle() }
    }

    private fun ProfileDetailViewModel.loaded() = state.value as ProfileDetailState.Loaded

    private suspend fun ProfileDetailViewModel.nextEdit() = events.first() as ProfileEvent.Edit

    @Test
    fun `shows summary, users, out-of-sync apps and defaults`() = runTest(dispatcher) {
        val state = viewModel(BANKING).loaded()

        assertEquals(ProfileSummary(useWhitelist = false, lists = 1), state.summary)
        assertEquals(listOf(DRIFTED, LINKED), state.users.map { it.packageName })
        assertEquals(listOf(DRIFTED), state.outOfSync.map { it.packageName })
        assertTrue(state.usage.defaultConfig)
        assertEquals(BANKING, state.defaultsProfile)
        assertFalse(state.justCreated)
    }

    @Test
    fun `new form lists restricted apps and whether defaults exist`() = runTest(dispatcher) {
        val state = viewModel(null).state.value as ProfileDetailState.New

        assertEquals(listOf(DRIFTED, LINKED, OTHER, SAME_AS_BANKING), state.sources.map { it.packageName })
        assertTrue(state.defaultsAvailable)
    }

    @Test
    fun `unknown profiles are missing`() = runTest(dispatcher) {
        assertEquals(ProfileDetailState.Missing("Nope"), viewModel("Nope").state.value)
    }

    @Test
    fun `creating turns the form into the new profile and undo leaves`() = runTest(dispatcher) {
        val vm = viewModel(null)
        vm.create(" Work ", ProfileStart.FromApp(OTHER, link = true))
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(listOf(UiText.Res(R.string.profiles_created_linked, listOf("Work", "Other"))), edit.message)
        assertTrue(edit.navigateUpIfUndone)
        val state = vm.loaded()
        assertEquals("Work", state.name)
        assertTrue(state.justCreated)
        assertEquals(listOf(OTHER), state.users.map { it.packageName })
    }

    @Test
    fun `invalid names keep the form`() = runTest(dispatcher) {
        val vm = viewModel(null)
        vm.create(BANKING, ProfileStart.Empty)
        advanceUntilIdle()

        assertEquals(EditResult.Failure(ConfigError.DuplicateName(BANKING)), vm.nextEdit().result)
        assertTrue(vm.state.value is ProfileDetailState.New)
        assertEquals(ConfigError.BlankName, vm.validateProfileName("  "))
    }

    @Test
    fun `rename follows the new name and returns to the old one on undo`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        vm.rename("Bank")
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals("Bank", vm.loaded().name)
        assertEquals("Bank", repo.config.value.scope.getValue(LINKED).profile)

        assertTrue(repo.undo().isSuccess)
        edit.onUndone?.invoke()
        advanceUntilIdle()
        assertEquals(BANKING, vm.loaded().name)
    }

    @Test
    fun `replaced setups and users`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        val picked = setOf(LINKED, OTHER, "com.fresh")
        assertEquals(setOf(OTHER), vm.replacedSetups(picked))

        vm.setUsers(picked)
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(
            listOf(
                UiText.Plural(R.plurals.profiles_users_saved, 3, listOf(3, BANKING)),
                UiText.Plural(R.plurals.profiles_users_created, 1, listOf(1)),
                UiText.Plural(R.plurals.profiles_users_unlinked, 1, listOf(1)),
            ),
            edit.message,
        )
        val config = repo.config.value
        assertNull(config.scope.getValue(DRIFTED).profile)
        assertEquals(BANKING, config.scope.getValue("com.fresh").profile)
    }

    @Test
    fun `unchanged users are not saved`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        val writes = store.writes
        vm.setUsers(setOf(LINKED, DRIFTED))
        advanceUntilIdle()
        assertEquals(writes, store.writes)
    }

    @Test
    fun `re-apply to all is one undoable write`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        val before = store.json
        vm.reapplyAll()
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(listOf(UiText.Plural(R.plurals.profiles_reapplied_all, 1, listOf(1, BANKING))), edit.message)
        assertEquals(1, edit.undoSteps)
        assertTrue(vm.loaded().outOfSync.isEmpty())

        assertTrue(repo.undo().isSuccess)
        assertEquals(before, store.json)
    }

    @Test
    fun `re-apply and detach one app`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        vm.reapply(DRIFTED)
        advanceUntilIdle()
        assertEquals(listOf(UiText.Res(R.string.profiles_reapplied, listOf(BANKING, "Drifted"))), vm.nextEdit().message)
        assertFalse(repo.config.value.scope.getValue(DRIFTED).hideInstallationSource)

        vm.detach(LINKED)
        advanceUntilIdle()
        assertEquals(listOf(UiText.Res(R.string.profiles_detached, listOf("Linked", BANKING))), vm.nextEdit().message)
        assertEquals(listOf(DRIFTED), vm.loaded().users.map { it.packageName })
    }

    @Test
    fun `defaults can be linked and unlinked keeping their values`() = runTest(dispatcher) {
        val vm = viewModel(GAMES)
        vm.setDefaultsUseProfile(true)
        advanceUntilIdle()
        vm.nextEdit()
        assertEquals(AppConfig(useWhitelist = true, profile = GAMES), repo.config.value.defaultConfig)
        assertEquals(GAMES, vm.loaded().defaultsProfile)

        vm.setDefaultsUseProfile(false)
        advanceUntilIdle()
        vm.nextEdit()
        assertEquals(AppConfig(useWhitelist = true), repo.config.value.defaultConfig)
    }

    @Test
    fun `turning off defaults linked to another profile changes nothing`() = runTest(dispatcher) {
        val vm = viewModel(GAMES)
        vm.setDefaultsUseProfile(false)
        advanceUntilIdle()
        val result = vm.nextEdit().result as EditResult.Success
        assertFalse(result.changed)
        assertEquals(BANKING, repo.config.value.defaultConfig?.profile)
    }

    @Test
    fun `duplicate opens the copy with its undo snackbar`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        vm.duplicate("Banking 2")
        advanceUntilIdle()

        assertEquals(ProfileEvent.OpenProfile("Banking 2"), vm.events.first())
        val copy = viewModel("Banking 2")
        val edit = copy.nextEdit()
        assertTrue(edit.navigateUpIfUndone)
        assertEquals(listOf(UiText.Res(R.string.profiles_duplicated, listOf("Banking 2"))), edit.message)
        assertTrue(copy.loaded().users.isEmpty())
    }

    @Test
    fun `delete unlinks apps and waits for the snackbar`() = runTest(dispatcher) {
        val vm = viewModel(BANKING)
        vm.delete()
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertTrue(edit.navigateUpIfKept)
        assertEquals(ProfileDetailState.Deleted(BANKING), vm.state.value)
        assertNull(repo.config.value.scope.getValue(LINKED).profile)
        assertTrue(repo.config.value.scope.getValue(LINKED).applyTemplates.contains(HIDE_ROOT))

        assertTrue(repo.undo().isSuccess)
        edit.onUndone?.invoke()
        advanceUntilIdle()
        assertEquals(BANKING, vm.loaded().name)
    }
}
