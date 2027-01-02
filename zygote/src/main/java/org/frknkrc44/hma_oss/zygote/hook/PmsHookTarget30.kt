package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import android.os.Build
import androidx.annotation.RequiresApi
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPackageName
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.APPS_FILTER_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_SERVICE_CLASS

@RequiresApi(Build.VERSION_CODES.R)
class PmsHookTarget30 : PmsHookTarget29N30() {
    override val TAG = "PmsHookTarget30"

    override fun load() {
        super.load()

        hooker.apply {
            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getPackageSetting",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { Binder.getCallingUid() },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getPackageUidInternal",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(4) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    -1,
                )
            }

            hookBefore(
                APPS_FILTER_CLASS,
                "shouldFilterApplication",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(1) as Int },
                    { getPackageName(frame.getArgument(3)) },
                    ::getPackagesForUidLocal,
                    true,
                )
            }
        }
    }
}
