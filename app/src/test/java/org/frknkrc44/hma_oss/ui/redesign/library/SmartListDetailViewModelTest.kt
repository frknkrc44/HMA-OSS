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
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.ui.compose.util.AppListPrefs
import org.frknkrc44.hma_oss.ui.compose.util.AppListSort
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class SmartListDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSmartListSource()
    private lateinit var repo: ConfigRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repo = repository()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val prefs = FakeAppListPrefs()
    private val rows = MutableStateFlow(installedRows())
    private val times = mapOf("com.magisk" to 300L, "com.ksu" to 100L)

    private fun TestScope.viewModel(name: String = "root_apps", savedQuery: String? = null) = SmartListDetailViewModel(
        SavedStateHandle(buildMap { put("name", name); if (savedQuery != null) put("query", savedQuery) }),
        repo,
        source,
        rows,
        dispatcher,
        String.CASE_INSENSITIVE_ORDER,
        prefs,
        { pkg, _ -> times[pkg] },
        Locale.ROOT,
    ).also { advanceUntilIdle() }

    private fun SmartListDetailViewModel.loaded() = state.value as SmartListDetailState.Loaded

    @Test
    fun `members list installed apps first and flag never-included ones`() = runTest(dispatcher) {
        val state = viewModel().loaded()

        assertEquals(listOf("com.ksu", "com.magisk", "com.gone"), state.rows.map { it.member.packageName })
        assertEquals(listOf(false, true, true), state.rows.map { it.included })
        assertEquals(listOf(true, true, false), state.rows.map { it.member.installed })
        assertEquals(2, state.includedCount)
    }

    @Test
    fun `loading until the service connects, unavailable while it is off`() = runTest(dispatcher) {
        source.availability.value = DetectionAvailability.Connecting
        val vm = viewModel()
        assertEquals(SmartListDetailState.Loading, vm.state.value)

        source.availability.value = DetectionAvailability.Down
        advanceUntilIdle()
        assertEquals(SmartListDetailState.Unavailable, vm.state.value)

        source.availability.value = DetectionAvailability.Up
        advanceUntilIdle()
        assertEquals(3, vm.loaded().rows.size)
    }

    @Test
    fun `switching an app updates the never-include list`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setIncluded("com.magisk", "Magisk", included = false)
        advanceUntilIdle()

        val edit = vm.events.first() as LibraryEvent.Edit
        assertEquals(listOf(UiText.Res(R.string.library_smart_exclude_saved, listOf("Magisk"))), edit.message)
        assertEquals(setOf("com.ksu", "com.magisk"), repo.config.value.ignoredPackagesForPresets)
        assertEquals(1, vm.loaded().includedCount)

        vm.setIncluded("com.ksu", "KernelSU", included = true)
        advanceUntilIdle()
        assertEquals(setOf("com.magisk"), repo.config.value.ignoredPackagesForPresets)
    }

    @Test
    fun `switching to the current state saves nothing`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setIncluded("com.magisk", "Magisk", included = true)
        advanceUntilIdle()
        assertFalse(repo.canUndo.value)
    }

    @Test
    fun `refresh detection reloads members`() = runTest(dispatcher) {
        val vm = viewModel()
        source.detected["root_apps"] = listOf("com.magisk")
        vm.refreshDetection()
        assertTrue(vm.refreshing.value)
        advanceUntilIdle()

        assertFalse(vm.refreshing.value)
        assertEquals(1, source.refreshes)
        assertEquals(listOf("com.magisk"), vm.loaded().rows.map { it.member.packageName })
    }

    @Test
    fun `search, system filter and sort shape the visible sections`() = runTest(dispatcher) {
        rows.value = installedRows().map { if (it.packageName == "com.ksu") it.copy(isSystem = true) else it }
        val vm = viewModel()
        vm.loaded().sections.let {
            assertEquals(listOf("com.magisk"), it.installed.map { r -> r.member.packageName })
            assertEquals(listOf("com.gone"), it.uninstalled.map { r -> r.member.packageName })
            assertEquals(1, it.hiddenSystemCount)
        }

        vm.setShowSystem(true)
        vm.setSort(AppListSort(SortMethod.BY_INSTALL_TIME))
        advanceUntilIdle()
        assertTrue(prefs.showSystem)
        assertEquals(AppListSort(SortMethod.BY_INSTALL_TIME), prefs.sort)
        assertEquals(listOf("com.magisk", "com.ksu"), vm.loaded().sections.installed.map { it.member.packageName })

        vm.setQueryText("GONE")
        advanceUntilIdle()
        vm.loaded().sections.let {
            assertTrue(it.installed.isEmpty())
            assertEquals(listOf("com.gone"), it.uninstalled.map { r -> r.member.packageName })
        }
        // Counts ignore the search
        assertEquals(2, vm.loaded().includedCount)
        assertEquals(3, vm.loaded().rows.size)
    }

    @Test
    fun `query starts from saved state and the shared preferences`() = runTest(dispatcher) {
        prefs.showSystem = true
        prefs.sort = AppListSort(SortMethod.BY_PACKAGE_NAME, reverse = true)
        val vm = viewModel(savedQuery = "mag")

        assertEquals(SmartListQuery("mag", true, AppListSort(SortMethod.BY_PACKAGE_NAME, true)), vm.query.value)
        assertEquals(listOf("com.magisk"), vm.loaded().sections.installed.map { it.member.packageName })
    }
}

private class FakeAppListPrefs : AppListPrefs {
    override var showSystem: Boolean = false
    override var sort: AppListSort = AppListSort()
}
