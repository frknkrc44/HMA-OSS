package org.frknkrc44.hma_oss.zygote.util

import android.util.ArraySet
import android.util.SparseArray
import com.v7878.unsafe.Reflection.getDeclaredMethod
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook

@Suppress("PrivateApi", "UNCHECKED_CAST")
object SystemConfigUtils {
    private val systemConfig by lazy {
        val clazz = SystemServerHook.classLoader!!.loadClass("com.android.server.SystemConfig")
        getDeclaredMethod(clazz, "getInstance").invoke(null)
    }

    val systemPermissions by lazy {
        try {
            getDeclaredMethod(systemConfig.javaClass, "getSystemPermissions")
                .invoke(systemConfig) as SparseArray<ArraySet<String>>
        } catch (_: Throwable) {
            SparseArray<ArraySet<String>>()
        }
    }
}
