package org.frknkrc44.hma_oss.ui.redesign.overrides

import android.content.Context
import android.view.inputmethod.InputMethodManager
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import icu.nullptr.hidemyapplist.service.ServiceClient

/** Built-in sets and setting names, behind an interface so ViewModels can be tested on the JVM. */
interface OverrideSource {
    /** Built-in set (settings preset) names in the module's order. */
    val builtInNames: List<String>

    /** Items of a built-in set; null when unknown. */
    fun builtInItems(name: String): List<ReplacementItem>?

    /**
     * Names of the settings stored in [database] on this device; empty when the protection
     * service is not running. Blocking IPC: call from a background dispatcher.
     */
    fun settingNames(database: String): List<String>
}

object DefaultOverrideSource : OverrideSource {
    override val builtInNames: List<String> get() = SettingsPresets.instance.presetNames.toList()

    override fun builtInItems(name: String): List<ReplacementItem>? =
        SettingsPresets.instance.getPresetByName(name)?.settingsKVPairs

    override fun settingNames(database: String): List<String> = runCatching {
        // The ServiceClient proxy returns defaults (possibly null) when the service is gone
        val names: Array<String>? = ServiceClient.listAllSettings(database)
        names?.filterNotNull()?.distinct()?.sorted()
    }.getOrNull().orEmpty()
}

/** An installed keyboard, for the "Default keyboard" quick add. */
data class KeyboardChoice(val label: String, val component: String)

/** Installed keyboards sorted by label; empty when the list can't be read. */
fun installedKeyboards(context: Context): List<KeyboardChoice> = runCatching {
    val imm = context.getSystemService(InputMethodManager::class.java)
    val pm = context.packageManager
    imm.inputMethodList.map { KeyboardChoice(it.loadLabel(pm).toString(), it.component.flattenToString()) }
}.getOrDefault(emptyList()).sortedBy { it.label.lowercase() }
