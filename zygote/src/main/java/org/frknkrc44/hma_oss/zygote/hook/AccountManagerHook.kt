package org.frknkrc44.hma_oss.zygote.hook

import android.accounts.AuthenticatorDescription
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.ACCOUNT_MANAGER_SERVICE_CLASS

class AccountManagerHook : IFrameworkHook {
    override val TAG = "AccountManagerHook"

    override fun load() {
        hooker.apply {
            hookAfter(
                ACCOUNT_MANAGER_SERVICE_CLASS,
                "getAuthenticatorTypes",
            ) { methodName, _, returnValue ->
                @Suppress("UNCHECKED_CAST")
                val result = returnValue.result as? Array<AuthenticatorDescription> ?: return@hookAfter
                val caller = getPackagesForUidLocal(pms).firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                val filtered = result.filterNot {
                    service.shouldHide(caller, it.packageName)
                }

                val filterCount = result.size - filtered.size
                if (filterCount > 0) {
                    logD(TAG) { "@$methodName: $filterCount entries hidden from $caller" }
                    returnValue.result = filtered.toTypedArray()
                    service.increasePMFilterCount(caller, filterCount)
                }
            }
        }
    }
}
