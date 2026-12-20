package org.frknkrc44.hma_oss.ui.redesign.activity

import icu.nullptr.hidemyapplist.common.FilterHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/** Log levels written by the module (`Logcat.logWithLevelInternal`). */
enum class LogLevel {
    VERBOSE, DEBUG, INFO, WARN, ERROR, UNKNOWN;

    /**
     * Whether entries of this level pass the minimum level filter (0 = Debug … 3 = Error),
     * stored in `PrefManager.logFilter_level`. Unknown levels are always shown.
     */
    fun isShownAt(minLevel: Int): Boolean = when (this) {
        VERBOSE, DEBUG -> minLevel <= 0
        INFO -> minLevel <= 1
        WARN -> minLevel <= 2
        ERROR, UNKNOWN -> true
    }

    companion object {
        fun fromRaw(raw: String): LogLevel = when (raw) {
            "VERBS" -> VERBOSE
            "DEBUG" -> DEBUG
            "INFO" -> INFO
            "WARN" -> WARN
            "ERROR" -> ERROR
            else -> UNKNOWN
        }
    }
}

/** Minimum level choices offered as filter chips; [value] is the persisted preference value. */
enum class MinLogLevel(val value: Int) {
    DEBUG(0), INFO(1), WARN(2), ERROR(3);

    companion object {
        fun fromValue(value: Int): MinLogLevel = entries.firstOrNull { it.value == value } ?: DEBUG
    }
}

/**
 * One parsed log entry.
 *
 * @param id position in the parsed log, stable until the logs are reloaded.
 * @param rawLevel the level text as written, e.g. "DEBUG" or "?WTF?".
 */
data class LogEntry(
    val id: Int,
    val rawLevel: String,
    val date: String,
    val tag: String,
    val message: String,
) {
    val level: LogLevel get() = LogLevel.fromRaw(rawLevel)

    /** The entry in the module's log line format, for copying. */
    fun toLogLine(): String = "[$rawLevel] <$date> ($tag) ${message.trimEnd()}"
}

/** Parses the module's log text exactly like the legacy `LogsFragment` / `LogAdapter.parseLog`. */
object LogParser {
    private val pattern = Pattern.compile("\\[ ?(.*)] <(.*)> \\((.*?)\\) (.*)", Pattern.DOTALL)

    /** Parses one entry; null when [text] is not in the log line format. */
    fun parseEntry(text: String, id: Int = 0): LogEntry? {
        val matcher = pattern.matcher(text)
        if (!matcher.matches()) return null
        val level = matcher.group(1) ?: return null
        val date = matcher.group(2) ?: return null
        val tag = matcher.group(3) ?: return null
        val message = matcher.group(4) ?: return null
        return LogEntry(id, level, date, tag, message)
    }

    /**
     * Splits [raw] into entries in file order (oldest first). A line starting with `[` starts a
     * new entry; other lines (stack traces, multi-line messages) belong to the previous one.
     */
    fun parse(raw: String): List<LogEntry> = buildList {
        val cur = StringBuilder()
        fun flush() {
            if (cur.isNotEmpty()) parseEntry(cur.toString(), size)?.let(::add)
        }
        for (line in raw.split("\n")) {
            if (line.startsWith('[')) {
                flush()
                cur.clear()
            }
            if (cur.isNotEmpty()) cur.append('\n')
            cur.append(line)
        }
        flush()
    }
}

/** What the log list shows. */
data class LogFilter(
    val minLevel: MinLogLevel = MinLogLevel.DEBUG,
    val oldestFirst: Boolean = false,
    val query: String = "",
) {
    val isFiltering: Boolean get() = minLevel != MinLogLevel.DEBUG || query.isNotBlank()

    /**
     * Applies the level filter and search (message or tag, case-insensitive). Newest entries come
     * first unless [oldestFirst] (the legacy "Reverse order" preference).
     */
    fun apply(entries: List<LogEntry>): List<LogEntry> {
        val needle = query.trim()
        val filtered = entries.filter { entry ->
            entry.level.isShownAt(minLevel.value) &&
                (needle.isEmpty() ||
                    entry.message.contains(needle, ignoreCase = true) ||
                    entry.tag.contains(needle, ignoreCase = true))
        }
        return if (oldestFirst) filtered else filtered.asReversed()
    }
}

/** Filtered-query counts of one app. */
data class StatEntry(val packageName: String, val counts: FilterHolder.FilterCount) {
    val total: Int get() = counts.totalCount
}

object StatsParser {
    /** Per-app counts, highest total first (ties in the same order as the legacy screen). */
    fun sorted(holder: FilterHolder): List<StatEntry> =
        holder.filterCounts.keys
            .sortedWith { a, b -> holder.filterCounts[a]!!.totalCount.compareTo(holder.filterCounts[b]!!.totalCount) }
            .asReversed()
            .map { StatEntry(it, holder.filterCounts[it]!!) }
}

/** File name suggested when exporting logs, same as the legacy screen. */
fun logExportFileName(now: Date = Date(), locale: Locale = Locale.getDefault()): String {
    val date = SimpleDateFormat("yyyy-MM-dd_HH.mm.ss", locale).format(now)
    return "HMA-OSS_logs_$date.log"
}

/** Placeholder log text used when reading the logs fails, same as the legacy screen. */
fun logReadErrorText(appName: String, logFileLocation: String): String =
    "[ERROR] <01-01 01:01:01> ($appName) Cannot read logs due to Binder issues, try reading $logFileLocation manually"
