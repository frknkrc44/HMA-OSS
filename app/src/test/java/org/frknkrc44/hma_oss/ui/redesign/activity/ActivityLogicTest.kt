package org.frknkrc44.hma_oss.ui.redesign.activity

import icu.nullptr.hidemyapplist.common.FilterHolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

class ActivityLogicTest {

    // Same shape as zygote Logcat.logWithLevelInternal: padded level, trailing newline per entry.
    private val raw = buildString {
        append("[VERBS] <12-20 10:00:00> (Hook) verbose detail\n")
        append("[DEBUG] <12-20 10:00:01> (Hook) debug detail\n")
        append("[ INFO] <12-20 10:00:02> (HMA-Service) Service started\n")
        append("[ WARN] <12-20 10:00:03> (Settings) Slow query for Bank\n")
        append("[ERROR] <12-20 10:00:04> (Hook) Failed\n")
        append("java.lang.IllegalStateException: boom\n")
        append("    at a.b.c(Unknown Source)\n")
        append("[?WTF?] <12-20 10:00:05> (Odd) strange level\n")
    }

    private val entries = LogParser.parse(raw)

    @Test
    fun `parses levels, dates, tags and multi-line messages in file order`() {
        assertEquals(listOf("VERBS", "DEBUG", "INFO", "WARN", "ERROR", "?WTF?"), entries.map { it.rawLevel })
        assertEquals((0..5).toList(), entries.map { it.id })
        assertEquals(
            listOf(LogLevel.VERBOSE, LogLevel.DEBUG, LogLevel.INFO, LogLevel.WARN, LogLevel.ERROR, LogLevel.UNKNOWN),
            entries.map { it.level },
        )
        val error = entries[4]
        assertEquals("12-20 10:00:04", error.date)
        assertEquals("Hook", error.tag)
        assertEquals("Failed\njava.lang.IllegalStateException: boom\n    at a.b.c(Unknown Source)", error.message)
        // The legacy parser keeps the empty line after each entry as a trailing newline.
        assertEquals("strange level\n", entries[5].message)
        assertEquals("Service started", entries[2].message)
    }

    @Test
    fun `text before the first entry and malformed entries are dropped`() {
        val parsed = LogParser.parse("garbage line\n[ INFO] missing parts\n[ INFO] <d> (T) ok")
        assertEquals(1, parsed.size)
        assertEquals("ok", parsed.single().message)
        assertEquals(0, parsed.single().id)
        assertTrue(LogParser.parse("").isEmpty())
        assertNull(LogParser.parseEntry("not a log line"))
    }

    @Test
    fun `read error placeholder parses as an error entry`() {
        val entry = LogParser.parse(logReadErrorText("HMA-OSS", "/data/log")).single()
        assertEquals(LogLevel.ERROR, entry.level)
        assertEquals("HMA-OSS", entry.tag)
        assertEquals("Cannot read logs due to Binder issues, try reading /data/log manually", entry.message)
    }

    @Test
    fun `minimum level matches the legacy filter`() {
        fun shown(min: MinLogLevel) = LogFilter(minLevel = min, oldestFirst = true).apply(entries).map { it.rawLevel }
        assertEquals(listOf("VERBS", "DEBUG", "INFO", "WARN", "ERROR", "?WTF?"), shown(MinLogLevel.DEBUG))
        assertEquals(listOf("INFO", "WARN", "ERROR", "?WTF?"), shown(MinLogLevel.INFO))
        assertEquals(listOf("WARN", "ERROR", "?WTF?"), shown(MinLogLevel.WARN))
        assertEquals(listOf("ERROR", "?WTF?"), shown(MinLogLevel.ERROR))
    }

    @Test
    fun `newest first unless oldest first is set`() {
        assertEquals(listOf(5, 4, 3, 2, 1, 0), LogFilter().apply(entries).map { it.id })
        assertEquals(listOf(0, 1, 2, 3, 4, 5), LogFilter(oldestFirst = true).apply(entries).map { it.id })
    }

    @Test
    fun `search matches message or tag case-insensitively`() {
        fun search(query: String) = LogFilter(query = query, oldestFirst = true).apply(entries).map { it.id }
        assertEquals(listOf(3), search("  bank "))
        assertEquals(listOf(0, 1, 4), search("HOOK"))
        assertEquals(listOf(4), search("illegalstate"))
        assertEquals(listOf(0, 1, 2, 3, 4, 5), search("   "))
        assertTrue(search("nothing").isEmpty())
        assertEquals(listOf(4), LogFilter(MinLogLevel.ERROR, query = "hook").apply(entries).map { it.id })
    }

    @Test
    fun `filter reports whether it hides anything`() {
        assertFalse(LogFilter(oldestFirst = true).isFiltering)
        assertTrue(LogFilter(minLevel = MinLogLevel.INFO).isFiltering)
        assertTrue(LogFilter(query = "x").isFiltering)
    }

    @Test
    fun `min level preference values round-trip and fall back to debug`() {
        MinLogLevel.entries.forEach { assertEquals(it, MinLogLevel.fromValue(it.value)) }
        assertEquals(MinLogLevel.DEBUG, MinLogLevel.fromValue(42))
    }

    @Test
    fun `copied line keeps the log format without trailing whitespace`() {
        assertEquals("[WARN] <12-20 10:00:03> (Settings) Slow query for Bank", entries[3].toLogLine())
        assertEquals("[?WTF?] <12-20 10:00:05> (Odd) strange level", entries[5].toLogLine())
    }

    @Test
    fun `stats are sorted by total descending with legacy tie order`() {
        val holder = FilterHolder(
            linkedMapOf(
                "a" to FilterHolder.FilterCount(packageManagerCount = 1),
                "b" to FilterHolder.FilterCount(settingsCount = 5, othersCount = 1),
                "c" to FilterHolder.FilterCount(installerCount = 1),
                "d" to FilterHolder.FilterCount(activityLaunchCount = 3),
            ),
        )
        val sorted = StatsParser.sorted(holder)
        // Stable ascending sort reversed: ties appear in reverse insertion order.
        assertEquals(listOf("b", "d", "c", "a"), sorted.map { it.packageName })
        assertEquals(listOf(6, 3, 1, 1), sorted.map { it.total })
        assertTrue(StatsParser.sorted(FilterHolder()).isEmpty())
    }

    @Test
    fun `stats json from the service parses`() {
        val holder = FilterHolder.parse(
            """{"filterCounts":{"com.example.bank":{"packageManagerCount":4,"settingsCount":2}}}""",
        )
        val entry = StatsParser.sorted(holder).single()
        assertEquals("com.example.bank", entry.packageName)
        assertEquals(6, entry.total)
    }

    @Test
    fun `export file name matches the legacy pattern`() {
        val date: Date = GregorianCalendar(2026, 11, 20, 9, 5, 7).time
        assertEquals("HMA-OSS_logs_2026-12-20_09.05.07.log", logExportFileName(date, Locale.ROOT))
    }
}
