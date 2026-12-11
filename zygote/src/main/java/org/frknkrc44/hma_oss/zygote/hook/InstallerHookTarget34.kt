package org.frknkrc44.hma_oss.zygote.hook

import android.content.pm.PackageInstaller
import android.os.Build
import androidx.annotation.RequiresApi
import icu.nullptr.hidemyapplist.common.Constants.VENDING_PACKAGE_NAME
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.findConstructor
import java.lang.reflect.Constructor

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
class InstallerHookTarget34 : InstallerHookTarget33() {
    override val TAG = "InstallerHookTarget34"

    override val packageInstallSourceInfoConstructor: Constructor<*> by lazy {
        findConstructor(
            "android.content.pm.InstallSourceInfo",
            6,
        )!!
    }

    override val fakeSystemPackageInstallSourceInfo: Any by lazy {
        packageInstallSourceInfoConstructor.newInstance(
            null,
            null,
            null,
            null,
            null,
            PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED,
        )
    }

    override fun fakeUserPackageInstallSourceInfo(caller: String, callingUserId: Int): Any? {
        return packageInstallSourceInfoConstructor.newInstance(
            VENDING_PACKAGE_NAME,
            psPackageInfo?.signingInfo,
            getOriginatingPackageName(caller, callingUserId),
            VENDING_PACKAGE_NAME,
            VENDING_PACKAGE_NAME,
            PackageInstaller.PACKAGE_SOURCE_STORE,
        )
    }
}
