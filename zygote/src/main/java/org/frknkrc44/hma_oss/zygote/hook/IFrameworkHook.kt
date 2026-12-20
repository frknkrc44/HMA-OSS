package org.frknkrc44.hma_oss.zygote.hook

import android.os.Binder
import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.zygote.service.UserService
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI
import org.frknkrc44.hma_oss.zygote.util.PackageSettingsUtils.getPackagesForUid
import org.frknkrc44.hma_oss.zygote.util.ServiceUtils.binderLocalScope

interface IFrameworkHook {
    @Suppress("PropertyName")
    val TAG: String

    val service get() = UserService.service!!
    val hooker get() = service.hooker
    val dataHolder get() = service.dataHolder
    val pms get() = service.pms
    val pmn get() = service.pmn
    val config get() = service.getConfig()
    val systemApps get() = service.systemApps

    fun getEnabledSettingsPresets(caller: String) =
        config.scope[caller]?.applySettingsPresets.orEmpty()

    fun load()

    fun loadWithMessage() {
        logI(TAG) { "Load hook" }

        load()
    }

    fun getPackagesForUidLocal(callingUid: Int = Binder.getCallingUid()): Array<String> {
        if (callingUid == Constants.UID_SYSTEM) return arrayOf()

        return service.dataHolder.getOrPutUidPackageCache(callingUid) {
            binderLocalScope { getPackagesForUid(callingUid) }
        }
    }

    fun handleSettings(caller: String, replacementItem: ReplacementItem): ReplacementItem? = null
}
