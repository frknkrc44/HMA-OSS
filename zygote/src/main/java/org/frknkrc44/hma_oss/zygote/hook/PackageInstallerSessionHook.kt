package org.frknkrc44.hma_oss.zygote.hook

import android.content.pm.PackageInstaller
import android.os.Process
import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logE
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getIntField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import java.lang.reflect.Constructor

class PackageInstallerSessionHook : IFrameworkHook {
    override val TAG = "PackageInstallerSessionHook"

    @Volatile
    private var pmExceptionCtor: Constructor<*>? = null

    private fun createMissingBasePackageException(classLoader: ClassLoader?): Throwable? {
        val ctor = pmExceptionCtor ?: runCatching {
            val clazz = Class.forName(
                "com.android.server.pm.PackageManagerException",
                false,
                classLoader,
            )
            clazz.getDeclaredConstructor(Int::class.java, String::class.java).apply {
                isAccessible = true
            }
        }.onFailure {
            logE(TAG, it) { "Failed to resolve PackageManagerException(int, String)" }
        }.getOrNull()?.also { pmExceptionCtor = it } ?: return null

        return runCatching {
            ctor.newInstance(INSTALL_FAILED_INVALID_APK, MISSING_EXISTING_BASE_PACKAGE) as Throwable
        }.onFailure {
            logE(TAG, it) { "Failed to instantiate PackageManagerException" }
        }.getOrNull()
    }

    override fun load() {
        hooker.hookBefore(
            arrayOf("com.android.server.pm.PackageInstallerSession"),
            arrayOf("validateApkInstallLocked", "validateInstallLocked"),
        ) { methodName, frame, hookData ->
            val session = frame.thisObject
            val params = runCatching { getObjectField(session, "params") }.getOrNull()
                ?: return@hookBefore
            val mode = runCatching { getIntField(params, "mode") }.getOrNull()
                ?: return@hookBefore
            if (mode != PackageInstaller.SessionParams.MODE_INHERIT_EXISTING) {
                return@hookBefore
            }

            val targetPackage = runCatching {
                getObjectField(params, "appPackageName") as? String
            }.getOrNull()
            if (targetPackage.isNullOrEmpty()) return@hookBefore

            val callingUid = runCatching { getIntField(session, "mInstallerUid") }.getOrNull()
                ?: return@hookBefore
            if (callingUid < 0 ||
                callingUid == Constants.UID_SYSTEM ||
                callingUid % PER_USER_RANGE < Process.FIRST_APPLICATION_UID
            ) {
                return@hookBefore
            }

            val shouldHide = if (dataHolder.shouldHideFromUid(callingUid, targetPackage) == true) {
                service.increasePMFilterCount(callingUid)
                true
            } else {
                val callingApps = getPackagesForUidLocal(callingUid)
                val caller = callingApps.firstOrNull { service.shouldHide(it, targetPackage) }
                if (caller != null) {
                    logD(TAG) { "@$methodName: hiding$targetPackage from $caller ($callingUid)" }
                    dataHolder.putShouldHideUidCache(callingUid, caller, targetPackage)
                    service.increasePMFilterCount(caller)
                    true
                } else {
                    false
                }
            }

            if (shouldHide) {
                val exception = createMissingBasePackageException(session.javaClass.classLoader)
                    ?: return@hookBefore
                hookData.throwable = exception
                hookData.result = null
            }
        }
    }

    companion object {
        private const val INSTALL_FAILED_INVALID_APK = -2
        private const val MISSING_EXISTING_BASE_PACKAGE = "Missing existing base package"
        private const val PER_USER_RANGE = 100000
    }
}
