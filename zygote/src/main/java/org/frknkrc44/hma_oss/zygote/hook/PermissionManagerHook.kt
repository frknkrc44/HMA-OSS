package org.frknkrc44.hma_oss.zygote.hook

import android.Manifest
import android.content.pm.PackageManager
import android.os.Binder
import android.os.Build
import android.util.ArrayMap
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstOrNullWithType
import org.frknkrc44.hma_oss.zygote.util.CollectionUtils.firstWithType
import org.frknkrc44.hma_oss.zygote.util.ManifestHidden
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.SystemConfigUtils.systemPermissions
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.dumpArgs
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.PERMISSION_MANAGER_SERVICE_CLASS

class PermissionManagerHook : PmsHookTargetBase() {
    override val TAG = "PermissionManagerHook"

    @Suppress("PrivatePropertyName")
    private val FULLER_PERMISSIONS =
        ArrayMap<String, String>().apply {
            this[Manifest.permission.ACCESS_COARSE_LOCATION] =
                Manifest.permission.ACCESS_FINE_LOCATION
            this[ManifestHidden.permission.INTERACT_ACROSS_USERS] =
                ManifestHidden.permission.INTERACT_ACROSS_USERS_FULL
        }

    override fun load() {
        hooker.apply {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                hookAfter(
                    PERMISSION_MANAGER_SERVICE_CLASS,
                    "checkPermission",
                ) { methodName, frame, returnValue ->
                    if (returnValue.result == PackageManager.PERMISSION_DENIED) return@hookAfter

                    applyPackageHiding(
                        methodName,
                        returnValue,
                        {
                            if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                                frame.getArgument(3) as? Int
                            } else {
                                Binder.getCallingUid()
                            }
                        },
                        {
                            val packageNameIndex = when (Build.VERSION.SDK_INT) {
                                Build.VERSION_CODES.Q, Build.VERSION_CODES.R -> 2
                                else -> 1
                            }

                            frame.getArgument(packageNameIndex) as? String
                        },
                        ::getPackagesForUidLocal,
                        PackageManager.PERMISSION_DENIED
                    )
                }
            }

            hookAfter(
                PERMISSION_MANAGER_SERVICE_CLASS,
                "checkUidPermission",
            ) { methodName, frame, returnValue ->
                if (returnValue.result == PackageManager.PERMISSION_DENIED) return@hookAfter

                val args = frame.dumpArgs()
                val permissionName = args.firstOrNullWithType<String>() ?: return@hookAfter
                val uid = args.firstWithType<Int>()

                applyPackageHidingLambda(
                    methodName,
                    returnValue,
                    {
                        if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q) {
                            args[4] as? Int
                        } else {
                            Binder.getCallingUid()
                        }
                    },
                    {
                        getPackagesForUidLocal(pms, uid).firstOrNull()
                    },
                    ::getPackagesForUidLocal,
                    {
                        returnSystemUidGrantedPermission(uid, permissionName)
                    },
                )
            }
        }
    }

    /**
     * This is a replica of https://android.googlesource.com/platform/frameworks/base/+/android-17.0.0_r1/services/permission/java/com/android/server/permission/access/permission/PermissionService.kt#627
     */
    private fun returnSystemUidGrantedPermission(uid: Int, permissionName: String): Int {
        val uidPermissions = systemPermissions[uid] ?: return PackageManager.PERMISSION_DENIED
        if (permissionName in uidPermissions) {
            return PackageManager.PERMISSION_GRANTED
        }

        val fullerPermissionName = FULLER_PERMISSIONS[permissionName]
        if (fullerPermissionName != null && fullerPermissionName in uidPermissions) {
            return PackageManager.PERMISSION_GRANTED
        }

        return PackageManager.PERMISSION_DENIED
    }
}
