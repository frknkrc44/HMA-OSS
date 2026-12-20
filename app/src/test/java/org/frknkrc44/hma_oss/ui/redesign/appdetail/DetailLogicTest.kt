package org.frknkrc44.hma_oss.ui.redesign.appdetail

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.EffectiveVisibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailLogicTest {

    private val options = listOf(
        ListOption("Allowed", isWhitelist = true, memberCount = 1),
        ListOption("Banks", isWhitelist = false, memberCount = 2),
        ListOption("Games", isWhitelist = false, memberCount = 3),
    )

    @Test
    fun `sheet lists compatible lists first and keeps incompatible ones with their state`() {
        val items = DetailLogic.listSheetItems(options, useWhitelist = false, applied = setOf("Games", "Allowed"))
        assertEquals(listOf("Banks", "Games", "Allowed"), items.map { it.name })
        assertEquals(listOf(true, true, false), items.map { it.compatible })
        assertEquals(listOf(false, true, true), items.map { it.checked })
    }

    @Test
    fun `sheet result keeps applied order, appends new lists and drops incompatible ones`() {
        val items = DetailLogic.listSheetItems(options, useWhitelist = false, applied = setOf("Games", "Allowed"))
        val result = DetailLogic.sheetResult(items, checked = setOf("Games", "Allowed", "Banks"), applied = listOf("Games", "Allowed"))
        assertEquals(listOf("Games", "Banks"), result)

        // An incompatible list can't be added
        val show = DetailLogic.listSheetItems(options, useWhitelist = true, applied = emptySet())
        assertEquals(listOf("Allowed"), DetailLogic.sheetResult(show, setOf("Allowed", "Banks"), emptyList()))
    }

    @Test
    fun `quick setup pre-checks root apps and xposed modules when available`() {
        assertEquals(listOf("root_apps", "xposed"), DetailLogic.quickSetupDefaults(listOf("xposed", "sus_apps", "root_apps")))
        assertEquals(listOf("xposed"), DetailLogic.quickSetupDefaults(listOf("xposed")))
        assertTrue(DetailLogic.needsQuickSetup(AppConfig()))
        assertFalse(DetailLogic.needsQuickSetup(AppConfig(applyPresets = mutableSetOf("xposed"))))
        assertFalse(DetailLogic.needsQuickSetup(AppConfig(profile = "Strict")))
        assertFalse(DetailLogic.needsQuickSetup(null))
    }

    @Test
    fun `mode change counts lists and extra lists like the repository`() {
        val templates = mapOf(
            "Banks" to JsonConfig.Template(false, setOf("a")),
            "Allowed" to JsonConfig.Template(true, setOf("b")),
        )
        val body = AppConfig(
            applyTemplates = mutableSetOf("Banks", "Gone"),
            extraAppList = mutableSetOf("x"),
            extraOppositeAppList = mutableSetOf("y", "z"),
        )
        val change = DetailLogic.modeChange(body, useWhitelist = true, templates)
        assertEquals(setOf("Banks", "Gone"), change.removedLists)
        assertEquals(1, change.alsoHideCount)
        assertEquals(2, change.alwaysShowCount)
        assertFalse(DetailLogic.modeChange(body, useWhitelist = false, templates).needsConfirmation)
    }

    @Test
    fun `zygote permissions map between names and values`() {
        val gids = mapOf("INET_GID" to 3003, "SDCARD_RW_GID" to 1015)
        assertEquals(setOf("INET_GID"), DetailLogic.zygoteChecked(gids, listOf(3003, 9999)))
        assertEquals(listOf(1015), DetailLogic.zygoteValues(gids, setOf("SDCARD_RW_GID")))
    }

    @Test
    fun `risky warning respects the bypass preference`() {
        assertTrue(DetailLogic.isRisky("com.google.android.gms", false, setOf("com.google.android.gms")))
        assertFalse(DetailLogic.isRisky("com.google.android.gms", true, setOf("com.google.android.gms")))
        assertFalse(DetailLogic.isRisky("p.bank", false, setOf("com.google.android.gms")))
    }

    @Test
    fun `preview groups hidden apps by reason in applied order and lists noteworthy visible apps`() {
        val config = JsonConfig(
            templates = mutableMapOf(
                "Second" to JsonConfig.Template(false, setOf("q.b")),
                "First" to JsonConfig.Template(false, setOf("q.a", "q.c")),
            ),
        )
        val app = AppConfig(
            applyTemplates = mutableSetOf("First", "Second"),
            applyPresets = mutableSetOf("root_apps"),
            extraAppList = mutableSetOf("q.manual"),
            extraOppositeAppList = mutableSetOf("q.c"),
        )
        val result = EffectiveVisibility.compute(
            caller = "p.bank",
            appConfig = app,
            config = config,
            presetMembers = mapOf("root_apps" to setOf("q.root")),
            isSystem = { false },
            candidates = listOf("q.b", "q.root", "q.c", "q.a", "q.manual", "q.other", "android"),
        )
        val grouped = PreviewGrouping.group(result, listOrder = listOf("First", "Second", "root_apps"))

        assertEquals(4, grouped.hiddenCount)
        assertEquals(
            listOf(
                PreviewGroup(PreviewGroupKind.AlsoHide, listOf("q.manual")),
                PreviewGroup(PreviewGroupKind.List("First"), listOf("q.a")),
                PreviewGroup(PreviewGroupKind.List("Second"), listOf("q.b")),
                PreviewGroup(PreviewGroupKind.SmartList("root_apps"), listOf("q.root")),
            ),
            grouped.hidden,
        )
        assertEquals(
            listOf(
                PreviewGroup(PreviewGroupKind.AlwaysShow, listOf("q.c")),
                PreviewGroup(PreviewGroupKind.Protected, listOf("android")),
            ),
            grouped.keptVisible,
        )
    }

    @Test
    fun `preview in show-only mode groups not allowed apps and system exclusions`() {
        val config = JsonConfig(templates = mutableMapOf("Allowed" to JsonConfig.Template(true, setOf("q.ok"))))
        val app = AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("Allowed"))
        val result = EffectiveVisibility.compute(
            caller = "p.game",
            appConfig = app,
            config = config,
            presetMembers = emptyMap(),
            isSystem = { it.startsWith("s.") },
            candidates = listOf("q.ok", "q.b", "q.a", "s.phone"),
        )
        val grouped = PreviewGrouping.group(result, sortKey = { it })
        assertEquals(listOf(PreviewGroup(PreviewGroupKind.NotAllowed, listOf("q.a", "q.b"))), grouped.hidden)
        assertEquals(
            listOf(
                PreviewGroup(PreviewGroupKind.AllowedByList("Allowed"), listOf("q.ok")),
                PreviewGroup(PreviewGroupKind.SystemApp, listOf("s.phone")),
            ),
            grouped.keptVisible,
        )
    }
}
