package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import android.os.Build
import androidx.annotation.RequiresApi
import icu.nullptr.hidemyapplist.common.Constants.FAKE_INSTALLATION_SOURCE_SYSTEM
import icu.nullptr.hidemyapplist.common.Constants.FAKE_INSTALLATION_SOURCE_USER
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.findConstructor
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import java.lang.reflect.Constructor

@RequiresApi(Build.VERSION_CODES.R)
class InstallerHookTarget30 : InstallerHookTarget29() {
    override val TAG = "InstallerHookTarget30"

    override val packageInstallSourceInfoConstructor: Constructor<*> by lazy {
        findConstructor(
            "android.content.pm.InstallSourceInfo",
            4,
        )!!
    }

    override val fakeSystemPackageInstallSourceInfo: Any by lazy {
        packageInstallSourceInfoConstructor.newInstance(
            null,
            null,
            null,
            null,
        )
    }

    override fun fakeUserPackageInstallSourceInfo(caller: String, callingUserId: Int): Any? {
        return packageInstallSourceInfoConstructor.newInstance(
            VENDING_PACKAGE_NAME,
            psPackageInfo?.signingInfo,
            getOriginatingPackageName(caller, callingUserId),
            VENDING_PACKAGE_NAME,
        )
    }

    override fun load() {
        super.load()

        hooker.apply {
            hookBefore(
                pms.javaClass.name,
                "getInstallSourceInfo",
            ) { methodName, frame, returnValue ->
                applyInstallerHiding(
                    methodName,
                    Binder.getCallingUid(),
                    { frame.getArgument(1) as? String }
                ) { caller, callingUser, ret ->
                    when (ret) {
                        FAKE_INSTALLATION_SOURCE_USER -> returnValue.result =
                            fakeUserPackageInstallSourceInfo(caller, callingUser)
                        FAKE_INSTALLATION_SOURCE_SYSTEM -> returnValue.result =
                            fakeSystemPackageInstallSourceInfo
                    }
                }
            }
        }
    }
}
