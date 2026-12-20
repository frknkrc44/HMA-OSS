package org.frknkrc44.hma_oss.ui.redesign.settings

import icu.nullptr.hidemyapplist.common.JsonConfig.HookItem
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsLogicTest {

    @Test
    fun `logging level maps to and from the stored flags`() {
        assertEquals("0", SettingsLogic.loggingLevelOf(detailLog = true, errorOnlyLog = true))
        assertEquals("2", SettingsLogic.loggingLevelOf(detailLog = false, errorOnlyLog = true))
        assertEquals("1", SettingsLogic.loggingLevelOf(detailLog = false, errorOnlyLog = false))

        assertEquals(true to false, SettingsLogic.logFlagsOf("0"))
        assertEquals(false to false, SettingsLogic.logFlagsOf("1"))
        assertEquals(false to true, SettingsLogic.logFlagsOf("2"))
    }

    @Test
    fun `hook entries merge disabled and loaded hooks sorted by class and method`() {
        val disabled = HookItem("a.b.PmsHook", "getInstalledPackages", 2)
        val loaded = listOf(
            HookItem("x.ActivityHook", "startActivity", -1),
            HookItem("a.b.PmsHook", "getInstalledPackages", 2),
        )

        val entries = SettingsLogic.hookEntries(listOf(disabled), loaded)

        assertEquals(
            listOf("ActivityHook -> startActivity(...)", "PmsHook -> getInstalledPackages(2 args)"),
            entries.map { it.label },
        )
        assertEquals(HookItem.parse(entries[1].value), disabled)
    }
}
