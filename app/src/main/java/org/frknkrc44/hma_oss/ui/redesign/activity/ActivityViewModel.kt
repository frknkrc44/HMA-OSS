package org.frknkrc44.hma_oss.ui.redesign.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import icu.nullptr.hidemyapplist.common.FilterHolder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger

data class StatRow(val packageName: String, val label: String, val counts: FilterHolder.FilterCount) {
    val total: Int get() = counts.totalCount
}

sealed interface StatsState {
    data object Loading : StatsState

    /** The service did not report statistics (not running or too old). */
    data object Unavailable : StatsState

    data class Loaded(val rows: List<StatRow>, val total: Int) : StatsState
}

sealed interface LogsState {
    data object Loading : LogsState

    /** The service is not running, so its logs can't be read. */
    data object Unavailable : LogsState

    /**
     * @param entries entries passing the current [LogFilter], in display order.
     * @param totalCount all parsed entries.
     * @param canExport whether there is any log text to export.
     */
    data class Loaded(val entries: List<LogEntry>, val totalCount: Int, val canExport: Boolean) : LogsState
}

/** One-off snackbar messages. */
enum class ActivityMessage {
    StatsReset,
    StatsReadFailed,
    LogsCleared,
    LogsExported,
    ExportFailed,
    NothingToExport,
}

/** Loads statistics and logs from the module service on [ioDispatcher]. */
class ActivityViewModel(
    private val source: ActivitySource = ServiceActivitySource,
    private val prefs: LogPrefs = PrefManagerLogPrefs,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private sealed interface LoadedLogs {
        data object Loading : LoadedLogs
        data object Unavailable : LoadedLogs
        data class Loaded(val raw: String, val entries: List<LogEntry>) : LoadedLogs
    }

    private val _stats = MutableStateFlow<StatsState>(StatsState.Loading)
    val stats: StateFlow<StatsState> = _stats.asStateFlow()

    private val _statsRefreshing = MutableStateFlow(false)
    val statsRefreshing: StateFlow<Boolean> = _statsRefreshing.asStateFlow()

    private val loadedLogs = MutableStateFlow<LoadedLogs>(LoadedLogs.Loading)

    private val _logsRefreshing = MutableStateFlow(false)
    val logsRefreshing: StateFlow<Boolean> = _logsRefreshing.asStateFlow()

    private val _filter = MutableStateFlow(
        LogFilter(minLevel = MinLogLevel.fromValue(prefs.minLevel), oldestFirst = prefs.oldestFirst),
    )
    val filter: StateFlow<LogFilter> = _filter.asStateFlow()

    val logs: StateFlow<LogsState> = combine(loadedLogs, _filter) { loaded, filter ->
        when (loaded) {
            LoadedLogs.Loading -> LogsState.Loading
            LoadedLogs.Unavailable -> LogsState.Unavailable
            is LoadedLogs.Loaded -> LogsState.Loaded(
                entries = filter.apply(loaded.entries),
                totalCount = loaded.entries.size,
                canExport = loaded.raw.isNotEmpty(),
            )
        }
    }.flowOn(computeDispatcher).stateIn(viewModelScope, SharingStarted.Eagerly, LogsState.Loading)

    private val _expanded = MutableStateFlow<Set<Int>>(emptySet())

    /** Ids of log entries shown in full. */
    val expanded: StateFlow<Set<Int>> = _expanded.asStateFlow()

    private val _messages = Channel<ActivityMessage>(Channel.BUFFERED)
    val messages: Flow<ActivityMessage> = _messages.receiveAsFlow()

    private var statsJob: Job? = null
    private var logsJob: Job? = null
    private val statsLoads = AtomicInteger()
    private val logsLoads = AtomicInteger()

    /** Keeps [flag] true while any tracked load runs; cancelled loads may overlap their successor. */
    private suspend fun AtomicInteger.track(flag: MutableStateFlow<Boolean>, block: suspend () -> Unit) {
        synchronized(this) { flag.value = incrementAndGet() > 0 }
        try {
            block()
        } finally {
            synchronized(this) { flag.value = decrementAndGet() > 0 }
        }
    }

    init {
        viewModelScope.launch {
            source.availability.distinctUntilChanged().collect { availability ->
                if (availability != ServiceAvailability.Connecting) {
                    refreshStats()
                    refreshLogs()
                }
            }
        }
        viewModelScope.launch {
            // Labels can only be read once the package cache is ready (legacy reloads too).
            source.packagesRefreshing.distinctUntilChanged().collect { refreshing ->
                if (!refreshing) relabelStats()
            }
        }
    }

    fun refreshStats() {
        statsJob?.cancel()
        statsJob = viewModelScope.launch(ioDispatcher) {
            statsLoads.track(_statsRefreshing) { loadStats() }
        }
    }

    fun refreshLogs() {
        logsJob?.cancel()
        logsJob = viewModelScope.launch(ioDispatcher) {
            logsLoads.track(_logsRefreshing) { loadLogs() }
        }
    }

    fun resetStats() {
        statsJob?.cancel()
        statsJob = viewModelScope.launch(ioDispatcher) {
            statsLoads.track(_statsRefreshing) {
                source.clearFilterStats()
                _messages.send(ActivityMessage.StatsReset)
                loadStats()
            }
        }
    }

    fun clearLogs() {
        logsJob?.cancel()
        logsJob = viewModelScope.launch(ioDispatcher) {
            logsLoads.track(_logsRefreshing) {
                source.clearLogs()
                _messages.send(ActivityMessage.LogsCleared)
                loadLogs()
            }
        }
    }

    /** Whether [exportLogs] has something to write; check before asking for a file. */
    fun hasLogsToExport(): Boolean = (loadedLogs.value as? LoadedLogs.Loaded)?.raw?.isNotEmpty() == true

    fun notifyNothingToExport() {
        _messages.trySend(ActivityMessage.NothingToExport)
    }

    /** Writes device info and the unfiltered logs to the stream returned by [open]. */
    fun exportLogs(open: () -> OutputStream?) {
        viewModelScope.launch(ioDispatcher) {
            val raw = (loadedLogs.value as? LoadedLogs.Loaded)?.raw
            if (raw.isNullOrEmpty()) {
                _messages.send(ActivityMessage.NothingToExport)
                return@launch
            }
            val written = runCatching {
                open()?.use { output ->
                    output.write(source.exportHeader().toByteArray())
                    output.write("\n\n".toByteArray())
                    output.write(raw.toByteArray())
                    true
                } ?: false
            }.getOrDefault(false)
            _messages.send(if (written) ActivityMessage.LogsExported else ActivityMessage.ExportFailed)
        }
    }

    fun setMinLevel(level: MinLogLevel) {
        prefs.minLevel = level.value
        _filter.update { it.copy(minLevel = level) }
    }

    fun setOldestFirst(oldestFirst: Boolean) {
        prefs.oldestFirst = oldestFirst
        _filter.update { it.copy(oldestFirst = oldestFirst) }
    }

    fun setQuery(query: String) {
        _filter.update { it.copy(query = query) }
    }

    /** Clears the search and shows every level. */
    fun showAllLogs() {
        setQuery("")
        setMinLevel(MinLogLevel.DEBUG)
    }

    fun toggleExpanded(id: Int) {
        _expanded.update { if (id in it) it - id else it + id }
    }

    private suspend fun loadStats() {
        val json = runCatching { source.detailedFilterStats() }.getOrNull()
        if (json == null) {
            _stats.value = StatsState.Unavailable
            return
        }
        val holder = runCatching { FilterHolder.parse(json) }.getOrNull()
        if (holder == null) {
            _stats.value = StatsState.Unavailable
            _messages.send(ActivityMessage.StatsReadFailed)
            return
        }
        val labelsReady = !source.isRefreshingPackages
        val rows = StatsParser.sorted(holder).map { entry ->
            StatRow(
                packageName = entry.packageName,
                label = if (labelsReady) labelOf(entry.packageName) else entry.packageName,
                counts = entry.counts,
            )
        }
        _stats.value = StatsState.Loaded(rows, holder.totalCount)
    }

    private fun relabelStats() {
        if (_stats.value !is StatsState.Loaded) return
        viewModelScope.launch(ioDispatcher) {
            val current = _stats.value as? StatsState.Loaded ?: return@launch
            val rows = current.rows.map { it.copy(label = labelOf(it.packageName)) }
            _stats.compareAndSet(current, current.copy(rows = rows))
        }
    }

    private fun labelOf(packageName: String): String =
        runCatching { source.appLabel(packageName) }.getOrDefault(packageName)

    private fun loadLogs() {
        if (!source.isServiceRunning) {
            loadedLogs.value = LoadedLogs.Unavailable
            return
        }
        val raw = try {
            source.readLogs()
        } catch (_: Throwable) {
            logReadErrorText(
                runCatching { source.appName }.getOrDefault("HMA-OSS"),
                runCatching { source.logFileLocation }.getOrDefault("the log file"),
            )
        }
        _expanded.value = emptySet()
        loadedLogs.value = LoadedLogs.Loaded(raw, LogParser.parse(raw))
    }
}
