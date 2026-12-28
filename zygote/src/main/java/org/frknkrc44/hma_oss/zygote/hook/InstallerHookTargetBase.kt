package org.frknkrc44.hma_oss.zygote.hook

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import icu.nullptr.hidemyapplist.common.Utils.getAppIdFromCallingUid
import icu.nullptr.hidemyapplist.common.Utils.getPackageInfoCompat
import icu.nullptr.hidemyapplist.common.Utils.getUserFromCallingUid
import org.frknkrc44.hma_oss.zygote.service.SystemServerHook
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.PackageManagerUtils.callerHasPermission
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getIntField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.INSTALL_FAILED_INVALID_APK
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.MISSING_EXISTING_BASE_PACKAGE
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_INSTALLER_SESSION_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_EXCEPTION_CLASS
import java.lang.reflect.Constructor

@SuppressLint("PrivateApi")
abstract class InstallerHookTargetBase : IFrameworkHook {
    override val TAG = "InstallerHookCommon"

    abstract val packageInstallSourceInfoConstructor: Constructor<*>?
    abstract val fakeSystemPackageInstallSourceInfo: Any?
    abstract fun fakeUserPackageInstallSourceInfo(caller: String, callingUserId: Int): Any?

    private val pmExceptionConstructor by lazy {
        val clazz = SystemServerHook.classLoader.loadClass(PACKAGE_MANAGER_EXCEPTION_CLASS)

        clazz.getDeclaredConstructor(
            Int::class.javaPrimitiveType,
            String::class.java,
        )
    }

    protected val psPackageInfo by lazy {
        try {
            pms.getPackageInfoCompat(
                VENDING_PACKAGE_NAME,
                PackageManager.GET_SIGNING_CERTIFICATES.toLong(),
                0
            )
        } catch (_: Throwable) {
            null
        }
    }

    override fun load() {
        hooker.apply {
            if (pmn != null) {
                hookBefore(
                    pmn!!.javaClass.name,
                    "getInstallerForPackage",
                ) { methodName, frame, hookData ->
                    applyInstallerHiding(
                        methodName,
                        Binder.getCallingUid(),
                        { frame.getArgument(1) as? String },
                    ) { _, _, ret ->
                        when (ret) {
                            Constants.FAKE_INSTALLATION_SOURCE_USER -> hookData.result = VENDING_PACKAGE_NAME
                            Constants.FAKE_INSTALLATION_SOURCE_SYSTEM -> hookData.result = "preload"
                        }
                    }
                }
            }

            hookBefore(
                arrayOf(PACKAGE_INSTALLER_SESSION_CLASS),
                arrayOf("validateApkInstallLocked", "validateInstallLocked"),
            ) { methodName, frame, hookData ->
                val session = frame.thisObject

                // this is a SessionParams object
                val params = runCatching {
                    getObjectField(session, "params")
                }.getOrNull() ?: return@hookBefore

                // we need reflection because no public get methods available
                val mode = runCatching {
                    getIntField(params, "mode")
                }.getOrNull() ?: return@hookBefore

                if (mode != PackageInstaller.SessionParams.MODE_INHERIT_EXISTING) {
                    return@hookBefore
                }

                val callingUid = runCatching {
                    getIntField(session, "mInstallerUid")
                }.getOrNull() ?: return@hookBefore

                // we only need appId part
                val appId = getAppIdFromCallingUid(callingUid)
                if (appId == Constants.UID_SYSTEM) return@hookBefore

                val target = runCatching {
                    getObjectField(params, "appPackageName") as? String
                }.getOrNull()
                if (target.isNullOrEmpty()) return@hookBefore

                val shouldHide = if (dataHolder.shouldHideFromUid(callingUid, target) == true) {
                    true
                } else {
                    val callingApps = getPackagesForUidLocal(callingUid)
                    val caller = callingApps.firstOrNull { service.shouldHide(it, target) }
                    if (caller != null) {
                        logD(TAG) { "@$methodName: caller: $caller target: $target" }
                        dataHolder.putShouldHideUidCache(callingUid, caller, target)
                        true
                    } else {
                        false
                    }
                }

                if (shouldHide) {
                    service.increasePMFilterCount(callingUid)
                    hookData.throwable = createMissingBasePackageException()
                }
            }
        }
    }

    inline fun applyInstallerHiding(
        methodName: String,
        callingUid: Int,
        findTargetApp: () -> String?,
        applyReturnValue: (caller: String, callingUser: Int, ret: Int) -> Unit,
    ) {
        if (callingUid == Constants.UID_SYSTEM) return

        val callingApps = getPackagesForUidLocal(callingUid)
        val callingUser = getUserFromCallingUid(callingUid)

        val query = findTargetApp() ?: return

        for (caller in callingApps) {
            val isHide = service.shouldHideInstallationSource(caller, query, callingUser)
            if (isHide == Constants.FAKE_INSTALLATION_SOURCE_DISABLED) continue

            logD(TAG) { "@$methodName: Applied installer hiding for $caller - $callingUid => $isHide" }

            applyReturnValue(caller, callingUser, isHide)

            service.increaseInstallerFilterCount(caller)
            break
        }
    }

    fun getOriginatingPackageName(caller: String, callingUserId: Int): String? {
        val hasPerm = callerHasInstallPermission(caller, callingUserId)
        return if (hasPerm) VENDING_PACKAGE_NAME else null
    }

    private fun callerHasInstallPermission(caller: String, callingUserId: Int) =
        pms.callerHasPermission(
            Manifest.permission.INSTALL_PACKAGES, caller, callingUserId)

    private fun createMissingBasePackageException() = pmExceptionConstructor.newInstance(
        INSTALL_FAILED_INVALID_APK,
        MISSING_EXISTING_BASE_PACKAGE
    ) as Throwable
}
