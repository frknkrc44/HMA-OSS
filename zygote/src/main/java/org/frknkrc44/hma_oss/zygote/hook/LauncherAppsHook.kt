package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.Utils.generateRandomString
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.setArgument
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.LAUNCHER_APPS_IMPL_CLASS
import java.security.SecureRandom

class LauncherAppsHook : IFrameworkHook {
    override val TAG = "LauncherAppsHook"

    override fun load() {
        hooker.apply {
            hookBefore(
                LAUNCHER_APPS_IMPL_CLASS,
                "getAppMarketActivityIntent",
                3,
            ) { methodName, frame, _ ->
                val callingUid = Binder.getCallingUid()
                if (callingUid == Constants.UID_SYSTEM) return@hookBefore

                logD(TAG) { "@$methodName: query received from $callingUid" }

                val targetApp = frame.getArgument(2) as? String ?: return@hookBefore

                if (dataHolder.shouldHideFromUid(callingUid, targetApp)) {
                    frame.setArgument(2, randomPackage)
                    service.increasePMFilterCount(callingUid)
                    return@hookBefore
                }

                val caller = getPackagesForUidLocal(callingUid).firstOrNull {
                    service.shouldHide(it, targetApp)
                }

                if (caller != null) {
                    frame.setArgument(2, randomPackage)
                    service.increasePMFilterCount(caller)
                    dataHolder.putShouldHideUidCache(callingUid, caller, targetApp)
                }
            }
        }
    }

    private val randomPackage by lazy {
        val random = SecureRandom()
        val allowedChars = ('a'..'z').toList()

        fun generate() = generateRandomString(
            random.nextInt(6) + 2,
            allowedChars
        )

        "${generate()}.${generate()}.${generate()}.${generate()}.${generate()}.${generate()}"
    }
}
