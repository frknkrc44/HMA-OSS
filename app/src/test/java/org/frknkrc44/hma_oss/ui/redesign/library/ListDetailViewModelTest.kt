package org.frknkrc44.hma_oss.ui.redesign.library

import androidx.lifecycle.SavedStateHandle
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
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.UsersChange
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ListDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val rows = MutableStateFlow(installedRows())
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = repository()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(name: String?, isWhitelist: Boolean = false): ListDetailViewModel {
        val handle = SavedStateHandle(mapOf("name" to name, "isWhitelist" to isWhitelist))
        return ListDetailViewModel(handle, repo, rows, dispatcher, String.CASE_INSENSITIVE_ORDER).also { advanceUntilIdle() }
    }

    private fun ListDetailViewModel.loaded() = state.value as ListDetailState.Loaded

    private suspend fun ListDetailViewModel.nextEdit() = events.first() as LibraryEvent.Edit

    @Test
    fun `shows members, users and other uses`() = runTest(dispatcher) {
        val state = viewModel(HIDE_ROOT).loaded()

        assertFalse(state.isWhitelist)
        assertEquals(listOf("com.lsposed", "com.magisk", "com.gone"), state.members.map { it.packageName })
        assertEquals(listOf(false), state.members.filter { it.packageName == "com.gone" }.map { it.installed })
        assertEquals(listOf(APP_B, LINKED), state.users.map { it.packageName })
        assertEquals(setOf(PROFILE), state.usage.profiles)
        assertTrue(state.usage.defaultConfig)
        assertEquals(listOf(ALLOW_BANK), state.otherLists.map { it.name })
    }

    @Test
    fun `unknown lists are reported as missing`() = runTest(dispatcher) {
        assertEquals(ListDetailState.Missing("Nope"), viewModel("Nope").state.value)
    }

    @Test
    fun `rename follows the new name and returns to the old one on undo`() = runTest(dispatcher) {
        val vm = viewModel(HIDE_ROOT)
        vm.rename(" Rooted ")
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(listOf(UiText.Res(R.string.library_renamed, listOf("Rooted"))), edit.message)
        assertEquals("Rooted", vm.loaded().name)
        assertEquals(setOf("Rooted"), repo.config.value.scope.getValue(APP_B).applyTemplates)

        assertTrue(repo.undo().isSuccess)
        edit.onUndone!!.invoke()
        advanceUntilIdle()
        assertEquals(HIDE_ROOT, vm.loaded().name)
    }

    @Test
    fun `editing users restricts new apps, skips the other mode and unlinks profiles`() = runTest(dispatcher) {
        val vm = viewModel(HIDE_ROOT)
        vm.setUsers(setOf(APP_B, APP_W, "com.example.fresh"))
        advanceUntilIdle()

        val edit = vm.nextEdit()
        val result = edit.result as EditResult.Success<*>
        assertEquals(
            // The new app's config comes from the defaults, which already use the list
            UsersChange(added = emptySet(), removed = setOf(LINKED), created = setOf("com.example.fresh"), incompatible = setOf(APP_W)),
            result.value,
        )
        assertEquals(setOf(LINKED), result.detachedFromProfile)
        assertEquals(LibraryLogic.usersChangeMessage(HIDE_ROOT, 2, result.value as UsersChange), edit.message)
        assertEquals(listOf(APP_B, "com.example.fresh"), vm.loaded().users.map { it.packageName })
    }

    @Test
    fun `unchanged selections save nothing`() = runTest(dispatcher) {
        val vm = viewModel(HIDE_ROOT)
        vm.setMembers(setOf("com.magisk", "com.lsposed", "com.gone"))
        vm.setUsers(setOf(APP_B, LINKED))
        advanceUntilIdle()
        assertFalse(repo.canUndo.value)
    }

    @Test
    fun `members are saved`() = runTest(dispatcher) {
        val vm = viewModel(HIDE_ROOT)
        vm.setMembers(setOf("com.magisk"))
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertEquals(listOf(UiText.Plural(R.plurals.library_members_saved, 1, listOf(1, HIDE_ROOT))), edit.message)
        assertEquals(listOf("com.magisk"), vm.loaded().members.map { it.packageName })
    }

    @Test
    fun `delete leaves after the Undo snackbar and comes back on undo`() = runTest(dispatcher) {
        val vm = viewModel(HIDE_ROOT)
        vm.delete()
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertTrue(edit.navigateUpIfKept)
        assertEquals(ListDetailState.Deleted(HIDE_ROOT), vm.state.value)
        assertFalse(HIDE_ROOT in repo.config.value.templates)

        assertTrue(repo.undo().isSuccess)
        edit.onUndone!!.invoke()
        advanceUntilIdle()
        assertEquals(HIDE_ROOT, vm.loaded().name)
    }

    @Test
    fun `new list form creates the list and becomes its detail`() = runTest(dispatcher) {
        val vm = viewModel(name = null, isWhitelist = true)
        assertEquals(ListDetailState.New, vm.state.value)
        assertTrue(vm.newListIsWhitelist)

        vm.createList("Helpers", isWhitelist = true, members = setOf("com.bank.helper"))
        advanceUntilIdle()

        val edit = vm.nextEdit()
        assertTrue(edit.navigateUpIfUndone)
        assertEquals(listOf(UiText.Res(R.string.library_list_created, listOf("Helpers"))), edit.message)
        val state = vm.loaded()
        assertEquals("Helpers", state.name)
        assertTrue(state.isWhitelist)
    }

    @Test
    fun `pending feedback of a list created elsewhere is shown once`() = runTest(dispatcher) {
        val result = repo.createList("Fresh", false, setOf("com.magisk"))
        val message = listOf(UiText.Res(R.string.library_list_created, listOf("Fresh")))
        LibraryHandoff.offer(LibraryHandoff.Pending("Fresh", result, message))

        val vm = viewModel("Fresh")
        val edit = vm.nextEdit()
        assertEquals(message, edit.message)
        assertTrue(edit.navigateUpIfUndone)
        assertNull(LibraryHandoff.take("Fresh"))
    }

    @Test
    fun `duplicate opens the copy`() = runTest(dispatcher) {
        val vm = viewModel(ALLOW_BANK)
        vm.duplicate("Bank helpers (copy)")
        advanceUntilIdle()

        assertEquals(LibraryEvent.OpenList("Bank helpers (copy)", true), vm.events.first())
        assertEquals(setOf("com.bank.helper"), repo.config.value.templates["Bank helpers (copy)"]?.appList)
        assertTrue(LibraryHandoff.take("Bank helpers (copy)") != null)
    }

    @Test
    fun `compare uses the current members`() = runTest(dispatcher) {
        repo.setListMembers(ALLOW_BANK, setOf("com.bank.helper", "com.magisk"))
        val vm = viewModel(HIDE_ROOT)
        vm.compareWith(ALLOW_BANK)
        advanceUntilIdle()

        val comparison = vm.comparison.value!!
        assertEquals(listOf("com.lsposed", "com.gone"), comparison.onlyInThis.map { it.packageName })
        assertEquals(listOf("com.bank.helper"), comparison.onlyInOther.map { it.packageName })
        assertEquals(listOf("com.magisk"), comparison.inBoth.map { it.packageName })

        vm.compareWith(null)
        advanceUntilIdle()
        assertNull(vm.comparison.value)
    }

    @Test
    fun `labels and install state follow the installed apps`() = runTest(dispatcher) {
        val pending = MutableStateFlow<List<AppRowUi>>(emptyList())
        val handle = SavedStateHandle(mapOf("name" to ALLOW_BANK))
        val vm = ListDetailViewModel(handle, repo, pending, dispatcher, String.CASE_INSENSITIVE_ORDER)
        advanceUntilIdle()
        assertEquals(listOf("com.bank.helper" to false), vm.loaded().members.map { it.label to it.installed })

        pending.value = installedRows()
        advanceUntilIdle()
        assertEquals(listOf("Bank helper" to true), vm.loaded().members.map { it.label to it.installed })
    }
}
