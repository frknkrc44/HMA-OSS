package org.frknkrc44.hma_oss.ui.redesign.apps

import androidx.lifecycle.SavedStateHandle
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigError
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.CopyMode
import org.frknkrc44.hma_oss.data.CopyPreview
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.ui.redesign.appdetail.BulkSetupResult
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import org.frknkrc44.hma_oss.ui.redesign.shell.RiskyConfirmState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class AppsViewModelTest {

    private class FakeSource(config: JsonConfig, packages: List<String>, private val system: Set<String> = emptySet()) :
        AppsSource {
        val store = FakeConfigStore(config)
        var writable = true
        override val repository = ConfigRepository(store, isWritable = { writable })
        val packages = MutableStateFlow(packages)
        override val rows: Flow<List<AppRowUi>> = combine(this.packages, repository.config) { pkgs, cfg ->
            AppsRepository.buildRows(pkgs, cfg, { it.substringAfterLast('.').replaceFirstChar(Char::uppercase) }, { it in system })
        }
        override val isRefreshing = MutableStateFlow(false)
        var refreshes = 0

        override fun refresh() {
            refreshes++
        }

        override fun timeOf(packageName: String, method: SortMethod): Long? = null

        override fun locale(): Locale = Locale.ROOT
    }

    private class FakePrefs : AppsPrefs {
        override var types = AppTypes.DEFAULT
        override var sortMethod = SortMethod.BY_LABEL
        override var reverseOrder = false
        override var filterName: String? = null
        override var selectionTipDismissed = false
    }

    private val dispatcher = StandardTestDispatcher()
    private val prefs = FakePrefs()
    private val savedState = SavedStateHandle()

    private val config = JsonConfig(
        templates = mutableMapOf(
            "Banks" to JsonConfig.Template(false, setOf("x.banking")),
            "Allowed" to JsonConfig.Template(true, setOf("x.allowed")),
        ),
        profiles = mutableMapOf("Strict" to AppConfig(applyPresets = mutableSetOf("root_apps"))),
        scope = mutableMapOf(
            "p.bank" to AppConfig(applyTemplates = mutableSetOf("Banks")),
            "p.game" to AppConfig(useWhitelist = true),
        ),
    )
    private val source = FakeSource(config, listOf("p.notes", "p.game", "p.bank", "p.chat", "s.phone"), system = setOf("s.phone"))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): AppsViewModel =
        AppsViewModel(savedState, source, prefs, dispatcher, dispatcher).also { advanceUntilIdle() }

    private val systemOnly = AppTypes(user = false, system = true)
    private val bothTypes = AppTypes(user = true, system = true)

    private val AppsViewModel.visible get() = state.value.visible.map { it.packageName }

    @Test
    fun `loads rows with restricted apps first and hides system apps`() = runTest(dispatcher) {
        val vm = viewModel()
        val state = vm.state.value
        assertFalse(state.loading)
        assertEquals(listOf("p.bank", "p.game", "p.chat", "p.notes"), vm.visible)
        assertEquals(2, state.restrictedCount)
        assertEquals(listOf("Allowed", "Banks"), state.lists.map { it.name })
        assertEquals(listOf("Strict"), state.profiles.map { it.name })
        assertNull(state.empty)
    }

    @Test
    fun `status chip, type chips and sort are persisted`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setFilter(AppsFilter.NOT_RESTRICTED)
        vm.setTypes(bothTypes)
        vm.setSort(SortMethod.BY_PACKAGE_NAME, reverse = true)
        advanceUntilIdle()

        assertEquals(listOf("s.phone", "p.notes", "p.chat"), vm.visible)
        assertEquals("NOT_RESTRICTED", prefs.filterName)
        assertEquals(bothTypes, prefs.types)
        assertEquals(SortMethod.BY_PACKAGE_NAME, prefs.sortMethod)
        assertTrue(prefs.reverseOrder)

        val restored = viewModel()
        assertEquals(AppsQuery(filter = AppsFilter.NOT_RESTRICTED, types = bothTypes), restored.state.value.query)
    }

    @Test
    fun `search survives recreation and clearing filters resets chips`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setFilter(AppsFilter.RESTRICTED)
        vm.setTypes(bothTypes)
        vm.setQueryText("ban")
        advanceUntilIdle()
        assertEquals(listOf("p.bank"), vm.visible)
        assertEquals("ban", viewModel().state.value.query.text)

        vm.setQueryText("zzz")
        advanceUntilIdle()
        assertEquals(AppsEmpty.NO_MATCH, vm.state.value.empty)

        vm.clearFilters()
        advanceUntilIdle()
        assertEquals(AppsQuery(), vm.state.value.query)
        assertEquals("ALL", prefs.filterName)
        assertEquals(AppTypes.DEFAULT, prefs.types)
    }

    @Test
    fun `restricted chip without restricted apps shows the first-run state`() = runTest(dispatcher) {
        source.store.externalEdit { it.scope.clear() }
        source.repository.refresh()
        prefs.filterName = AppsFilter.RESTRICTED.name
        val vm = viewModel()
        assertEquals(AppsEmpty.NO_RESTRICTED, vm.state.value.empty)
    }

    @Test
    fun `system only and restricted combine and the count follows the types`() = runTest(dispatcher) {
        source.store.externalEdit { it.scope["s.phone"] = AppConfig() }
        source.repository.refresh()
        val vm = viewModel()
        assertEquals(listOf("p.bank", "p.game", "p.chat", "p.notes"), vm.visible)
        assertEquals(2, vm.state.value.restrictedCount)

        vm.setTypes(systemOnly)
        vm.setFilter(AppsFilter.RESTRICTED)
        advanceUntilIdle()
        assertEquals(listOf("s.phone"), vm.visible)
        assertEquals(1, vm.state.value.restrictedCount)

        vm.setFilter(AppsFilter.NOT_RESTRICTED)
        advanceUntilIdle()
        assertEquals(AppsEmpty.NO_MATCH, vm.state.value.empty)

        vm.setTypes(AppTypes.DEFAULT)
        advanceUntilIdle()
        assertEquals(listOf("p.chat", "p.notes"), vm.visible)

        vm.setTypes(bothTypes)
        vm.setFilter(AppsFilter.RESTRICTED)
        advanceUntilIdle()
        assertEquals(listOf("p.bank", "p.game", "s.phone"), vm.visible)
        assertEquals(3, vm.state.value.restrictedCount)
    }

    @Test
    fun `turning off the last type keeps it on`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setTypes(vm.state.value.query.types.withUser(false))
        advanceUntilIdle()
        assertEquals(AppTypes.DEFAULT, vm.state.value.query.types)
        assertEquals(AppTypes.DEFAULT, prefs.types)
    }

    @Test
    fun `a stored former system chip migrates to all apps with system apps on`() = runTest(dispatcher) {
        prefs.filterName = "SYSTEM"
        val vm = viewModel()
        assertEquals(AppsQuery(types = bothTypes), vm.state.value.query)
        assertEquals("ALL", prefs.filterName)
        assertEquals(bothTypes, prefs.types)
        assertEquals(listOf("p.bank", "p.game", "p.chat", "p.notes", "s.phone"), vm.visible)
    }

    @Test
    fun `select all toggles between all shown apps and an empty selection`() = runTest(dispatcher) {
        val vm = viewModel()
        assertFalse(vm.state.value.allVisibleSelected)

        vm.toggleSelectAllVisible()
        advanceUntilIdle()
        assertEquals(vm.visible.toSet(), vm.state.value.selection)
        assertTrue(vm.state.value.allVisibleSelected)

        vm.toggleSelection("p.chat")
        advanceUntilIdle()
        assertFalse(vm.state.value.allVisibleSelected)
        vm.toggleSelectAllVisible()
        advanceUntilIdle()
        assertTrue(vm.state.value.allVisibleSelected)

        vm.toggleSelectAllVisible()
        advanceUntilIdle()
        assertFalse(vm.state.value.inSelectionMode)
    }

    @Test
    fun `selection tip shows until dismissed or first selection`() = runTest(dispatcher) {
        val vm = viewModel()
        assertTrue(vm.state.value.showSelectionTip)

        vm.toggleSelection("p.notes")
        advanceUntilIdle()
        assertFalse(vm.state.value.showSelectionTip)
        assertTrue(prefs.selectionTipDismissed)
        vm.clearSelection()
        advanceUntilIdle()
        assertFalse(vm.state.value.showSelectionTip)

        prefs.selectionTipDismissed = false
        val other = viewModel()
        assertTrue(other.state.value.showSelectionTip)
        other.dismissSelectionTip()
        advanceUntilIdle()
        assertFalse(other.state.value.showSelectionTip)
        assertTrue(prefs.selectionTipDismissed)
        assertFalse(viewModel().state.value.showSelectionTip)
    }

    @Test
    fun `selection toggles, selects shown apps and survives recreation`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.notes")
        vm.toggleSelection("p.bank")
        advanceUntilIdle()
        assertTrue(vm.state.value.inSelectionMode)
        assertEquals(SelectionInfo(2, setOf("p.bank"), setOf("p.notes")), vm.state.value.selectionInfo)

        vm.toggleSelection("p.bank")
        advanceUntilIdle()
        assertEquals(setOf("p.notes"), vm.state.value.selection)
        assertEquals(setOf("p.notes"), viewModel().state.value.selection)

        vm.setFilter(AppsFilter.RESTRICTED)
        advanceUntilIdle()
        vm.selectAllVisible()
        advanceUntilIdle()
        assertEquals(setOf("p.notes", "p.bank", "p.game"), vm.state.value.selection)

        vm.clearSelection()
        advanceUntilIdle()
        assertFalse(vm.state.value.inSelectionMode)
    }

    @Test
    fun `selected system apps stay visible and uninstalled ones are dropped`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setTypes(bothTypes)
        vm.toggleSelection("s.phone")
        vm.toggleSelection("p.chat")
        vm.setTypes(AppTypes.DEFAULT)
        advanceUntilIdle()
        assertTrue("s.phone" in vm.visible)
        vm.setTypes(systemOnly)
        advanceUntilIdle()
        assertEquals(listOf("p.chat", "s.phone"), vm.visible)

        source.packages.value = listOf("p.notes", "p.game", "p.bank", "s.phone")
        advanceUntilIdle()
        assertEquals(setOf("s.phone"), vm.state.value.selection)
    }

    @Test
    fun `restrict only touches unrestricted apps and clears the selection`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.notes")
        vm.toggleSelection("p.bank")
        advanceUntilIdle()

        vm.restrictSelected()
        advanceUntilIdle()

        val edit = vm.events.first()
        assertTrue(edit.result.isSuccess)
        assertEquals(AppsMessage.Restricted(1), edit.message)
        assertTrue("p.notes" in source.repository.config.value.scope)
        assertFalse(vm.state.value.inSelectionMode)
        assertEquals(3, vm.state.value.restrictedCount)
    }

    @Test
    fun `an applied bulk setup leaves selection mode and offers undo`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.notes")
        vm.toggleSelection("p.bank")
        advanceUntilIdle()

        vm.onBulkSetupApplied(BulkSetupResult(appCount = 2, detachedFromProfile = setOf("p.bank"), changed = true, skippedApps = 1))
        advanceUntilIdle()

        assertFalse(vm.state.value.inSelectionMode)
        val edit = vm.events.first()
        assertEquals(EditResult.Success(Unit, setOf("p.bank"), true), edit.result)
        assertEquals(AppsMessage.SetUpTogether(2, 1), edit.message)
    }

    @Test
    fun `leaving risky apps out of restrict only restricts the others`() = runTest(dispatcher) {
        val gms = Constants.GMS_PACKAGE_NAME
        val riskySource = FakeSource(config, listOf("p.notes", gms, "p.bank"))
        val vm = AppsViewModel(savedState, riskySource, prefs, dispatcher, dispatcher).also { advanceUntilIdle() }
        val risky = RiskyConfirmState(bypass = { false })
        vm.toggleSelection("p.notes")
        vm.toggleSelection(gms)
        advanceUntilIdle()

        var proceeded = false
        risky.guard(vm.state.value.selectionInfo.unrestricted) { excluded ->
            vm.deselect(excluded)
            proceeded = true
        }
        assertEquals(listOf(gms), risky.pending?.risky)
        assertFalse(proceeded)

        risky.skipRisky()
        advanceUntilIdle()
        assertTrue(proceeded)
        assertEquals(setOf("p.notes"), vm.state.value.selection)

        vm.restrictSelected()
        advanceUntilIdle()
        val scope = riskySource.repository.config.value.scope
        assertTrue("p.notes" in scope)
        assertFalse(gms in scope)
    }

    @Test
    fun `add lists reports apps that skipped lists of the other mode`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.bank")
        vm.toggleSelection("p.game")
        vm.toggleSelection("p.notes")
        advanceUntilIdle()

        vm.addListsToSelected(setOf("Banks"))
        advanceUntilIdle()

        val edit = vm.events.first()
        assertEquals(AppsMessage.ListsAdded(appCount = 1, listCount = 1, skippedApps = 1), edit.message)
        val scope = source.repository.config.value.scope
        assertEquals(setOf("Banks"), scope.getValue("p.notes").applyTemplates)
        assertTrue(scope.getValue("p.game").applyTemplates.isEmpty())
    }

    @Test
    fun `apply profile links every selected app`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.bank")
        vm.toggleSelection("p.chat")
        advanceUntilIdle()
        assertEquals(
            ProfilePreview(replaced = setOf("p.bank"), newApps = setOf("p.chat"), alreadyLinked = emptySet()),
            vm.profilePreview("Strict"),
        )

        vm.applyProfileToSelected("Strict")
        advanceUntilIdle()

        assertEquals(AppsMessage.ProfileApplied("Strict", 2), vm.events.first().message)
        val scope = source.repository.config.value.scope
        assertEquals("Strict", scope.getValue("p.bank").profile)
        assertEquals("Strict", scope.getValue("p.chat").profile)
        assertEquals("Hide selected · Strict profile", buildRowSummary(vm.state.value.rows!!.first { it.packageName == "p.chat" }, PlainText))
    }

    @Test
    fun `copy setup previews counts and merges by default`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.game")
        vm.toggleSelection("p.notes")
        advanceUntilIdle()

        assertEquals(
            CopyPreview(newApps = setOf("p.notes"), alreadyRestricted = setOf("p.game"), linkedTargets = emptySet()),
            (vm.previewCopy("p.bank") as EditResult.Success).value,
        )

        vm.copySetupToSelected("p.bank", CopyMode.MERGE)
        advanceUntilIdle()

        assertEquals(AppsMessage.SetupCopied("Bank", count = 2, skippedApps = 1), vm.events.first().message)
        val scope = source.repository.config.value.scope
        assertEquals(setOf("Banks"), scope.getValue("p.notes").applyTemplates)
        assertTrue(scope.getValue("p.game").useWhitelist)
    }

    @Test
    fun `remove restriction is undoable`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleSelection("p.bank")
        advanceUntilIdle()

        vm.unrestrictSelected()
        advanceUntilIdle()
        assertEquals(AppsMessage.Unrestricted(1), vm.events.first().message)
        assertFalse("p.bank" in source.repository.config.value.scope)

        source.repository.undo()
        advanceUntilIdle()
        assertTrue(vm.state.value.rows!!.first { it.packageName == "p.bank" }.restricted)
    }

    @Test
    fun `read-only failures keep the selection`() = runTest(dispatcher) {
        source.writable = false
        val vm = viewModel()
        vm.toggleSelection("p.notes")
        advanceUntilIdle()

        vm.restrictSelected()
        advanceUntilIdle()

        val edit = vm.events.first()
        assertEquals(EditResult.Failure(ConfigError.ReadOnly), edit.result)
        assertNull(edit.message)
        assertEquals(setOf("p.notes"), vm.state.value.selection)
        assertFalse(vm.state.value.busy)
    }

    @Test
    fun `refresh asks the source to reload packages`() = runTest(dispatcher) {
        val vm = viewModel()
        source.isRefreshing.value = true
        vm.refresh()
        advanceUntilIdle()
        assertEquals(1, source.refreshes)
        assertTrue(vm.state.value.refreshing)
    }

    @Test
    fun `app opened in the detail pane survives recreation and is handed over once when the window narrows`() =
        runTest(dispatcher) {
            val vm = viewModel()
            assertNull(vm.openedPackage.value)
            vm.openInPane("p.bank")
            assertEquals("p.bank", vm.openedPackage.value)

            val restored = viewModel()
            assertEquals("p.bank", restored.openedPackage.value)

            assertEquals("p.bank", restored.takeOpenedForFullScreen())
            assertNull(restored.openedPackage.value)
            assertNull(restored.takeOpenedForFullScreen())
            assertNull(viewModel().openedPackage.value)
        }

    private object PlainText : RowSummaryText {
        override fun mode(useWhitelist: Boolean) = if (useWhitelist) "Show only allowed" else "Hide selected"
        override fun profile(name: String) = "$name profile"
        override fun profileOutOfSync(name: String) = "Profile “$name” out of sync"
        override fun smartListName(name: String) = name
        override fun listJoin(first: String, second: String) = "$first, $second"
        override fun more(names: String, count: Int) = "$names +$count"
        override fun appCount(count: Int) = "$count apps"
        override fun settingOverrides(count: Int) = "$count setting overrides"
        override fun nothingYet(useWhitelist: Boolean) = "Nothing yet"
        override fun join(first: String, second: String) = "$first · $second"
    }
}
