package org.frknkrc44.hma_oss.ui.redesign.activity

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelTest {

    private class FakeSource : ActivitySource {
        override val availability = MutableStateFlow(ServiceAvailability.Up)
        override var isServiceRunning = true
        var logs = "[ INFO] <d1> (A) first\n[ERROR] <d2> (B) second\n"
        var logsThrow = false
        var logsCleared = 0
        var stats: String? = """{"filterCounts":{"p.one":{"settingsCount":1},"p.two":{"othersCount":4}}}"""
        var statsCleared = 0
        override val packagesRefreshing = MutableStateFlow(false)
        override val isRefreshingPackages get() = packagesRefreshing.value
        val labels = mutableMapOf("p.one" to "One", "p.two" to "Two")

        override fun readLogs(): String = if (logsThrow) throw IOException("binder") else logs
        override fun clearLogs() {
            logsCleared++
            logs = ""
        }
        override val logFileLocation = "/data/hma.log"
        override val appName = "HMA-OSS"
        override fun detailedFilterStats() = stats
        override fun clearFilterStats() {
            statsCleared++
            stats = """{"filterCounts":{}}"""
        }
        override fun exportHeader() = "HEADER"
        override fun appLabel(packageName: String) = labels[packageName] ?: packageName
    }

    private class FakePrefs(override var minLevel: Int = 0, override var oldestFirst: Boolean = false) : LogPrefs

    private val dispatcher = StandardTestDispatcher()
    private val source = FakeSource()
    private val prefs = FakePrefs()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): ActivityViewModel =
        ActivityViewModel(source, prefs, dispatcher, dispatcher).also { advanceUntilIdle() }

    @Test
    fun `stays loading while connecting, then loads stats and logs`() = runTest(dispatcher) {
        source.availability.value = ServiceAvailability.Connecting
        val vm = viewModel()
        assertEquals(StatsState.Loading, vm.stats.value)
        assertEquals(LogsState.Loading, vm.logs.value)

        source.availability.value = ServiceAvailability.Up
        advanceUntilIdle()

        val stats = vm.stats.value as StatsState.Loaded
        assertEquals(listOf("p.two", "p.one"), stats.rows.map { it.packageName })
        assertEquals(listOf("Two", "One"), stats.rows.map { it.label })
        assertEquals(5, stats.total)

        val logs = vm.logs.value as LogsState.Loaded
        assertEquals(listOf("second", "first"), logs.entries.map { it.message.trim() })
        assertEquals(2, logs.totalCount)
        assertTrue(logs.canExport)
        assertFalse(vm.statsRefreshing.value)
        assertFalse(vm.logsRefreshing.value)
    }

    @Test
    fun `service down shows unavailable states`() = runTest(dispatcher) {
        source.availability.value = ServiceAvailability.Down
        source.isServiceRunning = false
        source.stats = null
        val vm = viewModel()
        assertEquals(StatsState.Unavailable, vm.stats.value)
        assertEquals(LogsState.Unavailable, vm.logs.value)
    }

    @Test
    fun `labels fall back to package names until packages are loaded`() = runTest(dispatcher) {
        source.packagesRefreshing.value = true
        val vm = viewModel()
        assertEquals(listOf("p.two", "p.one"), (vm.stats.value as StatsState.Loaded).rows.map { it.label })

        source.packagesRefreshing.value = false
        advanceUntilIdle()
        assertEquals(listOf("Two", "One"), (vm.stats.value as StatsState.Loaded).rows.map { it.label })
    }

    @Test
    fun `invalid stats json reports an error`() = runTest(dispatcher) {
        source.stats = "not json"
        val vm = viewModel()
        assertEquals(StatsState.Unavailable, vm.stats.value)
        assertEquals(ActivityMessage.StatsReadFailed, vm.messages.firstMessage())
    }

    @Test
    fun `read failure shows the legacy placeholder entry`() = runTest(dispatcher) {
        source.logsThrow = true
        val vm = viewModel()
        val entry = (vm.logs.value as LogsState.Loaded).entries.single()
        assertEquals(LogLevel.ERROR, entry.level)
        assertTrue(entry.message.contains("/data/hma.log"))
    }

    @Test
    fun `filter changes persist level and order and keep search in memory`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setMinLevel(MinLogLevel.WARN)
        vm.setOldestFirst(true)
        advanceUntilIdle()
        assertEquals(2, prefs.minLevel)
        assertTrue(prefs.oldestFirst)
        assertEquals(listOf("second"), (vm.logs.value as LogsState.Loaded).entries.map { it.message.trim() })

        vm.setMinLevel(MinLogLevel.DEBUG)
        vm.setQuery("FIR")
        advanceUntilIdle()
        assertEquals(listOf("first"), (vm.logs.value as LogsState.Loaded).entries.map { it.message.trim() })

        vm.setMinLevel(MinLogLevel.ERROR)
        vm.showAllLogs()
        advanceUntilIdle()
        assertEquals(0, prefs.minLevel)
        assertEquals("", vm.filter.value.query)
        assertEquals(listOf("first", "second"), (vm.logs.value as LogsState.Loaded).entries.map { it.message.trim() })
    }

    @Test
    fun `filter starts from saved preferences`() = runTest(dispatcher) {
        prefs.minLevel = 3
        prefs.oldestFirst = true
        val vm = viewModel()
        assertEquals(LogFilter(MinLogLevel.ERROR, oldestFirst = true), vm.filter.value)
    }

    @Test
    fun `clear logs and reset stats call the service and reload`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.clearLogs()
        advanceUntilIdle()
        assertEquals(1, source.logsCleared)
        assertEquals(ActivityMessage.LogsCleared, vm.messages.firstMessage())
        val logs = vm.logs.value as LogsState.Loaded
        assertEquals(0, logs.totalCount)
        assertFalse(logs.canExport)
        assertFalse(vm.hasLogsToExport())

        vm.resetStats()
        advanceUntilIdle()
        assertEquals(1, source.statsCleared)
        assertEquals(ActivityMessage.StatsReset, vm.messages.firstMessage())
        assertTrue((vm.stats.value as StatsState.Loaded).rows.isEmpty())
    }

    @Test
    fun `export writes header and unfiltered logs`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.setMinLevel(MinLogLevel.ERROR)
        val output = ByteArrayOutputStream()
        vm.exportLogs { output }
        advanceUntilIdle()
        assertEquals("HEADER\n\n" + source.logs, output.toString())
        assertEquals(ActivityMessage.LogsExported, vm.messages.firstMessage())
    }

    @Test
    fun `export reports failures and empty logs`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.exportLogs { null }
        advanceUntilIdle()
        assertEquals(ActivityMessage.ExportFailed, vm.messages.firstMessage())

        vm.exportLogs { throw IOException("denied") }
        advanceUntilIdle()
        assertEquals(ActivityMessage.ExportFailed, vm.messages.firstMessage())

        source.logs = ""
        vm.refreshLogs()
        advanceUntilIdle()
        vm.exportLogs { ByteArrayOutputStream() }
        advanceUntilIdle()
        assertEquals(ActivityMessage.NothingToExport, vm.messages.firstMessage())
    }

    @Test
    fun `expanded entries toggle and reset on reload`() = runTest(dispatcher) {
        val vm = viewModel()
        vm.toggleExpanded(1)
        assertEquals(setOf(1), vm.expanded.value)
        vm.toggleExpanded(1)
        assertTrue(vm.expanded.value.isEmpty())
        vm.toggleExpanded(0)
        vm.refreshLogs()
        advanceUntilIdle()
        assertTrue(vm.expanded.value.isEmpty())
    }

    private suspend fun Flow<ActivityMessage>.firstMessage(): ActivityMessage = first()
}
