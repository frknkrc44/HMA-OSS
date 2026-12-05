package org.frknkrc44.hma_oss.zygote.hook

import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.frknkrc44.hma_oss.zygote.service.UserService
import org.frknkrc44.hma_oss.zygote.util.Logcat.logI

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

    fun handleSettings(caller: String, replacementItem: ReplacementItem): ReplacementItem? = null
}
