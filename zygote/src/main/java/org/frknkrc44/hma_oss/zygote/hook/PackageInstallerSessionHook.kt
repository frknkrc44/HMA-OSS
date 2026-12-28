package org.frknkrc44.hma_oss.zygote.hook

import android.content.pm.PackageInstaller
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook.classLoader
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.callMethod
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getStaticIntField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getIntField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import java.lang.reflect.Constructor

class PackageInstallerSessionHook : IFrameworkHook {
    override val TAG = "PackageInstallerSessionHook"

    private val exceptionConstructor: Constructor<*> by lazy {
        Class.forName(PACKAGE_INSTALLER_EXCEPTION_CLASS, true, classLoader)
            .constructors.first { it.parameterCount == 2 }
    }

    override fun load() {
        hooker.hookBefore(
            PACKAGE_INSTALLER_SESSION_CLASS,
            "validateApkInstallLocked",
        ) { methodName, frame, hookData ->
            val params = getObjectField(frame.thisObject, "params") ?: return@hookBefore
            if (getIntField(params, "mode") != PackageInstaller.SessionParams.MODE_INHERIT_EXISTING) {
                return@hookBefore
            }

            val target = getObjectField(params, "appPackageName") as? String ?: return@hookBefore
            // Validation runs on the session handler thread, where Binder.getCallingUid()
            // reports the system uid; the session's installer is the caller identity.
            val installer = callMethod(frame.thisObject, "getInstallerPackageName") as? String
                ?: return@hookBefore

            if (!service.shouldHide(installer, target)) return@hookBefore

            logD(TAG) { "@$methodName: applied existence hiding for $installer => $target" }
            service.increaseInstallerFilterCount(installer)

            hookData.result = null
            hookData.throwable = exceptionConstructor.newInstance(
                getStaticIntField("android.content.pm.PackageManager", "INSTALL_FAILED_INVALID_APK"),
                "Missing existing base package",
            ) as Throwable
        }
    }

    private companion object {
        const val PACKAGE_INSTALLER_SESSION_CLASS = "com.android.server.pm.PackageInstallerSession"
        const val PACKAGE_INSTALLER_EXCEPTION_CLASS = "com.android.server.pm.PackageManagerException"
    }
}
