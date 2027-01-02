package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import com.v7878.unsafe.invoke.EmulatedStackFrame
import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.zygote.service.HookData
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS
import java.util.concurrent.atomic.AtomicReference

class DeviceIdleControllerHook : IFrameworkHook {
    override val TAG = "DeviceIdleControllerHook"

    private val lastDICApp: AtomicReference<Int> = AtomicReference(null)

    override fun load() {
        hooker.apply {
            hookAfter(
                DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS,
                "getAppIdWhitelist",
                hook = ::getAppIdWhitelistFilter,
            )

            hookAfter(
                DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS,
                "getAppIdWhitelistExceptIdle",
                hook = ::getAppIdWhitelistFilter,
            )

            hookAfter(
                DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS,
                "getAppIdUserWhitelist",
                hook = ::getAppIdWhitelistFilter,
            )

            hookAfter(
                DEVICE_IDLE_CONTROLLER_BINDER_SERVICE_CLASS,
                "getAppIdTempWhitelist",
                hook = ::getAppIdWhitelistFilter,
            )
        }
    }

    @Suppress("UNUSED_PARAMETER")
    private fun getAppIdWhitelistFilter(
        methodName: String,
        frame: EmulatedStackFrame,
        hookData: HookData,
    ) {
        val callingUid = Binder.getCallingUid()
        if (callingUid == Constants.UID_SYSTEM) return

        logD(TAG) { "@$methodName: query received from $callingUid" }

        val result = hookData.result as? IntArray ?: return
        val hidden = mutableListOf<Int>()

        for (uid in result) {
            val queries = getPackagesForUidLocal(uid)

            if (dataHolder.shouldHideFromUidMultiple(callingUid, *queries)) {
                hidden.add(uid)
                continue
            }

            val caller = getPackagesForUidLocal(callingUid).firstOrNull {
                service.shouldHideMultiple(it, *queries)
            }

            if (caller != null) {
                hidden.add(uid)
                dataHolder.putShouldHideUidCache(callingUid, caller, queries.first())
            }
        }

        if (hidden.isNotEmpty()) {
            logD(TAG) { "@$methodName: ${hidden.size} entries hidden from $callingUid" }
            val last = lastDICApp.getAndSet(callingUid)
            if (last != callingUid) logI(TAG) { "@$methodName: query from $callingUid" }
            hookData.result = result.filterNot { it in hidden }.toIntArray()
            service.increasePMFilterCount(callingUid, hidden.size)
        }
    }
}
