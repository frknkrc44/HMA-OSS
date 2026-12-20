package icu.nullptr.hidemyapplist.common

import icu.nullptr.hidemyapplist.common.Utils.cleanRemnantsFromConfig
import icu.nullptr.hidemyapplist.common.app_presets.RootAppsPreset
import icu.nullptr.hidemyapplist.common.settings_presets.DeveloperOptionsPreset
import icu.nullptr.hidemyapplist.common.settings_presets.ReplacementItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanRemnantsFromConfigTest {

    @Test
    fun `removes empty templates and dangling references`() {
        val config = JsonConfig().apply {
            templates["kept"] = JsonConfig.Template(isWhitelist = false, appList = setOf("com.example.a"))
            templates["empty"] = JsonConfig.Template(isWhitelist = false, appList = emptySet())
            settingsTemplates["keptSettings"] = JsonConfig.SettingsTemplate(
                mutableSetOf(ReplacementItem(name = "adb_enabled", value = "0")),
            )
            settingsTemplates["emptySettings"] = JsonConfig.SettingsTemplate()
            scope["com.example.target"] = JsonConfig.AppConfig(
                applyTemplates = mutableSetOf("kept", "empty", "missing"),
                applyPresets = mutableSetOf(RootAppsPreset.NAME, "missing_preset"),
                applySettingTemplates = mutableSetOf("keptSettings", "emptySettings", "missing"),
                applySettingsPresets = mutableSetOf(DeveloperOptionsPreset.NAME, "missing_preset"),
            )
        }

        config.cleanRemnantsFromConfig()

        assertEquals(setOf("kept"), config.templates.keys)
        assertEquals(setOf("keptSettings"), config.settingsTemplates.keys)

        val app = config.scope.getValue("com.example.target")
        assertEquals(setOf("kept"), app.applyTemplates)
        assertEquals(setOf(RootAppsPreset.NAME), app.applyPresets)
        assertEquals(setOf("keptSettings"), app.applySettingTemplates)
        assertEquals(setOf(DeveloperOptionsPreset.NAME), app.applySettingsPresets)
    }

    @Test
    fun `cleans profile bodies and default config references`() {
        val config = JsonConfig().apply {
            templates["kept"] = JsonConfig.Template(isWhitelist = false, appList = setOf("com.example.a"))
            profiles["Banking"] = JsonConfig.AppConfig(
                applyTemplates = mutableSetOf("kept", "missing"),
                applyPresets = mutableSetOf(RootAppsPreset.NAME, "missing_preset"),
                applySettingTemplates = mutableSetOf("missing"),
                applySettingsPresets = mutableSetOf(DeveloperOptionsPreset.NAME, "missing_preset"),
            )
            profiles["Empty"] = JsonConfig.AppConfig()
            defaultConfig = JsonConfig.AppConfig(
                applyTemplates = mutableSetOf("kept", "missing"),
                applyPresets = mutableSetOf("missing_preset"),
            )
        }

        config.cleanRemnantsFromConfig()

        assertEquals(setOf("Banking", "Empty"), config.profiles.keys)
        val body = config.profiles.getValue("Banking")
        assertEquals(setOf("kept"), body.applyTemplates)
        assertEquals(setOf(RootAppsPreset.NAME), body.applyPresets)
        assertTrue(body.applySettingTemplates.isEmpty())
        assertEquals(setOf(DeveloperOptionsPreset.NAME), body.applySettingsPresets)
        assertEquals(JsonConfig.AppConfig(), config.profiles.getValue("Empty"))

        val default = config.defaultConfig!!
        assertEquals(setOf("kept"), default.applyTemplates)
        assertTrue(default.applyPresets.isEmpty())
    }

    @Test
    fun `unlinks references to missing profiles`() {
        val config = JsonConfig().apply {
            profiles["Banking"] = JsonConfig.AppConfig(profile = "Banking")
            profiles["Games"] = JsonConfig.AppConfig(profile = "Missing")
            scope["com.example.linked"] = JsonConfig.AppConfig(profile = "Banking")
            scope["com.example.dangling"] = JsonConfig.AppConfig(useWhitelist = true, profile = "Missing")
            scope["com.example.plain"] = JsonConfig.AppConfig()
            defaultConfig = JsonConfig.AppConfig(profile = "Missing")
        }

        config.cleanRemnantsFromConfig()

        assertEquals("Banking", config.scope.getValue("com.example.linked").profile)
        val dangling = config.scope.getValue("com.example.dangling")
        assertNull(dangling.profile)
        assertTrue(dangling.useWhitelist)
        assertNull(config.scope.getValue("com.example.plain").profile)
        assertNull(config.defaultConfig!!.profile)
        assertNull(config.profiles.getValue("Banking").profile)
        assertNull(config.profiles.getValue("Games").profile)
    }

    @Test
    fun `keeps default config linked to an existing profile`() {
        val config = JsonConfig().apply {
            profiles["Banking"] = JsonConfig.AppConfig()
            defaultConfig = JsonConfig.AppConfig(profile = "Banking")
        }

        config.cleanRemnantsFromConfig()

        assertEquals("Banking", config.defaultConfig!!.profile)
    }
}
