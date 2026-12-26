package org.frknkrc44.hma_oss.zygote.hook

import android.appwidget.AppWidgetProviderInfo
import android.content.pm.ParceledListSlice
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ZygoteConstants.APP_WIDGET_SERVICE_IMPL_CLASS

class AWSImplHook : IFrameworkHook {
    override val TAG = "AWSImplHook"

    override fun load() {
        hooker.apply {
            hookAfter(
                APP_WIDGET_SERVICE_IMPL_CLASS,
                "getInstalledProvidersForProfile",
            ) { methodName, _, hookData ->
                val caller = getPackagesForUidLocal().firstOrNull {
                    service.isHookEnabled(it)
                } ?: return@hookAfter

                @Suppress("UNCHECKED_CAST")
                val result = hookData.result as? ParceledListSlice<AppWidgetProviderInfo> ?: return@hookAfter

                val out = result.list
                if (out.isEmpty()) return@hookAfter
                val filtered = out.filterNot { info ->
                    service.shouldHide(caller, info.provider.packageName)
                }

                val filteredEntryCount = out.size - filtered.size
                if (filteredEntryCount > 0) {
                    logD(TAG) {
                        "@$methodName: $filteredEntryCount entries filtered from $caller"
                    }
                    hookData.result = ParceledListSlice(filtered)
                    service.increasePMFilterCount(caller, filteredEntryCount)
                }
            }
        }
    }
}
