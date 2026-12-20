package org.frknkrc44.hma_oss.ui.util

import icu.nullptr.hidemyapplist.common.AppPresets
import icu.nullptr.hidemyapplist.common.SettingsPresets
import icu.nullptr.hidemyapplist.data.AppConstants
import org.frknkrc44.hma_oss.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetUtilsTest {

    @Test
    fun `every app preset has a label`() {
        assertEquals(AppPresets.instance.presetNames.toSet(), PresetUtils.presetMap.keys)
    }

    @Test
    fun `every settings preset has a label`() {
        assertEquals(SettingsPresets.instance.presetNames.toSet(), PresetUtils.settingsPresetMap.keys)
    }

    @Test
    fun `launcher components belong to the app package and are unique`() {
        assertEquals("org.frknkrc44.hma_oss", BuildConfig.APPLICATION_ID)

        val components = AppConstants.allAppIcons.map { it.second }
        assertEquals(AppConstants.COMPONENT_NAME_DEFAULT, components.first())
        assertEquals(components.size, components.toSet().size)
        assertTrue(components.all { it.startsWith("${BuildConfig.APPLICATION_ID}.") })
    }
}
