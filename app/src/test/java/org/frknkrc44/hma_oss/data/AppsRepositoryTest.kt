package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.AppConfigEdits.materializeProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class AppsRepositoryTest {

    @Test
    fun `rows describe restriction state`() {
        val body = AppConfig(applyPresets = mutableSetOf("root_apps"))
        val config = JsonConfig(
            templates = mutableMapOf("Root" to JsonConfig.Template(false, setOf("x"))),
            profiles = mutableMapOf("Bank" to body),
            scope = mutableMapOf(
                "a" to AppConfig(
                    useWhitelist = true,
                    applyTemplates = mutableSetOf("Missing", "Root"),
                    extraAppList = mutableSetOf("s1", "s2"),
                    extraOppositeAppList = mutableSetOf("h1"),
                ),
                "b" to materializeProfile("Bank", body).apply { hideInstallationSource = true },
            ),
        )

        val rows = AppsRepository.buildRows(listOf("a", "b", "c"), config, { it.uppercase() }, { it == "c" })

        assertEquals(
            AppRowUi(
                packageName = "a", label = "A", isSystem = false, restricted = true, useWhitelist = true,
                profileName = null, profileOutOfSync = false, listNames = listOf("Root"),
                smartListNames = emptyList(), settingTemplateNames = emptyList(), settingsPresetNames = emptyList(),
                alsoHideCount = 1, alwaysShowCount = 2, extraSettingCount = 0,
            ),
            rows[0],
        )
        assertEquals("Bank", rows[1].profileName)
        assertEquals(true, rows[1].profileOutOfSync)
        assertEquals(listOf("root_apps"), rows[1].smartListNames)
        assertEquals(
            AppRowUi(
                packageName = "c", label = "C", isSystem = true, restricted = false, useWhitelist = false,
                profileName = null, profileOutOfSync = false, listNames = emptyList(),
                smartListNames = emptyList(), settingTemplateNames = emptyList(), settingsPresetNames = emptyList(),
                alsoHideCount = 0, alwaysShowCount = 0, extraSettingCount = 0,
            ),
            rows[2],
        )
    }
}
