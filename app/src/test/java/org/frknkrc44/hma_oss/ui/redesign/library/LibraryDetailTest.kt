package org.frknkrc44.hma_oss.ui.redesign.library

import org.frknkrc44.hma_oss.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryDetailTest {

    @Test
    fun `library destinations with a name open in the pane`() {
        assertEquals(LibraryDetail.List("Banks", false), LibraryDetail.route(R.id.nav_list_detail, "Banks"))
        assertEquals(LibraryDetail.List("Allowed", true), LibraryDetail.route(R.id.nav_list_detail, "Allowed", isWhitelist = true))
        assertEquals(LibraryDetail.SmartList("root_apps"), LibraryDetail.route(R.id.nav_smart_list_detail, "root_apps"))
        assertEquals(LibraryDetail.Profile("Strict"), LibraryDetail.route(R.id.nav_profile_detail, "Strict"))
        assertEquals(LibraryDetail.OverrideSet("Common", false), LibraryDetail.route(R.id.nav_override_set_detail, "Common"))
        assertEquals(
            LibraryDetail.OverrideSet("hide_dev", true),
            LibraryDetail.route(R.id.nav_override_set_detail, "hide_dev", builtIn = true),
        )
    }

    @Test
    fun `new forms, per-app overrides and other destinations stay full screen`() {
        assertNull(LibraryDetail.route(R.id.nav_list_detail, null))
        assertNull(LibraryDetail.route(R.id.nav_profile_detail, null))
        assertNull(LibraryDetail.route(R.id.nav_override_set_detail, null))
        assertNull(LibraryDetail.route(R.id.nav_override_set_detail, "x", packageName = "com.example.bank"))
        assertNull(LibraryDetail.route(R.id.nav_app_detail, "Strict"))
        assertNull(LibraryDetail.route(R.id.nav_settings_v2, "Banks"))
    }

    @Test
    fun `pane selection survives saving`() {
        val all = listOf(
            LibraryDetail.List("Banks · 2", true),
            LibraryDetail.SmartList("root_apps"),
            LibraryDetail.Profile("Strict"),
            LibraryDetail.OverrideSet("hide_dev", true),
            LibraryDetail.OverrideSet("Common", false),
        )
        for (detail in all) {
            assertEquals(detail, LibraryDetail.decode(LibraryDetail.encode(detail)))
        }
        assertNull(LibraryDetail.decode(listOf("unknown", "x")))
        assertNull(LibraryDetail.decode(listOf("list")))
    }
}
