package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import android.os.Build
import androidx.annotation.RequiresApi
import org.frknkrc44.hma_oss.zygote.util.CrossUserUtils.enforceCrossUserPermissionNoThrow
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPackageName
import org.frknkrc44.hma_oss.zygote.util.UserManagerUtils.isUserExists
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.APPS_FILTER_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GAI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GPI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PACKAGE_MANAGER_SERVICE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PMS_COMPUTER_TRACKER_CLASS

@RequiresApi(Build.VERSION_CODES.S)
class PmsHookTarget31 : PmsHookTargetBase() {
    override val TAG = "PmsHookTarget31"

    override fun load() {
        hooker.apply {
            hookBefore(
                PMS_COMPUTER_TRACKER_CLASS,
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
                PMS_COMPUTER_TRACKER_CLASS,
                "getPackageSettingInternal",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(2) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PMS_COMPUTER_TRACKER_CLASS,
                "getPackageInfoInternal",
            ) { methodName, frame, hookData ->
                val userId = frame.getArgument(5) as? Int ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = frame.getArgument(3) as? Int ?: 0
                val valid = enforceCrossUserPermissionNoThrow(
                    frame.thisObject, userId,
                    ENFORCE_CROSS_USER_MSG_GPI, hookData,
                    (flags.toLong() and 0x400000L) != 0L,
                    false,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(4) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PMS_COMPUTER_TRACKER_CLASS,
                "getApplicationInfoInternal",
            ) { methodName, frame, hookData ->
                val userId = frame.getArgument(4) as? Int ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = frame.getArgument(2) as? Int ?: 0
                val valid = enforceCrossUserPermissionNoThrow(
                    frame.thisObject, userId,
                    ENFORCE_CROSS_USER_MSG_GAI, hookData,
                    (flags.toLong() and 0x400000L) != 0L,
                    true,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(3) as? Int },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                PMS_COMPUTER_TRACKER_CLASS,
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
                PACKAGE_MANAGER_SERVICE_CLASS,
                "getNameForUid",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { Binder.getCallingUid() },
                    {
                        getPackagesForUidLocal(
                            frame.getArgument(1) as Int).firstOrNull()
                    },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                APPS_FILTER_CLASS,
                "shouldFilterApplication",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(1) as? Int },
                    { getPackageName(frame.getArgument(3)) },
                    ::getPackagesForUidLocal,
                    true,
                )
            }
        }
    }
}
