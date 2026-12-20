package org.frknkrc44.hma_oss.ui.redesign.settings

import icu.nullptr.hidemyapplist.common.JsonConfig

/** A module function that can be disabled ("disableHooks"). */
data class HookEntry(val value: String, val label: String)

/** Pure helpers of the Settings screen, kept free of Android types for unit tests. */
object SettingsLogic {
    const val LOGGING_LEVEL_DEBUG = "0"
    const val LOGGING_LEVEL_DEFAULT = "1"
    const val LOGGING_LEVEL_ERROR = "2"

    /** The "loggingLevel" value derived from the stored flags, as in the legacy screen. */
    fun loggingLevelOf(detailLog: Boolean, errorOnlyLog: Boolean) = when {
        detailLog -> LOGGING_LEVEL_DEBUG
        errorOnlyLog -> LOGGING_LEVEL_ERROR
        else -> LOGGING_LEVEL_DEFAULT
    }

    /** @return `detailLog` to `errorOnlyLog` for a "loggingLevel" value */
    fun logFlagsOf(level: String) = (level == LOGGING_LEVEL_DEBUG) to (level == LOGGING_LEVEL_ERROR)

    /**
     * Every disabled or loaded hook, sorted by class simple name and method, labelled
     * like the legacy multi-select list. Values are the serialized [JsonConfig.HookItem]s.
     */
    fun hookEntries(disabled: List<JsonConfig.HookItem>, loaded: List<JsonConfig.HookItem>): List<HookEntry> =
        (disabled + loaded)
            .distinctBy { it.toString() }
            .sortedBy { "${it.className.substringAfterLast('.')}##${it.methodName}" }
            .map { HookEntry(it.toString(), labelOf(it)) }

    fun labelOf(hook: JsonConfig.HookItem): String {
        val args = if (hook.argumentCount >= 0) "${hook.argumentCount} args" else "..."
        return "${hook.className.substringAfterLast('.')} -> ${hook.methodName}($args)"
    }

    /** Wallpaper overlay alpha (0x11..0xCC) as a percentage for display. */
    fun alphaPercent(alpha: Int) = Math.round(alpha * 100f / 0xFF)

    const val WALLPAPER_ALPHA_MIN = 0x11
    const val WALLPAPER_ALPHA_MAX = 0xCC
}
