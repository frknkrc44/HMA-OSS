package org.frknkrc44.hma_oss.regression

import icu.nullptr.hidemyapplist.common.JsonConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

/**
 * Configs as the current release (config version 95, before profiles) writes them: the
 * legacy encoder emits every field (`encodeDefaults = true`) in declaration order, without
 * `profiles` / `profile`. Kept pretty-printed for review; [compact] gives the on-disk form.
 */
object LegacyConfigFixtures {

    const val LEGACY_CONFIG_VERSION = 95

    /** Every legacy feature at once: both modes, lists, smart lists, overrides, defaults, hooks. */
    val FULL = """
        {
          "configVersion": 95,
          "detailLog": true,
          "errorOnlyLog": false,
          "maxLogSize": 1024,
          "forceMountData": false,
          "disableActivityLaunchProtection": true,
          "altAppDataIsolation": true,
          "altVoldAppDataIsolation": false,
          "skipSystemAppDataIsolation": true,
          "defaultConfig": {
            "useWhitelist": false,
            "excludeSystemApps": true,
            "hideInstallationSource": true,
            "hideSystemInstallationSource": false,
            "excludeTargetInstallationSource": false,
            "invertActivityLaunchProtection": false,
            "excludeVoldIsolation": false,
            "restrictedZygotePermissions": [],
            "applyTemplates": ["Root hide"],
            "applyPresets": ["root_apps"],
            "applySettingTemplates": [],
            "applySettingsPresets": [],
            "extraSettings": { "settingsList": [] },
            "extraAppList": [],
            "extraOppositeAppList": []
          },
          "ignoredPackagesForPresets": ["com.topjohnwu.magisk.stub", "io.github.vvb2060.keyattestation"],
          "templates": {
            "Root hide": { "isWhitelist": false, "appList": ["com.topjohnwu.magisk", "org.lsposed.manager", "me.weishu.kernelsu"] },
            "Bank ✓ allow": { "isWhitelist": true, "appList": ["com.google.android.gms", "com.android.vending"] }
          },
          "settingsTemplates": {
            "Dev off": {
              "settingsList": [
                { "name": "adb_enabled", "value": "0", "database": "global", "connectToHook": false },
                { "name": "development_settings_enabled", "value": null, "database": "global", "connectToHook": false }
              ]
            }
          },
          "disabledHooks": [
            { "className": "android.app.ApplicationPackageManager", "methodName": "getInstalledPackages", "argumentCount": 1 }
          ],
          "scope": {
            "com.bank.app": {
              "useWhitelist": false,
              "excludeSystemApps": true,
              "hideInstallationSource": true,
              "hideSystemInstallationSource": true,
              "excludeTargetInstallationSource": true,
              "invertActivityLaunchProtection": true,
              "excludeVoldIsolation": true,
              "restrictedZygotePermissions": [3003, 1015],
              "applyTemplates": ["Root hide"],
              "applyPresets": ["root_apps", "xposed"],
              "applySettingTemplates": ["Dev off"],
              "applySettingsPresets": ["dev_options"],
              "extraSettings": {
                "settingsList": [
                  { "name": "android_id", "value": null, "database": "secure", "connectToHook": true },
                  { "name": "mock_location", "value": "0", "database": "secure", "connectToHook": false }
                ]
              },
              "extraAppList": ["com.hidden.extra", "com.zzz.first"],
              "extraOppositeAppList": ["com.shown.extra"]
            },
            "com.game.app": {
              "useWhitelist": true,
              "excludeSystemApps": false,
              "hideInstallationSource": false,
              "hideSystemInstallationSource": false,
              "excludeTargetInstallationSource": false,
              "invertActivityLaunchProtection": false,
              "excludeVoldIsolation": false,
              "restrictedZygotePermissions": [],
              "applyTemplates": ["Bank ✓ allow"],
              "applyPresets": ["detector_apps"],
              "applySettingTemplates": [],
              "applySettingsPresets": [],
              "extraSettings": { "settingsList": [] },
              "extraAppList": ["com.visible.extra"],
              "extraOppositeAppList": ["com.also.hidden"]
            },
            "com.simple.app": {
              "useWhitelist": false,
              "excludeSystemApps": true,
              "hideInstallationSource": false,
              "hideSystemInstallationSource": false,
              "excludeTargetInstallationSource": false,
              "invertActivityLaunchProtection": false,
              "excludeVoldIsolation": false,
              "restrictedZygotePermissions": [],
              "applyTemplates": [],
              "applyPresets": [],
              "applySettingTemplates": [],
              "applySettingsPresets": [],
              "extraSettings": { "settingsList": [] },
              "extraAppList": [],
              "extraOppositeAppList": []
            }
          }
        }
    """.trimIndent()

    /** A single blacklist app with legacy defaults, nothing else configured. */
    val SINGLE_BLACKLIST_APP = """
        {
          "configVersion": 95,
          "detailLog": false,
          "errorOnlyLog": false,
          "maxLogSize": 512,
          "forceMountData": true,
          "disableActivityLaunchProtection": false,
          "altAppDataIsolation": false,
          "altVoldAppDataIsolation": false,
          "skipSystemAppDataIsolation": true,
          "defaultConfig": null,
          "ignoredPackagesForPresets": [],
          "templates": {},
          "settingsTemplates": {},
          "disabledHooks": [],
          "scope": {
            "com.only.app": {
              "useWhitelist": false,
              "excludeSystemApps": true,
              "hideInstallationSource": false,
              "hideSystemInstallationSource": false,
              "excludeTargetInstallationSource": false,
              "invertActivityLaunchProtection": false,
              "excludeVoldIsolation": false,
              "restrictedZygotePermissions": [],
              "applyTemplates": [],
              "applyPresets": ["root_apps"],
              "applySettingTemplates": [],
              "applySettingsPresets": [],
              "extraSettings": { "settingsList": [] },
              "extraAppList": [],
              "extraOppositeAppList": []
            }
          }
        }
    """.trimIndent()

    /**
     * States the legacy screens could save that the redesign never creates: an empty list,
     * an empty settings template and a dangling list reference.
     */
    val LEGACY_REMNANTS = """
        {
          "configVersion": 95,
          "detailLog": false,
          "errorOnlyLog": true,
          "maxLogSize": 256,
          "forceMountData": true,
          "disableActivityLaunchProtection": false,
          "altAppDataIsolation": false,
          "altVoldAppDataIsolation": true,
          "skipSystemAppDataIsolation": false,
          "defaultConfig": null,
          "ignoredPackagesForPresets": [],
          "templates": {
            "Empty": { "isWhitelist": false, "appList": [] },
            "Root hide": { "isWhitelist": false, "appList": ["com.topjohnwu.magisk"] }
          },
          "settingsTemplates": {
            "Nothing": { "settingsList": [] }
          },
          "disabledHooks": [],
          "scope": {
            "com.legacy.app": {
              "useWhitelist": false,
              "excludeSystemApps": true,
              "hideInstallationSource": false,
              "hideSystemInstallationSource": false,
              "excludeTargetInstallationSource": false,
              "invertActivityLaunchProtection": false,
              "excludeVoldIsolation": false,
              "restrictedZygotePermissions": [],
              "applyTemplates": ["Root hide", "Deleted list", "Empty"],
              "applyPresets": [],
              "applySettingTemplates": ["Nothing"],
              "applySettingsPresets": [],
              "extraSettings": { "settingsList": [] },
              "extraAppList": [],
              "extraOppositeAppList": []
            }
          }
        }
    """.trimIndent()

    /** A fresh install: everything default. */
    val EMPTY = """
        {
          "configVersion": 95,
          "detailLog": false,
          "errorOnlyLog": false,
          "maxLogSize": 512,
          "forceMountData": true,
          "disableActivityLaunchProtection": false,
          "altAppDataIsolation": false,
          "altVoldAppDataIsolation": false,
          "skipSystemAppDataIsolation": true,
          "defaultConfig": null,
          "ignoredPackagesForPresets": [],
          "templates": {},
          "settingsTemplates": {},
          "disabledHooks": [],
          "scope": {}
        }
    """.trimIndent()

    val ALL = mapOf(
        "full" to FULL,
        "single blacklist app" to SINGLE_BLACKLIST_APP,
        "legacy remnants" to LEGACY_REMNANTS,
        "empty" to EMPTY,
    )

    /** Fixtures without remnants; the service and backups would leave them unchanged. */
    val CLEAN = ALL - "legacy remnants"

    private val json = Json

    /** The on-disk (compact) form of a fixture. */
    fun compact(pretty: String): String = json.parseToJsonElement(pretty).toString()

    /** What `ConfigManager.init` holds after reading [legacyJson] from the service. */
    fun loadedByManager(legacyJson: String): JsonConfig =
        JsonConfig.parse(legacyJson).apply { configVersion = CommonBuildConfig.CONFIG_VERSION }

    /**
     * [currentJson] with what the upgrade is allowed to change removed: `configVersion`, an
     * empty root `profiles` map and `profile: null` on app configs. Fails when any of these
     * carries data, which would mean the upgrade invented profile state.
     */
    fun withoutUpgradeFields(currentJson: String): String {
        val root = json.parseToJsonElement(currentJson).jsonObject
        val stripped = root.filterKeys { it != "configVersion" }.toMutableMap()
        stripped.remove("profiles")?.let { require(it == JsonObject(emptyMap())) { "profiles must stay empty: $it" } }
        stripped["defaultConfig"]?.let { if (it != JsonNull) stripped["defaultConfig"] = withoutProfileLink(it) }
        stripped["scope"]?.let { scope ->
            stripped["scope"] = JsonObject(scope.jsonObject.mapValues { (_, app) -> withoutProfileLink(app) })
        }
        return JsonObject(stripped).toString()
    }

    /** [legacyJson] without `configVersion`, in compact form. */
    fun withoutVersion(legacyJson: String): String =
        JsonObject(json.parseToJsonElement(legacyJson).jsonObject.filterKeys { it != "configVersion" }).toString()

    private fun withoutProfileLink(app: JsonElement): JsonObject {
        val obj = app.jsonObject
        val link = obj["profile"]
        require(link == null || link == JsonNull) { "unexpected profile link: $link" }
        return JsonObject(obj.filterKeys { it != "profile" })
    }

    /** Reads `configVersion` of a serialized config. */
    fun versionOf(configJson: String): Int =
        (json.parseToJsonElement(configJson).jsonObject.getValue("configVersion") as JsonPrimitive).content.toInt()
}
