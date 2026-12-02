package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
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
        }
    }
}
