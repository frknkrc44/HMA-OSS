package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.Constants
import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.frknkrc44.hma_oss.data.EffectiveVisibility.Reason
import org.junit.Assert.assertEquals
import org.junit.Test
import org.frknkrc44.hma_oss.common.BuildConfig as CommonBuildConfig

class EffectiveVisibilityTest {

    private val config = JsonConfig(
        templates = mutableMapOf(
            "Blocked" to JsonConfig.Template(false, setOf("in.list", "in.both", "gms.app", "extra.hide")),
            "Allowed" to JsonConfig.Template(true, setOf("in.list", "in.both")),
        ),
        ignoredPackagesForPresets = mutableSetOf("ignored.preset"),
    )
    private val presets = mapOf(
        "root_apps" to setOf("in.preset", "in.both", "ignored.preset", "gms.app", "system.app"),
    )
    private val systemApps = setOf("system.app", "system.other")

    private fun classify(
        app: AppConfig,
        query: String,
        caller: String = CALLER,
        gms: Set<String> = emptySet(),
    ) = EffectiveVisibility.classify(caller, query, app, config, presets, { it in systemApps }, { it in gms })

    private fun assertEntry(hidden: Boolean, reason: Reason, entry: EffectiveVisibility.Entry) {
        assertEquals(reason, entry.reason)
        assertEquals(hidden, entry.hidden)
    }

    private val blacklist = AppConfig(
        applyTemplates = mutableSetOf("Missing", "Blocked"),
        applyPresets = mutableSetOf("root_apps"),
        extraAppList = mutableSetOf("extra.hide", "in.preset.extra"),
        extraOppositeAppList = mutableSetOf("extra.show", "in.list"),
    )

    private val whitelist = AppConfig(
        useWhitelist = true,
        applyTemplates = mutableSetOf("Allowed"),
        applyPresets = mutableSetOf("root_apps"),
        extraAppList = mutableSetOf("extra.show"),
        extraOppositeAppList = mutableSetOf("extra.hide", "in.list"),
    )

    @Test
    fun `service special cases win`() {
        assertEntry(false, Reason.ManagerApp, classify(blacklist, "extra.hide", caller = CommonBuildConfig.APP_PACKAGE_NAME))
        assertEntry(false, Reason.Protected, classify(blacklist, "extra.hide", caller = "android"))
        assertEntry(false, Reason.Protected, classify(whitelist, "com.android.providers.settings"))
        assertEntry(false, Reason.Self, classify(whitelist, CALLER))
    }

    @Test
    fun `blacklist precedence`() {
        assertEntry(true, Reason.Extra, classify(blacklist, "extra.hide"))
        // extraOppositeAppList beats a list containing the package
        assertEntry(false, Reason.Extra, classify(blacklist, "in.list"))
        assertEntry(false, Reason.Extra, classify(blacklist, "extra.show"))
        // the first existing list wins over smart lists
        assertEntry(true, Reason.List("Blocked"), classify(blacklist, "in.both"))
        assertEntry(true, Reason.SmartList("root_apps"), classify(blacklist, "in.preset"))
        assertEntry(false, Reason.ModeDefault, classify(blacklist, "ignored.preset"))
        // system apps are only excluded in show-only mode
        assertEntry(true, Reason.SmartList("root_apps"), classify(blacklist, "system.app"))
        assertEntry(false, Reason.ModeDefault, classify(blacklist, "system.other"))
        assertEntry(false, Reason.ModeDefault, classify(blacklist, "anything"))
    }

    @Test
    fun `whitelist precedence`() {
        assertEntry(false, Reason.Extra, classify(whitelist, "extra.show"))
        assertEntry(true, Reason.Extra, classify(whitelist, "extra.hide"))
        assertEntry(true, Reason.Extra, classify(whitelist, "in.list"))
        // allow lists win over smart lists
        assertEntry(false, Reason.List("Allowed"), classify(whitelist, "in.both"))
        // smart lists hide in both modes, even system apps
        assertEntry(true, Reason.SmartList("root_apps"), classify(whitelist, "in.preset"))
        assertEntry(true, Reason.SmartList("root_apps"), classify(whitelist, "system.app"))
        assertEntry(false, Reason.SystemApp, classify(whitelist, "system.other"))
        assertEntry(true, Reason.ModeDefault, classify(whitelist, "ignored.preset"))
        assertEntry(true, Reason.ModeDefault, classify(whitelist, "anything"))
    }

    @Test
    fun `whitelist without excludeSystemApps hides system apps`() {
        val app = whitelist.copy(excludeSystemApps = false)

        assertEntry(true, Reason.ModeDefault, classify(app, "system.other"))
    }

    @Test
    fun `GMS connected packages stay visible to risky callers`() {
        val gms = setOf("gms.app")
        val presetOnly = blacklist.copy(applyTemplates = mutableSetOf())

        assertEntry(
            false,
            Reason.GmsConnection(Reason.List("Blocked")),
            classify(blacklist, "gms.app", caller = Constants.GMS_PACKAGE_NAME, gms = gms),
        )
        assertEntry(
            false,
            Reason.GmsConnection(Reason.SmartList("root_apps")),
            classify(presetOnly, "gms.app", caller = Constants.GMS_PACKAGE_NAME, gms = gms),
        )
        // non-risky callers and extra lists are not affected
        assertEntry(true, Reason.List("Blocked"), classify(blacklist, "gms.app", gms = gms))
        assertEntry(true, Reason.Extra, classify(blacklist, "extra.hide", caller = Constants.GMS_PACKAGE_NAME, gms = setOf("extra.hide")))
    }

    @Test
    fun `compute partitions candidates`() {
        val result = EffectiveVisibility.compute(
            CALLER, blacklist, config, presets, { it in systemApps },
            listOf("extra.hide", "anything", "in.preset"),
        )

        assertEquals(listOf("extra.hide", "in.preset"), result.hidden.map { it.packageName })
        assertEquals(listOf("anything"), result.visible.map { it.packageName })
    }

    private companion object {
        const val CALLER = "com.target.app"
    }
}
