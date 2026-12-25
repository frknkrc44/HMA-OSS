package org.frknkrc44.hma_oss.zygote.service

import android.annotation.SuppressLint
import android.content.pm.IPackageManager
import android.os.Looper
import android.os.SystemClock
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.Logcat.logW
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.waitForService
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_NATIVE_SERVICE
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_SERVICE
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.SYSTEM_SERVER_CLASS
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

@SuppressLint("PrivateApi")
object SystemServerHook {
    private const val TAG = "SystemServerHook"
    private const val RETRY_INTERVAL_MS = 100L
    private const val CLASS_LOADER_TIMEOUT_MS = 30_000L
    private val initStarted = AtomicBoolean()

    @Volatile
    lateinit var classLoader: ClassLoader

    @JvmStatic
    fun init() {
        if (!initStarted.compareAndSet(false, true)) return
        logI(TAG) { "Trying to invoke universal mode" }

        thread {
            try {
                classLoader = awaitSystemServerClassLoader() ?: return@thread
                val pms = waitForService(PACKAGE_MANAGER_SERVICE) as? IPackageManager
                if (pms == null) {
                    logE(TAG) { "Package manager unavailable" }
                    return@thread
                }
                val pmn = waitForService(PACKAGE_MANAGER_NATIVE_SERVICE)
                logD(TAG) { "Got pms: $pms, $pmn" }

                UserService.register(pms, pmn)
                logI(TAG) { "User service started" }
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (cause: Throwable) {
                logE(TAG, cause) { "System service initialization failed" }
            }
        }
    }

    private fun awaitSystemServerClassLoader(): ClassLoader? {
        val start = SystemClock.elapsedRealtime()
        val deadline = start + CLASS_LOADER_TIMEOUT_MS
        var warned = false

        fun resolve(loader: ClassLoader?): ClassLoader? {
            if (loader == null) return null
            return try {
                loader.loadClass(SYSTEM_SERVER_CLASS)
                loader
            } catch (e: ClassNotFoundException) {
                if (!warned) {
                    warned = true
                    logW(TAG, e) { "SystemServer not found via ${loader.javaClass.name}" }
                }
                null
            }
        }

        while (SystemClock.elapsedRealtime() < deadline) {
            val loader = resolve(Looper.getMainLooper()?.thread?.contextClassLoader)
            if (loader != null) {
                logI(TAG) { "Class loader ready in ${SystemClock.elapsedRealtime() - start} ms" }
                return loader
            }
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining > 0) Thread.sleep(minOf(RETRY_INTERVAL_MS, remaining))
        }
        logE(TAG) { "Class loader unavailable after $CLASS_LOADER_TIMEOUT_MS ms" }
        return null
    }
}
