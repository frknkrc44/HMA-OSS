package org.frknkrc44.hma_oss.zygote.hook

import android.content.pm.PackageInstaller
import android.content.pm.ParceledListSlice
import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_INSTALLER_SERVICE_CLASS
import java.lang.reflect.Constructor

open class InstallerHookTarget29 : InstallerHookTargetBase() {
    override val TAG = "InstallerHookTarget29"

    // not required until SDK 30
    override val packageInstallSourceInfoConstructor: Constructor<*>? = null
    override val fakeSystemPackageInstallSourceInfo: Any? = null
    override fun fakeUserPackageInstallSourceInfo(caller: String, callingUserId: Int): Any? = null

    override fun load() {
        super.load()

        hooker.apply {
            hookBefore(
                pms.javaClass.name,
                "getInstallerPackageName",
            ) { methodName, frame, returnValue ->
                applyInstallerHiding(
                    methodName,
                    Binder.getCallingUid(),
                    { frame.getArgument(1) as? String },
                ) { _, _, ret ->
                    when (ret) {
                        Constants.FAKE_INSTALLATION_SOURCE_USER -> returnValue.result = VENDING_PACKAGE_NAME
                        Constants.FAKE_INSTALLATION_SOURCE_SYSTEM -> returnValue.result = null
                    }
                }
            }

            hookAfter(
                PACKAGE_INSTALLER_SERVICE_CLASS,
                "getAllSessions",
            ) { methodName, _, returnValue ->
                val caller = getPackagesForUidLocal(pms).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                @Suppress("UNCHECKED_CAST")
                val session = returnValue.result as? ParceledListSlice<PackageInstaller.SessionInfo> ?: return@hookAfter
                val filtered = session.list.filterNot {
                    service.shouldHideMultiple(caller,
                        it.appPackageName, it.installerPackageName)
                }

                val filterCount = session.list.size - filtered.size
                if (filterCount > 0) {
                    logD(TAG) { "@$methodName: $filterCount entries hidden from $caller" }
                    returnValue.result = ParceledListSlice(filtered)
                    service.increasePMFilterCount(caller, filterCount)
                }
            }
        }
    }
}
