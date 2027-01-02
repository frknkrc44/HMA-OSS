package org.frknkrc44.hma_oss.zygote.hook

import android.os.Build
import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.resolvePackageNames
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument

class PmsHookPMN : IFrameworkHook {
    override val TAG = "PmnHook"

    override fun load() {
        if (pmn == null) return

        hooker.apply {
            hookAfter(
                pmn!!.javaClass.name,
                "getNamesForUids",
            ) { methodName, frame, hookData ->
                val callers = getPackagesForUidLocal()
                if (callers.isEmpty()) return@hookAfter

                val uids = frame.getArgument(1) as? IntArray ?: return@hookAfter

                @Suppress("UNCHECKED_CAST")
                val names = hookData.result as? Array<String?> ?: return@hookAfter

                logD(TAG) {
                    "@$methodName: ${callers.contentToString()} requested info, " +
                            "uids: ${uids.contentToString()}, " +
                            "names: ${names.contentToString()}"
                }

                val applyNull = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

                var filteredEntryCount = 0
                for (i in uids.indices) {
                    val name = names[i]?.takeIf { it.isNotEmpty() } ?: continue
                    val queries = if (name.startsWith("shared:")) {
                        resolvePackageNames(name.removePrefix("shared:")).toTypedArray()
                    } else arrayOf(name)
                    if (callers.any { service.shouldHideMultiple(it, *queries) }) {
                        names[i] = if (applyNull) null else ""
                        filteredEntryCount++
                    }
                }

                if (filteredEntryCount > 0) {
                    logD(TAG) {
                        "@$methodName: $filteredEntryCount entries filtered " +
                            "from ${callers.contentToString()}"
                    }

                    service.increasePMFilterCount(callers.first(), filteredEntryCount)
                }
            }
        }
    }
}
