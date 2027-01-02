package org.frknkrc44.hma_oss.zygote.util

import android.os.SystemProperties
import android.util.Log
import icu.nullptr.hidemyapplist.common.JsonConfig
import org.frknkrc44.hma_oss.common.BuildConfig
import org.frknkrc44.hma_oss.zygote.service.UserService.service
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

@Suppress("SpellCheckingInspection")
object Logcat {
    private val logdReady: Boolean by lazy { SystemProperties.get("init.svc.logd") == "running" }

    private val executor: ExecutorService = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(1024), // an arbitrary capacity
        { r -> Thread(r) },
        ThreadPoolExecutor.DiscardOldestPolicy()
    )

    private val dateFormat = DateTimeFormatter.ofPattern("MM-dd HH:mm:ss", Locale.US)

    inline fun logV(tag: String, cause: Throwable? = null, msg: () -> String) = logWithLevel(Log.VERBOSE, tag, cause, msg)

    inline fun logD(tag: String, cause: Throwable? = null, msg: () -> String) = logWithLevel(Log.DEBUG, tag, cause, msg)

    inline fun logI(tag: String, cause: Throwable? = null, msg: () -> String) = logWithLevel(Log.INFO, tag, cause, msg)

    inline fun logW(tag: String, cause: Throwable? = null, msg: () -> String) = logWithLevel(Log.WARN, tag, cause, msg)

    inline fun logE(tag: String, cause: Throwable? = null, msg: () -> String) = logWithLevel(Log.ERROR, tag, cause, msg)

    @JvmStatic
    fun logILegacy(tag: String, msg: String) = logI(tag) { msg }

    @JvmStatic
    fun logELegacy(tag: String, msg: String, cause: Throwable?) = logE(tag, cause) { msg }

    @PublishedApi
    @Volatile
    internal var logSettingsCache = Pair(false, true)

    fun updateLogSettingsCache(config: JsonConfig) {
        logSettingsCache = Pair(
            config.errorOnlyLog,
            config.detailLog,
        )
    }

    inline fun logWithLevel(level: Int, tag: String, cause: Throwable? = null, msg: () -> String) {
        [val errorOnlyLog, val detailLog] = logSettingsCache
        if (level != Log.ERROR && errorOnlyLog) return
        if (level <= Log.DEBUG && !detailLog) return
        if (level == Log.VERBOSE && !BuildConfig.DEBUG) return

        logWithLevelInternal(level, tag, cause, msg())
    }

    @PublishedApi
    internal fun logWithLevelInternal(level: Int, tag: String, cause: Throwable? = null, msg: String) {
        val parsedMsg = buildString {
            val levelStr = when (level) {
                Log.VERBOSE -> "VERBS"
                Log.DEBUG   -> "DEBUG"
                Log.INFO    -> " INFO"
                Log.WARN    -> " WARN"
                Log.ERROR   -> "ERROR"
                else        -> "?WTF?"
            }
            val date = dateFormat.format(ZonedDateTime.now())
            append("[$levelStr] <$date> ($tag) $msg")
            if (!endsWith('\n')) append('\n')
            if (cause != null) {
                append(cause.stackTraceToString())
                if (!endsWith('\n')) append('\n')
            }
        }

        // add into logcat if available
        if (logdReady) {
            Log.i("HMA-OSS", parsedMsg)
        }

        // add into our log
        service?.apply {
            executor.execute {
                addLog(parsedMsg)
            }
        }
    }
}
