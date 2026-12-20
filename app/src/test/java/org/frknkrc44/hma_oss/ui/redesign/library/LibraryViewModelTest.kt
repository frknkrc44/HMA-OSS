package org.frknkrc44.hma_oss.ui.redesign.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSmartListSource()
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = repository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        LibraryHandoff.take("Banking")
    }

    private fun TestScope.viewModel() =
        LibraryViewModel(repo, source, dispatcher, String.CASE_INSENSITIVE_ORDER).also { advanceUntilIdle() }

    @Test
    fun `lists and smart list counts are loaded`() = runTest(dispatcher) {
        val state = viewModel().state.value

        assertEquals(listOf(ALLOW_BANK, HIDE_ROOT), state.lists.map { it.name })
        assertTrue(state.smartListsLoaded)
        // com.ksu is never included
        assertEquals(listOf(SmartListSummary("root_apps", 2), SmartListSummary("xposed_modules", 1)), state.smartLists)
        assertEquals(setOf("com.ksu"), state.neverInclude)
    }

    @Test
    fun `smart list counts wait for the service and are unknown while it is off`() = runTest(dispatcher) {
        source.availability.value = DetectionAvailability.Connecting
        val vm = viewModel()
        assertFalse(vm.state.value.smartListsLoaded)
        assertEquals(0, source.queries)

        source.availability.value = DetectionAvailability.Down
        advanceUntilIdle()
        assertTrue(vm.state.value.smartListsLoaded)
        assertEquals(listOf(null, null), vm.state.value.smartLists.map { it.detected })

        source.availability.value = DetectionAvailability.Up
        advanceUntilIdle()
        assertEquals(listOf(2, 1), vm.state.value.smartLists.map { it.detected })
    }

    @Test
    fun `counts follow edits of the never-include list`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setNeverInclude(setOf("com.magisk", "com.ksu"))
        advanceUntilIdle()

        val event = vm.events.first() as LibraryEvent.Edit
        assertTrue(event.result.isSuccess)
        assertEquals(listOf(UiText.Plural(R.plurals.library_never_include_saved, 2, listOf(2))), event.message)
        assertEquals(setOf("com.magisk", "com.ksu"), repo.config.value.ignoredPackagesForPresets)
        assertEquals(1, vm.state.value.smartLists.first().detected)
    }

    @Test
    fun `unchanged never-include selection saves nothing`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setNeverInclude(setOf("com.ksu"))
        advanceUntilIdle()
        assertFalse(repo.canUndo.value)
    }

    @Test
    fun `refresh detection rescans and reloads counts`() = runTest(dispatcher) {
        val vm = viewModel()
        source.detected["xposed_modules"] = listOf("com.lsposed", "com.edxp")

        vm.refreshDetection()
        assertTrue(vm.refreshingDetection.value)
        advanceUntilIdle()

        assertFalse(vm.refreshingDetection.value)
        assertEquals(1, source.refreshes)
        assertEquals(2, vm.state.value.smartLists.last().detected)
        assertEquals(LibraryEvent.Message(UiText.Res(R.string.library_refresh_detection_done)), vm.events.first())
    }

    @Test
    fun `creating a list opens it and hands the Undo snackbar over`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.createList("  Banking ", isWhitelist = true, members = setOf("com.bank.helper"))
        advanceUntilIdle()

        assertEquals(LibraryEvent.OpenList("Banking", true), vm.events.first())
        assertEquals(true, repo.config.value.templates["Banking"]?.isWhitelist)
        val pending = LibraryHandoff.take("Banking")
        assertNotNull(pending)
        assertEquals(listOf(UiText.Res(R.string.library_list_created, listOf("Banking"))), pending!!.message)
        assertTrue(pending.result.isSuccess)
        // Taken once
        assertNull(LibraryHandoff.take("Banking"))
    }

    @Test
    fun `invalid lists are reported and not created`() = runTest(dispatcher) {
        val vm = viewModel()
        assertEquals(ConfigError.DuplicateName(HIDE_ROOT), vm.validateListName(HIDE_ROOT))

        vm.createList("Empty", isWhitelist = false, members = emptySet())
        advanceUntilIdle()

        assertEquals(LibraryEvent.Error(ConfigError.EmptyMembers("Empty")), vm.events.first())
        assertFalse("Empty" in repo.config.value.templates)
        assertNull(LibraryHandoff.take("Empty"))
    }

    @Test
    fun `read-only service rejects new lists`() = runTest(dispatcher) {
        repo = ConfigRepository(FakeConfigStore(libraryFixture()), isWritable = { false })
        val vm = viewModel()
        vm.createList("New", false, setOf("a"))
        advanceUntilIdle()
        assertEquals(LibraryEvent.Error(ConfigError.ReadOnly), vm.events.first())
        assertNull(repo.config.value.templates["New"])
    }
}
