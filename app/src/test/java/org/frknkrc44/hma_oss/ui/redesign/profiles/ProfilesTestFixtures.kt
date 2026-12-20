package org.frknkrc44.hma_oss.ui.redesign.profiles

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.AppRowUi

internal const val HIDE_ROOT = "Root apps"
internal const val OTHER_LIST = "Other list"
internal const val BANKING = "Banking"
internal const val GAMES = "Games"
internal const val LINKED = "com.example.linked"
internal const val DRIFTED = "com.example.drifted"
internal const val SAME_AS_BANKING = "com.example.same"
internal const val OTHER = "com.example.other"

/**
 * Banking (hide, Root apps) is used by [LINKED] (in sync), [DRIFTED] (out of sync) and the
 * defaults; [SAME_AS_BANKING] has the same setup without the link; Games is unused.
 */
internal fun profilesFixture() = JsonConfig(
    templates = mutableMapOf(
        HIDE_ROOT to JsonConfig.Template(false, setOf("com.magisk")),
        OTHER_LIST to JsonConfig.Template(false, setOf("com.other")),
    ),
    profiles = mutableMapOf(
        BANKING to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
        GAMES to AppConfig(useWhitelist = true),
    ),
    scope = mutableMapOf(
        LINKED to AppConfig(profile = BANKING, applyTemplates = mutableSetOf(HIDE_ROOT)),
        DRIFTED to AppConfig(profile = BANKING, applyTemplates = mutableSetOf(HIDE_ROOT), hideInstallationSource = true),
        SAME_AS_BANKING to AppConfig(applyTemplates = mutableSetOf(HIDE_ROOT)),
        OTHER to AppConfig(applyTemplates = mutableSetOf(OTHER_LIST)),
    ),
    defaultConfig = AppConfig(profile = BANKING, applyTemplates = mutableSetOf(HIDE_ROOT)),
)

internal fun row(packageName: String, label: String, restricted: Boolean = true, profileName: String? = null) = AppRowUi(
    packageName = packageName,
    label = label,
    isSystem = false,
    restricted = restricted,
    useWhitelist = false,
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

internal fun installedRows() = listOf(
    row(LINKED, "Linked", profileName = BANKING),
    row(DRIFTED, "Drifted", profileName = BANKING),
    row(SAME_AS_BANKING, "Same"),
    row(OTHER, "Other"),
    row("com.fresh", "Fresh", restricted = false),
)
