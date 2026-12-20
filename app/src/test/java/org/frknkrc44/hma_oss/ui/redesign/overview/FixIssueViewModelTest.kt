package org.frknkrc44.hma_oss.ui.redesign.overview

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FixIssueViewModelTest {

    private class FakeSource : ConflictingModuleSource {
        var modules = listOf(HMA)
        var migrateResult = true
        val migrated = mutableListOf<String>()

        override fun installedConflictingModules() = modules
        override fun migrateData(packageName: String): Boolean {
            migrated.add(packageName)
            return migrateResult
        }
    }

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSource()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `refresh loads the installed modules and picks up uninstalls`() = runTest(dispatcher) {
        val vm = FixIssueViewModel(source, dispatcher)
        assertNull(vm.uiState.value.modules)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(listOf(HMA), vm.uiState.value.modules)

        source.modules = emptyList()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(emptyList<ConflictingModule>(), vm.uiState.value.modules)
    }

    @Test
    fun `migrate copies the data, then asks to uninstall`() = runTest(dispatcher) {
        val vm = FixIssueViewModel(source, dispatcher)
        val uninstalls = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uninstallRequests.toList(uninstalls) }
        vm.requestMigration(HMA)
        assertEquals(FixIssueDialog.MigrateConfirm(HMA), vm.dialog.value)

        vm.migrate(HMA, migrateData = true)
        advanceUntilIdle()
        assertEquals(listOf(HMA.packageName), source.migrated)
        assertEquals(listOf(HMA.packageName), uninstalls)
        assertEquals(FixIssueDialog.MigrateResult(success = true), vm.dialog.value)
    }

    @Test
    fun `failed migration reports it and doesn't uninstall`() = runTest(dispatcher) {
        source.migrateResult = false
        val vm = FixIssueViewModel(source, dispatcher)
        val uninstalls = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uninstallRequests.toList(uninstalls) }
        vm.migrate(HMA, migrateData = true)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), uninstalls)
        assertEquals(FixIssueDialog.MigrateResult(success = false), vm.dialog.value)
    }

    @Test
    fun `uninstall only skips the migration`() = runTest(dispatcher) {
        val vm = FixIssueViewModel(source, dispatcher)
        val uninstalls = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uninstallRequests.toList(uninstalls) }
        vm.migrate(HMA, migrateData = false)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), source.migrated)
        assertEquals(listOf(HMA.packageName), uninstalls)
        vm.dismissDialog()
        assertNull(vm.dialog.value)
    }

    private companion object {
        val HMA = ConflictingModule("com.tsng.hidemyapplist", "HMA")
    }
}
