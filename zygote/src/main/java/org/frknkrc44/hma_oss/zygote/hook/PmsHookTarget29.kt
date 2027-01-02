package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import org.frknkrc44.hma_oss.zygote.util.CrossUserUtils.enforceCrossUserPermissionNoThrow
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPackageName
import org.frknkrc44.hma_oss.zygote.util.UserManagerUtils.isUserExists
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getObjectField
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.thisObject
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ENFORCE_CROSS_USER_MSG_GPU

class PmsHookTarget29 : PmsHookTarget29N30() {
    override val TAG = "PmsHookTarget29"

    override fun load() {
        super.load()

        hooker.apply {
            hookBefore(
                pms::class.java.name,
                "filterAppAccessLPr",
                argumentCount = 5,
            ) { methodName, frame, hookData ->
                applyPackageHiding(
                    methodName,
                    hookData,
                    { frame.getArgument(2) as? Int },
                    { getPackageName(frame.getArgument(1)) },
                    ::getPackagesForUidLocal,
                    true,
                )
            }

            hookBefore(
                pms::class.java.name,
                "getPackageUid",
            ) { methodName, frame, hookData ->
                val userId = frame.getArgument(3) as? Int ?: 0
                if (!isUserExists(userId)) {
                    hookData.result = -1
                    return@hookBefore
                }
                val flags = frame.getArgument(2) as? Int ?: 0
                val valid = enforceCrossUserPermissionNoThrow(
                    getObjectField(frame.thisObject, "mPermissionManager")!!,
                    userId, ENFORCE_CROSS_USER_MSG_GPU, hookData,
                    (flags.toLong() and 0x400000L) != 0L,
                    false,
                )
                if (!valid) {
                    return@hookBefore
                }

                applyPackageHiding(
                    methodName,
                    hookData,
                    { Binder.getCallingUid() },
                    { frame.getArgument(1) as? String },
                    ::getPackagesForUidLocal,
                    -1,
                )
            }
        }
    }
}
