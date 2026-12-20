package org.frknkrc44.hma_oss.ui.redesign.overview

import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_OFF
import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_ON
import icu.nullptr.hidemyapplist.common.Constants.ENABLE_INTERNET_UNKNOWN
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.data.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.frknkrc44.hma_oss.data.BulkChange
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.ServiceStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OverviewViewModelTest {

    private class FakeSource : OverviewSource {
        override val status = MutableStateFlow<ServiceStatus>(
            ServiceStatus.Active(1, "1.0", 5, 0, hooksLoading = false),
        )
        override val config = MutableStateFlow(JsonConfig())
        override val uninstalledRestricted = MutableStateFlow<List<String>?>(null)
        override val packagesRefreshing = MutableStateFlow(false)
        override val latestUpdate = MutableStateFlow<UpdateInfo?>(null)
        var statusRefreshes = 0
        var updateChecks = 0
        var stats: String? = """{"filterCounts":{"p.one":{"settingsCount":1},"p.two":{"othersCount":4}}}"""
        var modules = listOf(ConflictingModule("com.tsng.hidemyapplist", "HMA"))
        var migrateResult = true
        val migrated = mutableListOf<String>()
        val unrestricted = mutableListOf<Collection<String>>()

        override fun refreshStatus() {
            statusRefreshes++
        }
        override fun detailedFilterStats() = stats
        override fun appLabel(packageName: String) = "Label of $packageName"
        override fun installedConflictingModules() = modules
        override fun unrestrict(packageNames: Collection<String>): EditResult<BulkChange> {
            unrestricted.add(packageNames)
            return EditResult.Success(BulkChange(packageNames.toSet()))
        }
        override fun checkForUpdate() {
            updateChecks++
        }
        override fun migrateData(packageName: String): Boolean {
            migrated.add(packageName)
            return migrateResult
        }
    }

    private class FakePrefs(
        override var enableInternet: Int = ENABLE_INTERNET_ON,
        override var disableUpdate: Boolean = false,
        override var updateDialogSkipped: Boolean = false,
        override var isTestBuild: Boolean = false,
        override val appVersionName: String = "1.0",
    ) : OverviewPrefs

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSource()
    private val prefs = FakePrefs()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): OverviewViewModel {
        val vm = OverviewViewModel(source, prefs, dispatcher)
        backgroundScope.launch { vm.uiState.collect {} }
        return vm
    }

    @Test
    fun `start refreshes the service and loads stats and conflicting modules`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.onStart()
        advanceUntilIdle()
        assertEquals(1, source.statusRefreshes)
        val state = vm.uiState.value
        assertEquals(MostActiveApp("p.two", "Label of p.two", 4), state.mostActive)
        assertEquals(source.modules, state.conflicting)
    }

    @Test
    fun `labels wait for the package cache`() = runTest(dispatcher) {
        source.packagesRefreshing.value = true
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals("p.two", vm.uiState.value.mostActive?.label)
        source.packagesRefreshing.value = false
        advanceUntilIdle()
        assertEquals("Label of p.two", vm.uiState.value.mostActive?.label)
    }

    @Test
    fun `service going down clears service data`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        source.status.value = ServiceStatus.NotRunning
        advanceUntilIdle()
        assertNull(vm.uiState.value.mostActive)
        assertTrue(vm.uiState.value.conflicting.isEmpty())
    }

    @Test
    fun `internet consent is asked first and gates the update check`() = runTest(dispatcher) {
        prefs.enableInternet = ENABLE_INTERNET_UNKNOWN
        val vm = viewModel()
        vm.onStart()
        advanceUntilIdle()
        assertEquals(OverviewDialog.InternetConsent, vm.dialog.value)
        assertEquals(0, source.updateChecks)

        vm.dismissDialog()
        assertEquals(OverviewDialog.InternetConsent, vm.dialog.value)

        vm.answerInternetConsent(false)
        assertEquals(ENABLE_INTERNET_OFF, prefs.enableInternet)
        assertNull(vm.dialog.value)
        assertEquals(0, source.updateChecks)
    }

    @Test
    fun `accepting internet checks for updates and shows a newer release`() = runTest(dispatcher) {
        prefs.enableInternet = ENABLE_INTERNET_UNKNOWN
        val vm = viewModel()
        vm.onStart()
        vm.answerInternetConsent(true)
        assertEquals(ENABLE_INTERNET_ON, prefs.enableInternet)
        assertEquals(1, source.updateChecks)

        val info = UpdateInfo("1.1", "notes", "https://example.com")
        source.latestUpdate.value = info
        advanceUntilIdle()
        assertEquals(OverviewDialog.Update(info), vm.dialog.value)
        assertEquals(info, vm.uiState.value.update)

        vm.dismissDialog()
        assertTrue(prefs.updateDialogSkipped)
        assertNull(vm.dialog.value)

        // The attention card can still reopen it
        vm.showUpdate()
        assertEquals(OverviewDialog.Update(info), vm.dialog.value)
    }

    @Test
    fun `no update dialog when skipped, disabled, a test build or the same version`() = runTest(dispatcher) {
        source.latestUpdate.value = UpdateInfo("1.1", "", "")

        prefs.updateDialogSkipped = true
        val skipped = viewModel()
        skipped.onStart()
        advanceUntilIdle()
        assertNull(skipped.dialog.value)
        assertEquals("1.1", skipped.uiState.value.update?.versionName)

        prefs.updateDialogSkipped = false
        prefs.disableUpdate = true
        val disabled = viewModel()
        disabled.onStart()
        advanceUntilIdle()
        assertNull(disabled.dialog.value)
        assertNull(disabled.uiState.value.update)

        prefs.disableUpdate = false
        prefs.isTestBuild = true
        val testBuild = viewModel()
        testBuild.onStart()
        advanceUntilIdle()
        assertNull(testBuild.dialog.value)

        prefs.isTestBuild = false
        source.latestUpdate.value = UpdateInfo("1.0", "", "")
        val same = viewModel()
        same.onStart()
        advanceUntilIdle()
        assertNull(same.dialog.value)
        assertNull(same.uiState.value.update)
    }

    @Test
    fun `clean up unrestricts the uninstalled apps and reports it`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.cleanUpUninstalled(listOf("gone.a", "gone.b"))
        advanceUntilIdle()
        assertEquals(listOf(listOf("gone.a", "gone.b")), source.unrestricted)
        val event = vm.events.first() as OverviewEvent.Edit
        assertTrue(event.result.isSuccess)
    }

    @Test
    fun `migration failure shows the failure and does not uninstall`() = runTest(dispatcher) {
        val vm = viewModel()
        val module = source.modules.first()
        vm.requestMigration(module)
        assertEquals(OverviewDialog.MigrateConfirm(module), vm.dialog.value)
        source.migrateResult = false
        vm.migrate(module, migrateData = true)
        advanceUntilIdle()
        assertEquals(OverviewDialog.MigrateResult(success = false), vm.dialog.value)
        assertEquals(listOf(module.packageName), source.migrated)
    }

    @Test
    fun `uninstall only skips migration and asks to uninstall`() = runTest(dispatcher) {
        val vm = viewModel()
        val module = source.modules.first()
        vm.migrate(module, migrateData = false)
        advanceUntilIdle()
        assertTrue(source.migrated.isEmpty())
        assertEquals(OverviewEvent.Uninstall(module.packageName), vm.events.first())
        assertEquals(OverviewDialog.MigrateResult(success = true), vm.dialog.value)
        vm.dismissDialog()
        assertNull(vm.dialog.value)
        assertFalse(prefs.updateDialogSkipped)
    }
}
