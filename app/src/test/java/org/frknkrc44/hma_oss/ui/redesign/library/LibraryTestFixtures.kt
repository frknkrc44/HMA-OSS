package org.frknkrc44.hma_oss.ui.redesign.library

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import org.frknkrc44.hma_oss.data.AppRowUi
import org.frknkrc44.hma_oss.data.ConfigRepository
import org.frknkrc44.hma_oss.data.FakeConfigStore

internal const val HIDE_ROOT = "Root apps"
internal const val ALLOW_BANK = "Bank helpers"
internal const val APP_B = "com.example.blacklisted"
internal const val APP_W = "com.example.whitelisted"
internal const val LINKED = "com.example.linked"
internal const val PROFILE = "Banking"

internal fun libraryFixture() = JsonConfig(
    templates = mutableMapOf(
        HIDE_ROOT to JsonConfig.Template(false, setOf("com.magisk", "com.lsposed", "com.gone")),
        ALLOW_BANK to JsonConfig.Template(true, setOf("com.bank.helper")),
    ),
    profiles = mutableMapOf(PROFILE to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT))),
    scope = mutableMapOf(
        APP_B to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
        APP_W to AppConfig(useWhitelist = true, applyTemplates = mutableSetOf(ALLOW_BANK)),
        LINKED to AppConfig(profile = PROFILE, applyTemplates = mutableSetOf(HIDE_ROOT)),
    ),
    defaultConfig = AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
    ignoredPackagesForPresets = mutableSetOf("com.ksu"),
)

internal fun repository(config: JsonConfig = libraryFixture()) = ConfigRepository(FakeConfigStore(config))

internal fun appRow(
    packageName: String,
    label: String,
    restricted: Boolean = false,
    useWhitelist: Boolean = false,
    profileName: String? = null,
) = AppRowUi(
    packageName = packageName,
    label = label,
    isSystem = false,
    restricted = restricted,
    useWhitelist = useWhitelist,
    profileName = profileName,
    profileOutOfSync = false,
    listNames = emptyList(),
    smartListNames = emptyList(),
    settingTemplateNames = emptyList(),
    settingsPresetNames = emptyList(),
    alsoHideCount = 0,
    alwaysShowCount = 0,
    extraSettingCount = 0,
)

/** Installed apps of the fixture; "com.gone" is not installed. */
internal fun installedRows() = listOf(
    appRow("com.magisk", "Magisk"),
    appRow("com.lsposed", "LSPosed"),
    appRow("com.bank.helper", "Bank helper"),
    appRow("com.ksu", "KernelSU"),
    appRow(APP_B, "Blacklisted", restricted = true),
    appRow(APP_W, "Whitelisted", restricted = true, useWhitelist = true),
    appRow(LINKED, "Linked", restricted = true, profileName = PROFILE),
    appRow("com.example.fresh", "Fresh"),
)

internal class FakeSmartListSource : SmartListSource {
    override val names = listOf("root_apps", "xposed_modules")
    override val availability = MutableStateFlow(DetectionAvailability.Up)
    val detected = mutableMapOf(
        "root_apps" to listOf("com.magisk", "com.ksu", "com.gone"),
        "xposed_modules" to listOf("com.lsposed"),
    )
    var refreshes = 0
    var queries = 0

    override fun members(name: String): List<String>? {
        queries++
        return if (availability.value == DetectionAvailability.Up) detected[name].orEmpty() else null
    }

    override fun refreshDetection() {
        refreshes++
    }
}
