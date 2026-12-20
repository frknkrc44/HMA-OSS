package org.frknkrc44.hma_oss.data

import icu.nullptr.hidemyapplist.common.JsonConfig
import icu.nullptr.hidemyapplist.common.JsonConfig.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class AppDependencyVisibilityTest {

    private val gms = Dependency(GMS, setOf(DependencyReason.GooglePlayServices, DependencyReason.PushMessaging))
    private val store = Dependency(STORE, setOf(DependencyReason.PlayStoreBilling))
    private val webview = Dependency(WEBVIEW, setOf(DependencyReason.SharedLibrary("trichrome")))
    private val needs = listOf(gms, store, webview)

    private val config = JsonConfig(
        templates = mutableMapOf(
            "Google" to JsonConfig.Template(false, setOf(STORE)),
            "Allowed" to JsonConfig.Template(true, setOf(WEBVIEW)),
        ),
    )

    private fun hidden(
        appConfig: AppConfig?,
        members: Map<String, Set<String>> = emptyMap(),
        system: Set<String> = emptySet(),
        fetched: MutableList<String> = mutableListOf(),
    ): List<String> = AppDependencyVisibility.hiddenDependencies(
        caller = APP,
        dependencies = needs,
        appConfig = appConfig,
        config = config,
        presetMembers = { name -> fetched += name; members[name].orEmpty() },
        isSystem = { it in system },
    )

    @Test
    fun `nothing is hidden when the app is not restricted`() {
        val statuses = AppDependencyVisibility.statuses(APP, needs, null, config, { error("not needed") }, { false })
        assertEquals(needs, statuses.map { it.dependency })
        assertEquals(listOf(false, false, false), statuses.map { it.hidden })
    }

    @Test
    fun `hide mode hides dependencies in Also hide, hide lists and smart lists`() {
        val fetched = mutableListOf<String>()
        val app = AppConfig(
            applyTemplates = mutableSetOf("Google"),
            applyPresets = mutableSetOf("suspicious", "unused"),
            extraAppList = mutableSetOf(WEBVIEW),
        )
        assertEquals(
            listOf(GMS, STORE, WEBVIEW),
            hidden(app, members = mapOf("suspicious" to setOf(GMS)), fetched = fetched),
        )
        // Members are fetched lazily (the first applied list already matches) and once per list
        assertEquals(listOf("suspicious"), fetched)
    }

    @Test
    fun `Always show and ignored packages keep dependencies visible`() {
        val app = AppConfig(applyPresets = mutableSetOf("suspicious"), extraOppositeAppList = mutableSetOf(GMS))
        val ignoring = AppDependencyVisibility.hiddenDependencies(
            caller = APP,
            dependencies = needs,
            appConfig = app,
            config = JsonConfig(ignoredPackagesForPresets = mutableSetOf(STORE)),
            presetMembers = { setOf(GMS, STORE) },
            isSystem = { false },
        )
        assertEquals(emptyList<String>(), ignoring)
    }

    @Test
    fun `show-only mode hides dependencies that are not allowed`() {
        val app = AppConfig(useWhitelist = true, applyTemplates = mutableSetOf("Allowed"))
        assertEquals(listOf(GMS, STORE), hidden(app))

        // "Always show" is extraAppList in show-only mode
        val withAlwaysShow = AppConfig(useWhitelist = true, extraAppList = mutableSetOf(GMS, STORE, WEBVIEW))
        assertEquals(emptyList<String>(), hidden(withAlwaysShow))

        val excludeSystem = AppConfig(useWhitelist = true, excludeSystemApps = true)
        assertEquals(listOf(WEBVIEW), hidden(excludeSystem, system = setOf(GMS, STORE)))
    }

    @Test
    fun `hidden dependencies by app covers restricted apps and fetches each smart list once`() {
        val fetched = mutableListOf<String>()
        val full = JsonConfig(
            templates = config.templates,
            scope = mutableMapOf(
                APP to AppConfig(applyPresets = mutableSetOf("suspicious")),
                OTHER to AppConfig(applyPresets = mutableSetOf("suspicious")),
                FINE to AppConfig(applyTemplates = mutableSetOf("Google")),
            ),
        )
        val result = AppDependencyVisibility.hiddenDependenciesByApp(
            config = full,
            dependencies = mapOf(
                APP to needs,
                OTHER to listOf(gms),
                FINE to listOf(gms),
                UNRESTRICTED to needs,
            ),
            presetMembers = { name -> fetched += name; setOf(GMS, WEBVIEW) },
            isSystem = { false },
        )
        assertEquals(mapOf(APP to listOf(GMS, WEBVIEW), OTHER to listOf(GMS)), result)
        assertEquals(listOf("suspicious"), fetched)
    }

    @Test
    fun `used by lists the apps that need a package`() {
        val all = mapOf(
            APP to needs,
            OTHER to listOf(gms),
            GMS to emptyList(),
            FINE to listOf(store),
        )
        assertEquals(listOf(OTHER, APP), AppDependencyVisibility.usedBy(all, GMS))
        assertEquals(listOf(FINE, APP), AppDependencyVisibility.usedBy(all, STORE))
        assertEquals(emptyList<String>(), AppDependencyVisibility.usedBy(all, APP))
    }

    private companion object {
        const val APP = "com.example.pay"
        const val OTHER = "com.example.chat"
        const val FINE = "com.example.notes"
        const val UNRESTRICTED = "com.example.free"
        const val GMS = AppDependencyRules.GMS_PACKAGE
        const val STORE = AppDependencyRules.PLAY_STORE_PACKAGE
        const val WEBVIEW = "com.google.android.trichromelibrary"
    }
}
