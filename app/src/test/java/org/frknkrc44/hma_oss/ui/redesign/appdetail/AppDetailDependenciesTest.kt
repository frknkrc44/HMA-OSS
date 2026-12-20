package org.frknkrc44.hma_oss.ui.redesign.appdetail

import icu.nullptr.hidemyapplist.common.JsonConfig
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
import org.frknkrc44.hma_oss.data.AppConfigEdits.alsoHide
import org.frknkrc44.hma_oss.data.AppConfigEdits.alwaysShow
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.Dependency
import org.frknkrc44.hma_oss.data.DependencyReason
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.ui.redesign.shell.UiText
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppDetailDependenciesTest {

    private class FakeSource(config: JsonConfig, packages: List<String>) : AppDetailSource {
        override val repository = ConfigRepository(FakeConfigStore(config), appPresetNames = { setOf("suspicious") })
        override val installedPackages = MutableStateFlow(packages)
        override val allDependencies = MutableStateFlow<Map<String, List<Dependency>>>(emptyMap())
        var direct: Map<String, List<Dependency>> = emptyMap()

        override fun environment() = DetailEnvironment()
        override fun smartListNames() = listOf("suspicious")
        override fun settingsPresetNames() = emptyList<String>()
        override fun label(packageName: String) = packageName.substringAfterLast('.').replaceFirstChar(Char::uppercase)
        override fun isSystem(packageName: String) = false
        override fun smartListMembers(name: String): Set<String> = setOf(STORE)
        override fun filterCount(packageName: String): Int? = null
        override fun userIds(packageName: String) = setOf(0)
        override fun launch(packageName: String, userId: Int, forceStop: Boolean) = true
        override suspend fun dependenciesOf(packageName: String) = direct[packageName].orEmpty()
    }

    private val gms = Dependency(GMS, setOf(DependencyReason.GooglePlayServices, DependencyReason.PushMessaging))
    private val store = Dependency(STORE, setOf(DependencyReason.PlayStoreBilling))
    private val webview = Dependency(WEBVIEW, setOf(DependencyReason.SharedLibrary("trichrome")))

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSource(
        JsonConfig(
            scope = mutableMapOf(
                PAY to AppConfig(applyPresets = mutableSetOf("suspicious"), extraAppList = mutableSetOf(GMS, "com.example.other")),
            ),
        ),
        listOf(PAY, CHAT, GMS, STORE, WEBVIEW),
    ).apply { direct = mapOf(PAY to listOf(gms, store, webview)) }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(pkg: String) =
        AppDetailViewModel(DetailTarget.App(pkg), source, dispatcher, naturalOrder()).also { advanceUntilIdle() }

    @Test
    fun `needs show labels, reasons and which dependencies are hidden`() = runTest(dispatcher) {
        val deps = viewModel(PAY).state.value.dependencies
        assertEquals(
            listOf(
                DependencyRowUi(GMS, "Gms", gms.reasons, hidden = true),
                DependencyRowUi(STORE, "Vending", store.reasons, hidden = true),
                DependencyRowUi(WEBVIEW, "Trichromelibrary", webview.reasons, hidden = false),
            ),
            deps.needs,
        )
        assertEquals(listOf(GMS, STORE), deps.hiddenNeeds)
        // No scanned app needs it
        assertEquals(emptyList<UsedByRowUi>(), deps.usedBy)
    }

    @Test
    fun `used by appears once all apps are scanned`() = runTest(dispatcher) {
        val vm = viewModel(GMS)
        assertTrue(vm.state.value.dependencies.needs.isEmpty())

        source.allDependencies.value = mapOf(PAY to listOf(gms, store), CHAT to listOf(gms), GMS to emptyList())
        advanceUntilIdle()
        assertEquals(
            listOf(UsedByRowUi(CHAT, "Chat"), UsedByRowUi(PAY, "Pay")),
            vm.state.value.dependencies.usedBy,
        )
    }

    @Test
    fun `unrestricted apps list their dependencies as visible`() = runTest(dispatcher) {
        source.direct = mapOf(CHAT to listOf(gms))
        val deps = viewModel(CHAT).state.value.dependencies
        assertEquals(listOf(false), deps.needs.map { it.hidden })
        assertTrue(deps.hiddenNeeds.isEmpty())
    }

    @Test
    fun `always show keeps hidden dependencies visible and reports an undoable edit`() = runTest(dispatcher) {
        val vm = viewModel(PAY)
        vm.alwaysShowHiddenDependencies()
        advanceUntilIdle()

        val event = vm.events.first() as DetailEvent.Edit
        assertTrue(event.result.isSuccess)
        assertEquals(listOf(UiText.Plural(R.plurals.app_detail_msg_needs_shown, 2, listOf(2))), event.message)

        val app = source.repository.config.value.scope.getValue(PAY)
        assertEquals(setOf(GMS, STORE), app.alwaysShow)
        assertEquals(setOf("com.example.other"), app.alsoHide)
        assertTrue(vm.state.value.dependencies.hiddenNeeds.isEmpty())

        assertTrue(source.repository.undo().isSuccess)
        advanceUntilIdle()
        assertEquals(listOf(GMS, STORE), vm.state.value.dependencies.hiddenNeeds)
    }

    private companion object {
        const val PAY = "com.example.pay"
        const val CHAT = "com.example.chat"
        const val GMS = "com.google.android.gms"
        const val STORE = "com.android.vending"
        const val WEBVIEW = "com.google.android.trichromelibrary"
    }
}
