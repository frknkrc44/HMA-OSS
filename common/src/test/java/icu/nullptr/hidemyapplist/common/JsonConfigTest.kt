package icu.nullptr.hidemyapplist.common

import org.frknkrc44.hma_oss.common.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonConfigTest {

    @Test
    fun `parses scope entry and template`() {
        val json = """
            {
              "configVersion": ${BuildConfig.CONFIG_VERSION},
              "templates": {
                "banking": { "isWhitelist": false, "appList": ["com.example.root", "com.example.xposed"] }
              },
              "scope": {
                "com.example.target": {
                  "useWhitelist": true,
                  "excludeSystemApps": false,
                  "applyTemplates": ["banking"],
                  "extraAppList": ["com.example.extra"]
                }
              }
            }
        """.trimIndent()

        val config = JsonConfig.parse(json)

        assertEquals(BuildConfig.CONFIG_VERSION, config.configVersion)

        val template = config.templates.getValue("banking")
        assertFalse(template.isWhitelist)
        assertEquals(setOf("com.example.root", "com.example.xposed"), template.appList)

        val appConfig = config.scope.getValue("com.example.target")
        assertTrue(appConfig.useWhitelist)
        assertFalse(appConfig.excludeSystemApps)
        assertEquals(setOf("banking"), appConfig.applyTemplates)
        assertEquals(setOf("com.example.extra"), appConfig.extraAppList)
        assertTrue(appConfig.applyPresets.isEmpty())

        // Fields absent from the JSON fall back to their defaults
        assertEquals(512, config.maxLogSize)
        assertTrue(config.forceMountData)
        assertNull(config.defaultConfig)
    }

    @Test
    fun `default config round-trips through parse`() {
        val original = JsonConfig()
        val encoded = original.toString()
        val decoded = JsonConfig.parse(encoded)

        assertEquals(original, decoded)
        assertEquals(encoded, decoded.toString())
        assertEquals(BuildConfig.CONFIG_VERSION, decoded.configVersion)
    }

    @Test
    fun `populated config round-trips through parse`() {
        val original = JsonConfig(detailLog = true, maxLogSize = 256).apply {
            templates["t"] = JsonConfig.Template(isWhitelist = true, appList = setOf("com.example.a"))
            scope["com.example.target"] = JsonConfig.AppConfig(
                useWhitelist = true,
                applyTemplates = mutableSetOf("t"),
            )
            disabledHooks.add(JsonConfig.HookItem("android.Foo", "bar", 2))
        }

        val decoded = JsonConfig.parse(original.toString())

        assertEquals(original, decoded)
        assertEquals(original.toString(), decoded.toString())
    }

    @Test
    fun `v95 config without profiles parses with defaults`() {
        val json = """
            {
              "configVersion": 95,
              "defaultConfig": { "useWhitelist": true },
              "scope": {
                "com.example.target": { "useWhitelist": false, "applyTemplates": ["t"] }
              }
            }
        """.trimIndent()

        val config = JsonConfig.parse(json)

        assertEquals(95, config.configVersion)
        assertTrue(config.profiles.isEmpty())
        assertNull(config.scope.getValue("com.example.target").profile)
        assertNull(config.defaultConfig!!.profile)
    }

    @Test
    fun `profiles and linked scope entries round-trip`() {
        val body = JsonConfig.AppConfig(
            useWhitelist = true,
            applyPresets = mutableSetOf("root_apps"),
            extraAppList = mutableSetOf("com.example.extra"),
        )
        val original = JsonConfig().apply {
            profiles["Banking"] = body
            scope["com.example.bank"] = body.copy(profile = "Banking")
            defaultConfig = body.copy(profile = "Banking")
        }

        val encoded = original.toString()
        val decoded = JsonConfig.parse(encoded)

        assertEquals(original, decoded)
        assertEquals(encoded, decoded.toString())
        assertEquals("Banking", decoded.scope.getValue("com.example.bank").profile)
        assertEquals("Banking", decoded.defaultConfig!!.profile)
        assertNull(decoded.profiles.getValue("Banking").profile)
    }

    @Test
    fun `realistic config is idempotent and preserves existing fields`() {
        val json = """
            {
              "configVersion": 95,
              "detailLog": true,
              "errorOnlyLog": false,
              "maxLogSize": 256,
              "forceMountData": false,
              "disableActivityLaunchProtection": true,
              "altAppDataIsolation": true,
              "altVoldAppDataIsolation": true,
              "skipSystemAppDataIsolation": false,
              "defaultConfig": {
                "useWhitelist": false,
                "applyPresets": ["root_apps", "xposed"],
                "applySettingsPresets": ["dev_options"]
              },
              "ignoredPackagesForPresets": ["com.example.ignored"],
              "templates": {
                "blk": { "isWhitelist": false, "appList": ["com.example.root"] },
                "wht": { "isWhitelist": true, "appList": ["com.example.allowed"] }
              },
              "settingsTemplates": {
                "adb": { "settingsList": [ { "name": "adb_enabled", "value": "0" } ] }
              },
              "disabledHooks": [
                { "className": "android.Foo", "methodName": "bar", "argumentCount": 2 }
              ],
              "scope": {
                "com.example.black": {
                  "useWhitelist": false,
                  "hideInstallationSource": true,
                  "invertActivityLaunchProtection": true,
                  "restrictedZygotePermissions": [1, 3],
                  "applyTemplates": ["blk"],
                  "applySettingTemplates": ["adb"],
                  "extraSettings": { "settingsList": [ { "name": "x", "value": null, "database": "secure" } ] },
                  "extraAppList": ["com.example.hidden"],
                  "extraOppositeAppList": ["com.example.shown"]
                },
                "com.example.white": {
                  "useWhitelist": true,
                  "excludeSystemApps": false,
                  "excludeVoldIsolation": true,
                  "applyTemplates": ["wht"],
                  "extraAppList": ["com.example.visible"],
                  "extraOppositeAppList": ["com.example.alsohidden"]
                }
              }
            }
        """.trimIndent()

        val first = JsonConfig.parse(json)
        val encoded = first.toString()
        val second = JsonConfig.parse(encoded)

        assertEquals(first, second)
        assertEquals(encoded, second.toString())

        with(second) {
            assertEquals(95, configVersion)
            assertTrue(detailLog)
            assertFalse(errorOnlyLog)
            assertEquals(256, maxLogSize)
            assertFalse(forceMountData)
            assertTrue(disableActivityLaunchProtection)
            assertTrue(altAppDataIsolation)
            assertTrue(altVoldAppDataIsolation)
            assertFalse(skipSystemAppDataIsolation)
            assertEquals(setOf("com.example.ignored"), ignoredPackagesForPresets)
            assertEquals(setOf("root_apps", "xposed"), defaultConfig!!.applyPresets)
            assertEquals(setOf("dev_options"), defaultConfig!!.applySettingsPresets)
            assertEquals(setOf("com.example.root"), templates.getValue("blk").appList)
            assertTrue(templates.getValue("wht").isWhitelist)
            assertEquals("adb_enabled", settingsTemplates.getValue("adb").settingsList.single().name)
            assertEquals(listOf(JsonConfig.HookItem("android.Foo", "bar", 2)), disabledHooks)
            assertTrue(profiles.isEmpty())
        }

        with(second.scope.getValue("com.example.black")) {
            assertFalse(useWhitelist)
            assertTrue(hideInstallationSource)
            assertTrue(invertActivityLaunchProtection)
            assertEquals(listOf(1, 3), restrictedZygotePermissions)
            assertEquals(setOf("blk"), applyTemplates)
            assertEquals(setOf("adb"), applySettingTemplates)
            val extra = extraSettings.settingsList.single()
            assertEquals("x", extra.name)
            assertNull(extra.value)
            assertEquals("secure", extra.database)
            assertEquals(setOf("com.example.hidden"), extraAppList)
            assertEquals(setOf("com.example.shown"), extraOppositeAppList)
            assertNull(profile)
        }

        with(second.scope.getValue("com.example.white")) {
            assertTrue(useWhitelist)
            assertFalse(excludeSystemApps)
            assertTrue(excludeVoldIsolation)
            assertEquals(setOf("wht"), applyTemplates)
            assertEquals(setOf("com.example.visible"), extraAppList)
            assertEquals(setOf("com.example.alsohidden"), extraOppositeAppList)
            assertNull(profile)
        }
    }

    @Test
    fun `unknown keys are ignored`() {
        val json = """
            {
              "someFutureFlag": true,
              "nested": { "anything": [1, 2, 3] },
              "scope": {
                "com.example.target": { "useWhitelist": true, "removedOption": "x" }
              }
            }
        """.trimIndent()

        val config = JsonConfig.parse(json)

        assertTrue(config.scope.getValue("com.example.target").useWhitelist)
        assertEquals(JsonConfig().copy(scope = config.scope), config)
    }
}
