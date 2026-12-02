package org.frknkrc44.hma_oss.zygote.hook

import org.frknkrc44.hma_oss.zygote.util.Logcat.logD
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.getPackagesForUidLocal
import org.frknkrc44.hma_oss.zygote.util.ZLUtils.getArgument

class PmsHookPMN : IFrameworkHook {
    override val TAG = "PmnHook"

    override fun load() {
        if (pmn == null) return

        hooker.apply {
            hookAfter(
                pmn!!.javaClass.name,
                "getNamesForUids",
            ) { methodName, frame, returnValue ->
                val callers = getPackagesForUidLocal(pms)
                if (callers.isEmpty()) return@hookAfter

                val uids = frame.getArgument(1) as? IntArray ?: return@hookAfter

                @Suppress("UNCHECKED_CAST")
                val names = returnValue.result as? Array<String?> ?: return@hookAfter

                logD(TAG) {
                    "@$methodName: ${callers.contentToString()} requested info, " +
                            "uids: ${uids.contentToString()}, " +
                            "names: ${names.contentToString()}"
                }

                var filteredEntryCount = 0
                for (i in uids.indices) {
                    val name = names[i]?.takeIf { it.isNotEmpty() } ?: continue
                    val pkg = if (name.startsWith("shared:")) name.removePrefix("shared:") else name
                    if (callers.any { service.shouldHide(it, pkg) }) {
                        names[i] = ""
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
