package org.frknkrc44.hma_oss.ui.redesign.apps

import androidx.lifecycle.SavedStateHandle
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import icu.nullptr.hidemyapplist.service.PrefManager.SortMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.AppsRepository
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.Dependency
import org.frknkrc44.hma_oss.data.DependencyReason
import org.frknkrc44.hma_oss.data.EditResult
import org.frknkrc44.hma_oss.data.FakeConfigStore
import org.frknkrc44.hma_oss.ui.redesign.picker.AppTypes
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class AppsDependencyWarningsTest {

    private val gms = Dependency(GMS, setOf(DependencyReason.GooglePlayServices))
    private val store = Dependency(STORE, setOf(DependencyReason.PlayStoreBilling))

    private fun row(pkg: String, isSystem: Boolean = false) = AppRowUi(
        packageName = pkg, label = pkg, isSystem = isSystem, restricted = false, useWhitelist = false,
        profileName = null, profileOutOfSync = false, listNames = emptyList(), smartListNames = emptyList(),
        settingTemplateNames = emptyList(), settingsPresetNames = emptyList(), alsoHideCount = 0,
        alwaysShowCount = 0, extraSettingCount = 0,
    )

    @Test
    fun `counts hidden dependencies of restricted apps only`() {
        val config = JsonConfig(
            scope = mutableMapOf(
                PAY to AppConfig(extraAppList = mutableSetOf(GMS, STORE)),
                CHAT to AppConfig(applyPresets = mutableSetOf("suspicious")),
                NOTES to AppConfig(),
            ),
        )
        val warnings = AppsLogic.dependencyWarnings(
            config = config,
            dependencies = mapOf(PAY to listOf(gms, store), CHAT to listOf(gms), NOTES to listOf(gms), FREE to listOf(gms)),
            rows = listOf(row(PAY), row(CHAT), row(NOTES), row(FREE)),
            presetMembers = { setOf(GMS) },
            isSystem = { false },
        )
        assertEquals(mapOf(PAY to 2, CHAT to 1), warnings)
    }

    @Test
    fun `system flags come from the rows, then from the source`() {
        val config = JsonConfig(scope = mutableMapOf(PAY to AppConfig(useWhitelist = true, excludeSystemApps = true)))
        val deps = mapOf(PAY to listOf(gms, store))

        // GMS is a listed system row; the Play Store is not listed and the source says it's a user app
        val fromRows = AppsLogic.dependencyWarnings(config, deps, listOf(row(GMS, isSystem = true)), { emptySet() }, { false })
        assertEquals(mapOf(PAY to 1), fromRows)

        val fromSource = AppsLogic.dependencyWarnings(config, deps, emptyList(), { emptySet() }, { true })
        assertEquals(emptyMap<String, Int>(), fromSource)
    }

    @Test
    fun `no dependencies means no warnings`() {
        val config = JsonConfig(scope = mutableMapOf(PAY to AppConfig(extraAppList = mutableSetOf(GMS))))
        assertEquals(emptyMap<String, Int>(), AppsLogic.dependencyWarnings(config, emptyMap(), emptyList(), { emptySet() }, { false }))
    }

    private class FakeSource(config: JsonConfig, packages: List<String>) : AppsSource {
        val store = FakeConfigStore(config)
        override val repository = ConfigRepository(store)
        override val rows: Flow<List<AppRowUi>> = combine(MutableStateFlow(packages), repository.config) { pkgs, cfg ->
            AppsRepository.buildRows(pkgs, cfg, { it }, { false })
        }
        override val isRefreshing = MutableStateFlow(false)
        override val dependencies = MutableStateFlow<Map<String, List<Dependency>>>(emptyMap())

        override fun refresh() = Unit
        override fun timeOf(packageName: String, method: SortMethod): Long? = null
        override fun locale(): Locale = Locale.ROOT
    }

    private class FakePrefs : AppsPrefs {
        override var types = AppTypes.DEFAULT
        override var sortMethod = SortMethod.BY_LABEL
        override var reverseOrder = false
        override var filterName: String? = null
        override var selectionTipDismissed = true
    }

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `view model adds warnings once dependencies load and drops them after Always show`() = runTest(dispatcher) {
        val source = FakeSource(
            JsonConfig(scope = mutableMapOf(PAY to AppConfig(useWhitelist = true))),
            listOf(PAY, NOTES, GMS),
        )
        val vm = AppsViewModel(SavedStateHandle(), source, FakePrefs(), dispatcher, dispatcher)
        advanceUntilIdle()
        assertEquals(emptyMap<String, Int>(), vm.state.value.dependencyWarnings)

        source.dependencies.value = mapOf(PAY to listOf(gms), NOTES to listOf(gms))
        advanceUntilIdle()
        assertEquals(mapOf(PAY to 1), vm.state.value.dependencyWarnings)

        assertTrue(source.repository.addToAlwaysShow(PAY, listOf(GMS)) is EditResult.Success)
        advanceUntilIdle()
        assertEquals(emptyMap<String, Int>(), vm.state.value.dependencyWarnings)
    }

    private companion object {
        const val PAY = "com.example.pay"
        const val CHAT = "com.example.chat"
        const val NOTES = "com.example.notes"
        const val FREE = "com.example.free"
        const val GMS = "com.google.android.gms"
        const val STORE = "com.android.vending"
    }
}
