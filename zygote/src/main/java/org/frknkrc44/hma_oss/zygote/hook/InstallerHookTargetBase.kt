package org.frknkrc44.hma_oss.zygote.hook

import android.Manifest
import android.content.pm.PackageManager
import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import icu.nullptr.hidemyapplist.common.Utils.getPackageInfoCompat
import icu.nullptr.hidemyapplist.common.Utils.getUserFromCallingUid
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.PackageManagerUtils.callerHasPermission
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import java.lang.reflect.Constructor

abstract class InstallerHookTargetBase : IFrameworkHook {
    override val TAG = "InstallerHookCommon"

    abstract val packageInstallSourceInfoConstructor: Constructor<*>?
    abstract val fakeSystemPackageInstallSourceInfo: Any?
    abstract fun fakeUserPackageInstallSourceInfo(caller: String, callingUserId: Int): Any?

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
            if (service.pmn != null) {
                hookBefore(
                    service.pmn!!.javaClass.name,
                    "getInstallerForPackage",
                ) { methodName, frame, returnValue ->
                    applyInstallerHiding(
                        methodName,
                        Binder.getCallingUid(),
                        { frame.getArgument(1) as? String },
                    ) { _, _, ret ->
                        when (ret) {
                            Constants.FAKE_INSTALLATION_SOURCE_USER -> returnValue.result = VENDING_PACKAGE_NAME
                            Constants.FAKE_INSTALLATION_SOURCE_SYSTEM -> returnValue.result = "preload"
                        }
                    }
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

        val callingApps = getPackagesForUidLocal(pms, callingUid)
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
}
