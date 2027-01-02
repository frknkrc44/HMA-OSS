package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import com.v7878.unsafe.Reflection.unreflect
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook.classLoader

@SuppressLint("PrivateApi")
object LocalServicesUtils {
    private val getServiceMethod by lazy {
        val localServices = classLoader.loadClass("com.android.server.LocalServices")
        unreflect(
            localServices.getMethod("getService", Class::class.java)
        )
    }

    fun getService(clazz: Class<*>): Any? =
        getServiceMethod.invoke(clazz)
}
