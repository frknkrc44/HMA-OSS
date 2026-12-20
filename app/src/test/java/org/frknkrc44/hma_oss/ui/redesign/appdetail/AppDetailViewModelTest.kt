package org.frknkrc44.hma_oss.ui.redesign.appdetail

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.frknkrc44.hma_oss.R
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyMode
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
class AppDetailViewModelTest {

    private class FakeSource(config: JsonConfig, packages: List<String>) : AppDetailSource {
        val store = FakeConfigStore(config)
        override val repository = ConfigRepository(store, appPresetNames = { setOf("root_apps", "xposed", "sus_apps") })
        override val installedPackages = MutableStateFlow(packages)
        val launches = mutableListOf<Triple<String, Int, Boolean>>()
        var users = setOf(0)
        var launchSucceeds = true

        override fun environment() = DetailEnvironment(zygotePermissions = mapOf("INET_GID" to 3003))
        override fun smartListNames() = listOf("root_apps", "xposed", "sus_apps")
        override fun settingsPresetNames() = listOf("dev_options")
        override fun label(packageName: String) = packageName.substringAfterLast('.').replaceFirstChar(Char::uppercase)
        override fun isSystem(packageName: String) = packageName.startsWith("s.")
        override fun smartListMembers(name: String): Set<String>? = if (name == "root_apps") setOf("q.magisk") else emptySet()
        override fun filterCount(packageName: String): Int? = 7
        override fun userIds(packageName: String) = users
        override fun launch(packageName: String, userId: Int, forceStop: Boolean): Boolean {
            launches += Triple(packageName, userId, forceStop)
            return launchSucceeds
        }
    }

    private val dispatcher = StandardTestDispatcher()

    private val config = JsonConfig(
        templates = mutableMapOf(
            "Banks" to JsonConfig.Template(false, setOf("q.bankapp")),
            "Allowed" to JsonConfig.Template(true, setOf("q.allowed")),
        ),
        profiles = mutableMapOf("Strict" to AppConfig(applyTemplates = mutableSetOf("Banks"))),
        scope = mutableMapOf(
            "p.bank" to AppConfig(applyTemplates = mutableSetOf("Banks"), applyPresets = mutableSetOf("root_apps")),
            "p.linked" to AppConfig(applyTemplates = mutableSetOf("Banks"), profile = "Strict"),
            "p.empty" to AppConfig(),
        ),
    )
    private val source = FakeSource(config, listOf("p.bank", "p.linked", "p.notes", "q.bankapp", "q.magisk", "q.other", "s.phone"))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(target: DetailTarget): AppDetailViewModel =
        AppDetailViewModel(target, source, dispatcher, naturalOrder()).also { advanceUntilIdle() }

    private val scope get() = source.repository.config.value.scope

    @Test
    fun `app state shows its config, label, lists, filter count and preview`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.refreshFilterCount()
        advanceUntilIdle()
        val state = vm.state.value
        assertTrue(state.loaded)
        assertTrue(state.enabled)
        assertEquals("Bank", state.label)
        assertEquals(true, state.installed)
        assertEquals(listOf("Banks"), state.appliedLists.map { it.name })
        assertEquals(listOf("Allowed", "Banks"), state.lists.map { it.name })
        assertEquals(listOf("Strict"), state.profileNames)
        assertEquals(7, state.filterCount)

        val preview = (state.preview as PreviewState.Ready).result
        assertEquals(2, preview.hiddenCount)
        assertEquals(
            listOf(
                PreviewGroup(PreviewGroupKind.List("Banks"), listOf("q.bankapp")),
                PreviewGroup(PreviewGroupKind.SmartList("root_apps"), listOf("q.magisk")),
            ),
            preview.hidden,
        )
    }

    @Test
    fun `uninstalled and unrestricted apps`() = runTest(dispatcher) {
        val gone = viewModel(DetailTarget.App("p.empty"))
        assertEquals(false, gone.state.value.installed)

        val notes = viewModel(DetailTarget.App("p.notes"))
        assertFalse(notes.state.value.enabled)
        assertEquals(PreviewState.None, notes.state.value.preview)
    }

    @Test
    fun `restricting an app without lists offers the quick setup`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.notes"))
        vm.setEnabled(true)
        advanceUntilIdle()

        val events = vm.events.take(2).toList()
        val edit = events[0] as DetailEvent.Edit
        assertTrue(edit.result.isSuccess)
        assertEquals(listOf(UiText.Res(R.string.app_detail_msg_restricted, listOf("Notes"))), edit.message)
        assertEquals(DetailEvent.QuickSetup(listOf("root_apps", "xposed")), events[1])
        assertTrue("p.notes" in scope)

        vm.applyQuickSetup(listOf("xposed"))
        advanceUntilIdle()
        assertEquals(setOf("xposed"), scope.getValue("p.notes").applyPresets)
    }

    @Test
    fun `removing a restriction can be undone`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.setEnabled(false)
        advanceUntilIdle()
        assertEquals(listOf(UiText.Res(R.string.app_detail_msg_unrestricted)), (vm.events.first() as DetailEvent.Edit).message)
        assertFalse(vm.state.value.enabled)

        source.repository.undo()
        advanceUntilIdle()
        assertEquals(setOf("root_apps"), vm.state.value.body?.applyPresets)
    }

    @Test
    fun `mode change that drops lists waits for confirmation`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.requestMode(true)
        advanceUntilIdle()

        val pending = vm.state.value.pendingMode
        assertEquals(setOf("Banks"), pending?.removedLists)
        assertFalse(scope.getValue("p.bank").useWhitelist)

        vm.dismissMode()
        advanceUntilIdle()
        assertNull(vm.state.value.pendingMode)
        assertFalse(scope.getValue("p.bank").useWhitelist)

        vm.requestMode(true)
        vm.confirmMode()
        advanceUntilIdle()
        val app = scope.getValue("p.bank")
        assertTrue(app.useWhitelist)
        assertTrue(app.applyTemplates.isEmpty())
        assertEquals(listOf(UiText.Res(R.string.app_detail_msg_mode_show_only)), (vm.events.first() as DetailEvent.Edit).message)
    }

    @Test
    fun `mode change without consequences switches right away`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.empty"))
        vm.requestMode(true)
        advanceUntilIdle()
        assertNull(vm.state.value.pendingMode)
        assertTrue(scope.getValue("p.empty").useWhitelist)
    }

    @Test
    fun `list sheet offers compatible lists and marks the other type`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        val items = vm.listSheetItems()
        assertEquals(listOf("Banks" to true, "Allowed" to false), items.map { it.name to it.compatible })
        assertTrue(items.first().checked)
    }

    @Test
    fun `editing a linked app reports the unlink`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.linked"))
        assertEquals("Strict", vm.state.value.profileName)
        vm.setOption(DetailOption.HIDE_INSTALLATION_SOURCE, true)
        advanceUntilIdle()

        val edit = vm.events.first() as DetailEvent.Edit
        assertEquals(setOf("p.linked"), (edit.result as EditResult.Success).detachedFromProfile)
        assertEquals(
            listOf(
                UiText.Res(R.string.app_hide_installation_source),
                UiText.Res(R.string.app_detail_msg_on),
                UiText.Res(R.string.app_detail_msg_force_stop),
            ),
            edit.message,
        )
        assertNull(vm.state.value.profileName)
    }

    @Test
    fun `extra lists keep the other list`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.setAlwaysShow(setOf("q.other"))
        advanceUntilIdle()
        vm.setAlsoHide(setOf("q.magisk"))
        advanceUntilIdle()
        val app = scope.getValue("p.bank")
        assertEquals(setOf("q.magisk"), app.extraAppList)
        assertEquals(setOf("q.other"), app.extraOppositeAppList)
    }

    @Test
    fun `profile target saves the body and reports synced apps`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.Profile("Strict"))
        assertTrue(vm.state.value.enabled)
        assertEquals(PreviewState.None, vm.state.value.preview)

        vm.setSettingsPresets(setOf("dev_options"))
        advanceUntilIdle()
        val edit = vm.events.first() as DetailEvent.Edit
        assertEquals(
            listOf(
                UiText.Res(R.string.app_detail_msg_builtin_overrides),
                UiText.Plural(R.plurals.app_detail_msg_synced, 1, listOf(1)),
            ),
            edit.message,
        )
        assertEquals(setOf("dev_options"), scope.getValue("p.linked").applySettingsPresets)
        assertEquals("Strict", scope.getValue("p.linked").profile)
    }

    @Test
    fun `defaults target turns on and off`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.Defaults)
        assertFalse(vm.state.value.enabled)
        vm.setEnabled(true)
        advanceUntilIdle()
        assertTrue(vm.state.value.enabled)
        assertEquals(listOf(UiText.Res(R.string.app_detail_msg_defaults_on)), (vm.events.first() as DetailEvent.Edit).message)

        vm.linkProfile("Strict")
        advanceUntilIdle()
        assertEquals("Strict", vm.state.value.profileName)
        assertEquals(setOf("Banks"), vm.state.value.body?.applyTemplates)
    }

    @Test
    fun `zygote permissions are stored as GID values`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.setZygotePermissions(setOf("INET_GID"))
        advanceUntilIdle()
        assertEquals(listOf(3003), scope.getValue("p.bank").restrictedZygotePermissions)
    }

    @Test
    fun `launch picks the only user or asks which one`() = runTest(dispatcher) {
        val vm = viewModel(DetailTarget.App("p.bank"))
        vm.launch(forceStop = true)
        advanceUntilIdle()
        assertEquals(listOf(Triple("p.bank", 0, true)), source.launches)

        source.users = setOf(10, 0)
        vm.launch(forceStop = false)
        advanceUntilIdle()
        assertEquals(DetailEvent.ChooseUser(listOf(0, 10), forceStop = false), vm.events.first())

        source.launchSucceeds = false
        vm.launchAs(10, forceStop = false)
        advanceUntilIdle()
        assertEquals(DetailEvent.LaunchFailed, vm.events.first())
    }

    @Test
    fun `bulk target edits a draft, keeps it in saved state and applies it once`() = runTest(dispatcher) {
        val saved = SavedStateHandle()
        val target = DetailTarget.Bulk(listOf("p.notes", "p.empty"))
        val vm = AppDetailViewModel(target, source, dispatcher, naturalOrder(), saved).also { advanceUntilIdle() }
        val writes = source.store.writes
        assertTrue(vm.state.value.enabled)
        assertEquals(listOf("Empty", "Notes"), vm.state.value.bulkLabels)
        assertFalse(vm.state.value.bulkDirty)

        vm.setLists(listOf("Banks"), listOf("xposed"))
        vm.setOption(DetailOption.HIDE_INSTALLATION_SOURCE, true)
        advanceUntilIdle()
        assertEquals(setOf("Banks"), vm.state.value.body?.applyTemplates)
        assertTrue(vm.state.value.bulkDirty)
        assertEquals(writes, source.store.writes)
        assertFalse("p.notes" in scope)

        // Survives recreation (rotation / process death)
        val restored = AppDetailViewModel(target, source, dispatcher, naturalOrder(), saved).also { advanceUntilIdle() }
        assertEquals(vm.state.value.body, restored.state.value.body)
        assertTrue(restored.state.value.bulkDirty)

        assertEquals(setOf("p.notes"), vm.previewBulk()?.newApps)
        vm.applyBulk(CopyMode.MERGE)
        advanceUntilIdle()
        // Draft edits only report (unsaved) results with no undo step
        val applied = vm.events.filterIsInstance<DetailEvent.BulkApplied>().first().result as EditResult.Success
        assertEquals(setOf("p.notes"), applied.value.replaced)
        assertEquals(setOf("p.empty"), applied.value.merged)
        assertEquals(setOf("Banks"), scope.getValue("p.notes").applyTemplates)
        // MERGE keeps the scalar options of apps that were already restricted
        assertFalse(scope.getValue("p.empty").hideInstallationSource)
        assertTrue(scope.getValue("p.notes").hideInstallationSource)
        assertEquals(setOf("xposed"), scope.getValue("p.empty").applyPresets)
        assertEquals(writes + 1, source.store.writes)
        assertEquals(2, BulkSetupResult.of(applied).appCount)
    }

    @Test
    fun `bulk target starts from the common setup and can discard changes`() = runTest(dispatcher) {
        source.repository.copySetup("p.bank", listOf("p.notes"), CopyMode.REPLACE)
        val vm = viewModel(DetailTarget.Bulk(listOf("p.bank", "p.notes")))
        val common = AppConfig(applyTemplates = mutableSetOf("Banks"), applyPresets = mutableSetOf("root_apps"))
        assertEquals(common, vm.state.value.body)

        vm.requestMode(true)
        advanceUntilIdle()
        assertTrue(vm.state.value.pendingMode != null)
        vm.confirmMode()
        advanceUntilIdle()
        assertTrue(vm.state.value.body!!.useWhitelist)
        assertTrue(vm.state.value.bulkDirty)

        vm.discardBulkChanges()
        advanceUntilIdle()
        assertEquals(common, vm.state.value.body)
        assertFalse(vm.state.value.bulkDirty)
    }
}
