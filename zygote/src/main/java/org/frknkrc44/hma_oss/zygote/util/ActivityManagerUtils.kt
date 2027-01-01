package org.frknkrc44.hma_oss.zygote.util

import android.annotation.SuppressLint
import android.app.IActivityManager
import android.app.IUidObserver
import android.content.Context
import android.content.IContentProvider
import android.content.Intent
import android.os.IBinder
import android.os.RemoteException
import android.system.Os
import com.v7878.unsafe.Reflection.unreflect
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook.classLoader
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.waitForService

@SuppressLint("PrivateApi")
object ActivityManagerUtils {
    private val activityService by lazy { waitForService(Context.ACTIVITY_SERVICE) as? IActivityManager }

    private val activityLocalService by lazy {
        val clazz = classLoader.loadClass("com.android.server.wm.ActivityTaskManagerInternal")

        LocalServicesUtils.getService(clazz)
    }

    private val isCallerRecentsMethod by lazy {
        unreflect(
            activityLocalService!!.javaClass.getMethod(
                "isCallerRecents",
                Int::class.javaPrimitiveType,
            )
        )
    }

    @Throws(RemoteException::class)
    fun forceStopPackage(packageName: String, userId: Int) {
        activityService?.forceStopPackage(packageName, userId)
    }

    @Throws(RemoteException::class)
    fun startActivity(intent: Intent?, userId: Int) {
        activityService?.startActivityAsUser(
            null,
            if (Os.getuid() == 2000) "com.android.shell" else null,
            intent,
            null,
            null,
            null,
            0,
            0,
            null,
            null,
            userId,
        )
    }

    @Throws(RemoteException::class)
    fun registerUidObserver(observer: IUidObserver?, which: Int, cutpoint: Int, callingPackage: String? = null) {
        activityService?.registerUidObserver(observer, which, cutpoint, callingPackage)
    }

    fun getContentProviderExternal(name: String?, userId: Int, token: IBinder? = null, tag: String? = null): IContentProvider? {
        return activityService?.getContentProviderExternal(name, userId, token, tag)?.provider
    }

    val currentUser get() = activityService?.currentUser

    fun isCallerRecents(callingUid: Int) =
        isCallerRecentsMethod.invoke(activityLocalService, callingUid) == true
}
