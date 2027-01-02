package org.frknkrc44.hma_oss.zygote.hook

import android.annotation.SuppressLint
import android.os.Binder
import android.os.Build
import androidx.annotation.RequiresApi
import icu.nullptr.hidemyapplist.common.OSUtils
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.lastOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.CrossUserUtils.enforceCrossUserPermissionNoThrow
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPackageName
import org.frknkrc44.hma_oss.zygote.util.UserManagerUtils.isUserExists
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.APPS_FILTER_IMPL_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.COMPUTER_ENGINE_CLASS
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GAI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GPI

@SuppressLint("PrivateApi")
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
open class PmsHookTarget33 : PmsHookTargetBase() {
    override val TAG = "PmsHookTarget33"

    @Suppress("UNCHECKED_CAST")
    override fun load() {
        hooker.apply {
            // Samsung related fix
            if (OSUtils.isSamsung()) {
                hookAfter(
                    COMPUTER_ENGINE_CLASS,
                    "generatePackageInfo",
                ) { methodName, frame, hookData ->
                    applyPackageHiding(
                        methodName,
                        hookData,
                        { Binder.getCallingUid() },
                        { getPackageName(frame.getArgument(1)) },
                        ::getPackagesForUidLocal,
                        null,
                    )
                }
            } else {
                hookBefore(
                    COMPUTER_ENGINE_CLASS,
                    "addPackageHoldingPermissions",
                ) { methodName, frame, hookData ->
                    applyPackageHiding(
                        methodName,
                        hookData,
                        { Binder.getCallingUid() },
                        { getPackageName(frame.getArgument(2)) },
                        ::getPackagesForUidLocal,
                        null,
                    )
                }
            }

            hookBefore(
                COMPUTER_ENGINE_CLASS,
                "getPackageInfoInternal",
            ) { methodName, frame, hookData ->
                val args = frame.dumpArgs()
                val userId = args.lastOrNullWithType<Int>() ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = args.lastOrNullWithType<Long>() ?: 0L
                val valid = enforceCrossUserPermissionNoThrow(
                    frame.thisObject, userId,
                    ENFORCE_CROSS_USER_MSG_GPI, hookData,
                    (flags and 0x400000L) != 0L,
                    false,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { args.firstOrNullWithType() },
                    { args.firstOrNullWithType() },
                    ::getPackagesForUidLocal,
                    null,
                )
            }

            hookBefore(
                COMPUTER_ENGINE_CLASS,
                "getApplicationInfoInternal",
            ) { methodName, frame, hookData ->
                val args = frame.dumpArgs()
                val userId = args.lastOrNullWithType<Int>() ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = null
                    return@hookBefore
                }
                val flags = args.lastOrNullWithType<Long>() ?: 0L
                val valid = enforceCrossUserPermissionNoThrow(
                    frame.thisObject, userId,
                    ENFORCE_CROSS_USER_MSG_GAI, hookData,
                    (flags and 0x400000L) != 0L,
                    true,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { args.firstOrNullWithType() },
                    { args.firstOrNullWithType() },
                    ::getPackagesForUidLocal,
                    null,
                )
            }


            hookBefore(
                COMPUTER_ENGINE_CLASS,
                "getPackageUidInternal",
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) 5
                else 4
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
                COMPUTER_ENGINE_CLASS,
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
                APPS_FILTER_IMPL_CLASS,
                "shouldFilterApplication",
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(2) as? Int },
                    { getPackageName(frame.getArgument(4)) },
                    ::getPackagesForUidLocal,
                    true,
                )
            }
        }
    }
}
