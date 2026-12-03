package org.frknkrc44.hma_oss.zygote.hook

import android.content.SyncAdapterType
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.callMethod
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.SYNC_MANAGER_CLASS

class SyncManagerHook : IFrameworkHook {
    override val TAG = "SyncManagerHook"

    override fun load() {
        hooker.apply {
            hookAfter(
                SYNC_MANAGER_CLASS,
                "getSyncAdapterTypes",
            ) { methodName, _, returnValue ->
                val caller = getPackagesForUidLocal(pms).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                @Suppress("UNCHECKED_CAST")
                val result = returnValue.result as? Array<SyncAdapterType> ?: return@hookAfter

                val filtered = result.filterNot {
                    val packageName = callMethod(it, "getPackageName") as? String
                    service.shouldHide(caller, packageName)
                }

                val filterCount = result.size - filtered.size
                if (filterCount > 0) {
                    returnValue.result = filtered.toTypedArray()
                    logD(TAG) { "@$methodName: $filterCount entries hidden from $caller" }
                    service.increasePMFilterCount(caller, filterCount)
                }
            }
        }
    }
}
