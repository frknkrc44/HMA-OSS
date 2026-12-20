package org.frknkrc44.hma_oss.ui.redesign.picker

import icu.nullptr.hidemyapplist.common.Constants
import org.frknkrc44.hma_oss.data.AppRowUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RiskyPickerHintTest {

    private fun row(packageName: String, restricted: Boolean = false) = AppRowUi(
        packageName = packageName,
        label = packageName,
        isSystem = false,
        restricted = restricted,
        useWhitelist = false,
        profileName = null,
        profileOutOfSync = false,
        listNames = emptyList(),
        smartListNames = emptyList(),
        settingTemplateNames = emptyList(),
        settingsPresetNames = emptyList(),
        alsoHideCount = 0,
        alwaysShowCount = 0,
        extraSettingCount = 0,
    )

    private val gms = Constants.GMS_PACKAGE_NAME

    @Test
    fun `risky rows get the hint, joined with an existing one`() {
        val base = AppPickerOptions(
            excludePackages = setOf("p.self"),
            hint = { row, selected -> if (selected && !row.restricted) "Will be restricted" else null },
            disabledReason = { if (it.packageName == "p.other") "Other mode" else null },
            confirmLabel = "Next",
            includeManagerApp = true,
        )
        val options = base.withRiskyHint("Risky", join = { a, b -> "$a | $b" }, isRisky = { it == gms })

        assertEquals("Risky", options.hint(row(gms), false))
        assertEquals("Will be restricted | Risky", options.hint(row(gms), true))
        assertEquals("Will be restricted", options.hint(row("p.bank"), true))
        assertNull(options.hint(row("p.bank"), false))
        assertEquals("Other mode", options.disabledReason(row("p.other")))
        assertEquals(setOf("p.self"), options.excludePackages)
        assertEquals("Next", options.confirmLabel)
        assertEquals(true, options.includeManagerApp)
    }
}
